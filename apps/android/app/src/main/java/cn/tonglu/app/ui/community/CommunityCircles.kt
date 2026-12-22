package cn.tonglu.app.ui.community

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.PullRefreshQuote
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.headerForeground
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun CommunityCircles(
    circles: CommunityList<BoardDto>, joined: LoadableCommunityResource<List<BoardDto>>?, actions: CommunityActions,
    session: LocalSession?, viewModel: AppViewModel, search: String, scopeQuery: String?, visible: Boolean,
    grid: LazyGridState, headerHeight: Dp, bottom: PaddingValues,
) {
    val sessionId = session?.sessionId
    var expanded by rememberSaveable(sessionId) { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val schools = LocalSchoolNavigation.current
    val entry = rememberQuickChatEntry(session, schools?.school?.id, schools?.postRestriction, scopeQuery,
        visible, refresh, viewModel::loadQuickChat, actions.navigate)
    val titles = remember(joined, refresh) { mutableStateMapOf<String, String?>() }
    val sections = remember(circles.items, joined?.value, expanded, search) {
        circleSections(circles.items, joined?.value, expanded, search)
    }

    PullRefreshQuote(onRefresh = {
        coroutineScope {
            joined?.let { launch { it.load() } }
            circles.load(reset = true)
        }
        refresh++
    }, topInset = headerHeight) {
        CommunityGrid(bottom, headerHeight, grid, fixedColumns = 2) {
            communityFullRow("joined") {
                CircleHeader(sections.total, expanded, { expanded = !expanded }, search, entry)
                when {
                    sessionId == null -> TextButton(onClick = viewModel::openLogin, contentPadding = PaddingValues(0.dp)) {
                        Text(stringResource(R.string.community_joined_boards_guest))
                    }
                    joined?.error != null -> CommunityStatus(error = joined.error) { joined.attempt++ }
                    sections.joined == null -> CommunityStatus(busy = true)
                    sections.joined.isEmpty() && search.isEmpty() ->
                        CommunityStatus(empty = stringResource(R.string.community_joined_boards_empty))
                }
            }
            if (sessionId != null) {
                sections.joined.orEmpty().forEach { board ->
                    communityFullRow("joined:${board.id}") {
                        // 加入接口不带标题。只加载进入视口的圈子，滚回时复用本轮结果。
                        LaunchedEffect(joined, refresh, board.id) {
                            if (board.id !in titles) {
                                titles[board.id] = viewModel.latestCircleTitle(sessionId, board.id)
                            }
                        }
                        CircleCard(board, actions) { color -> JoinedCircle(board, color, titles[board.id]) }
                    }
                }
            }
            communityFullRow("discover") {
                Text("发现圈子", Modifier.padding(top = 8.dp), color = AppColors.TextPrimary,
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            items(sections.discover, key = BoardDto::id) { board ->
                CircleCard(board, actions) { color -> DiscoverCircle(board, color) }
            }
            communityFullRow {
                if (search.isNotBlank() && sections.total == 0 && sections.discover.isEmpty() &&
                    circles.items.isNotEmpty() && !circles.busy) {
                    CommunityStatus(empty = stringResource(R.string.community_circles_no_match))
                }
                CommunityListStatus(circles, "暂无开放的圈子")
                TextButton(onClick = {
                    if (sessionId == null) viewModel.openLogin() else actions.navigate(CommunityDestination.Apply)
                }) { Text("申请建圈") }
                if (sessionId != null) TextButton(onClick = actions.createClub) { Text("创建社团") }
                CommunityRulesLink { actions.navigate(CommunityDestination.Rules) }
            }
        }
    }
}

private suspend fun AppViewModel.latestCircleTitle(sessionId: String, boardId: String): String? =
    communityResult {
        communityAuthorized(sessionId) {
            communityBoardPosts(it, boardId, BoardTab.Latest.sort, null).firstOrNull()?.title
        }
    }.onFailure {
        Log.w("Community", "圈子最新帖加载失败，显示简介（${it.javaClass.simpleName}）")
    }.getOrNull()

@Composable
internal fun CircleHeader(
    total: Int, expanded: Boolean, toggle: () -> Unit, search: String, entry: (@Composable () -> Unit)?,
) {
    if (search.isEmpty() && entry != null) entry()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.community_joined_boards), Modifier.weight(1f), color = AppColors.TextPrimary,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (total > JOINED_CIRCLE_LIMIT) {
            TextButton(onClick = toggle) { Text(if (expanded) "收起" else "全部 ${total} 个") }
        } else if (total > 0) {
            Text("${total} 个", color = AppColors.TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun CircleCard(board: BoardDto, actions: CommunityActions, content: @Composable (Color) -> Unit) {
    val origin = rememberLaunchSource(board.id, AppSurfaceCorner, AppColors.SurfaceOpaque)
    AppSurface(
        onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
        modifier = Modifier.fillMaxWidth().launchOrigin(origin),
    ) { content(Color(circleColor(board.id))) }
}

@Composable
private fun JoinedCircle(board: BoardDto, color: Color, latestTitle: String?) {
    val gradient = Brush.horizontalGradient(listOf(color, lerp(color, Color.White, .18f)))
    // 用渐变较深一端选字色，确保较浅一端的统计也可读。
    val ink = headerForeground(color)
    Column(Modifier.fillMaxWidth().background(gradient).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(board.name, Modifier.weight(1f), color = ink, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val members = board.memberCount
            val posts = board.todayPostCount
            if (members != null && posts != null) {
                Text(stringResource(R.string.community_board_stats, members, posts),
                    color = ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        Text(circleSubtitle(board.description, latestTitle), color = ink, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DiscoverCircle(board: BoardDto, color: Color) {
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).background(color, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Text(board.name.substring(0, board.name.offsetByCodePoints(0, 1)), color = Color.White,
                style = LocalTextStyle.current.copy(
                    shadow = Shadow(color = Color.Black.copy(alpha = .4f), blurRadius = 3f)),
                fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f)) {
            Text(board.name, color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(board.description, color = AppColors.TextSecondary, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
