package cn.tonglu.app.ui.community

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import java.util.Locale

internal enum class BoardTab(val sort: String, val label: Int) {
    Hot("hot", R.string.community_board_hot),
    Latest("latest", R.string.community_latest),
    Featured("featured", R.string.community_board_featured),
}

internal fun restoreBoardTab(sort: String?, supportsHot: Boolean): BoardTab =
    BoardTab.entries.firstOrNull { it.sort == sort && (supportsHot || it != BoardTab.Hot) }
        ?: if (supportsHot) BoardTab.Hot else BoardTab.Latest

internal fun boardMembershipTarget(joined: Boolean, confirmed: Boolean = false): Boolean? =
    if (joined && !confirmed) null else !joined

internal data class BoardCoverStyle(val hue: Float, val motif: Int)

internal fun boardCoverStyle(name: String): BoardCoverStyle {
    val hash = name.trim().lowercase(Locale.ROOT).fold(0x811c9dc5.toInt()) { acc, char ->
        (acc xor char.code) * 0x01000193
    }.toUInt()
    return BoardCoverStyle((hash % 36000u).toFloat() / 100f, (hash shr 16).rem(3u).toInt())
}

@Composable
internal fun BoardHome(
    id: String, viewModel: AppViewModel, sessionId: String?, userId: String?, revision: Int,
    actions: CommunityActions, onBack: () -> Unit,
) {
    val loadError = stringResource(R.string.community_board_load_failed)
    val source = rememberCommunityResource(loadError, refreshRevision = revision) {
        if (sessionId == null) viewModel.apiOrNull().communityBoard(id)
        else viewModel.communityAuthorized(sessionId) { communityBoard(id, it) }
    }
    val board = source.value
    if (board == null) {
        CommunityPageHeader(stringResource(R.string.community_board), onBack)
        CommunityStatus(busy = source.error == null, error = source.error) { source.attempt++ }
        return
    }

    val grid = rememberLazyStaggeredGridState()
    val collapseAt = with(LocalDensity.current) { 128.dp.roundToPx() }
    val collapsed by remember(grid, collapseAt) {
        derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset >= collapseAt }
    }
    CommunityPageHeader(if (collapsed) board.name else "", onBack)
    var savedTab by rememberSaveable { mutableStateOf<String?>(null) }
    val supportsHot = board.memberCount != null
    val tab = restoreBoardTab(savedTab, supportsHot)
    val postError = stringResource(R.string.community_board_posts_failed)
    val moderation = if (sessionId == null) null else
        rememberBoardModeration(viewModel, sessionId, board, { source.attempt++ }, actions.refreshFeeds)
    val feed = if (sessionId == null) null else key(tab, revision) {
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, postError) { cursor, _ ->
            viewModel.communityAuthorized(sessionId) { communityBoardPosts(it, id, tab.sort, cursor) }
        }
    }
    val posts = feed?.let { visibleCommunityPosts(it.items, actions, "") }.orEmpty()
    var showRules by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val rules = board.rules?.takeIf(String::isNotBlank)
    val canEdit = supportsHot && (board.viewerRole == "OWNER" || board.viewerRole == "MODERATOR")
    val window = LocalConfiguration.current
    val wide = window.screenWidthDp >= 600 && window.screenHeightDp >= 480
    val membership: @Composable () -> Unit = if (sessionId == null) {
        { BoardJoinButton(false, true, viewModel::openLogin) }
    } else {
        boardMembershipButton(board, viewModel, sessionId) {
            source.value = source.value?.copy(joined = it)
            actions.refreshFeeds()
        }
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(if (wide) 3 else 2),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
        verticalItemSpacing = 10.dp,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "cover", span = StaggeredGridItemSpan.FullLine) {
            BoardHeader(board, onRules = if (rules == null) null else ({ showRules = true }), membership = membership)
        }
        if (sessionId == null) item(key = "guest", span = StaggeredGridItemSpan.FullLine) {
            BoardGuestPrompt(board, viewModel::openLogin)
        }
        if (feed != null && moderation != null) {
            item(key = "actions", span = StaggeredGridItemSpan.FullLine) {
                Column {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        if (board.clubId != null) TextButton(onClick = { actions.openClub(board.clubId) }) { Text("进入社团") }
                        else if (board.type != "CLUB") TextButton(onClick = {
                            actions.compose(CommunityComposeTarget(board = board))
                        }) { Text("发帖") }
                        if (canEdit) TextButton(onClick = { editing = true }) { Text(stringResource(R.string.community_board_edit)) }
                        if (moderation.canManage) TextButton(onClick = moderation::openTrash) { Text("回收站") }
                        if (moderation.canReview) TextButton(onClick = moderation::openReports) { Text("处理举报") }
                    }
                    moderation.error?.let { CommunityStatus(error = it, onNext = moderation::retryAccess) }
                    source.error?.let { CommunityStatus(error = it) { source.attempt++ } }
                }
            }
            val pinned = visibleCommunityPosts(board.pinned.orEmpty(), actions, "")
            if (pinned.isNotEmpty()) item(key = "pinned", span = StaggeredGridItemSpan.FullLine) {
                BoardPinnedPosts(pinned, actions)
            }
            item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                val tabs = BoardTab.entries.filter { supportsHot || it != BoardTab.Hot }
                CommunityTabs(tabs.map { it to stringResource(it.label) }, tab) { savedTab = it.sort }
            }
            items(posts, key = PostDto::id) { post ->
                Column {
                    CommunityRecommendationCard(post, board.name, actions)
                    if (moderation.canManage) TextButton(
                        onClick = { moderation.managePost(post, userId) },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("管理帖子") }
                }
            }
            item(key = "status", span = StaggeredGridItemSpan.FullLine) {
                CommunityFeedStatus(feed, posts, "", stringResource(R.string.community_board_posts_empty))
            }
        }
    }
    if (moderation != null) BoardModerationDialogs(moderation)
    if (showRules && rules != null) BoardRulesSheet(rules) { showRules = false }
    if (editing && sessionId != null && canEdit) {
        BoardProfileEditor(board, viewModel, sessionId, onDismiss = { editing = false }) { profile ->
            source.value = source.value?.copy(description = profile.description, coverUrl = profile.coverUrl, rules = profile.rules)
            editing = false
            actions.refreshFeeds()
        }
    }
}

@Composable
private fun BoardHeader(board: BoardDto, onRules: (() -> Unit)?, membership: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        BoardCover(board.name, board.coverUrl, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(8.dp), verticalArrangement = Arrangement.Bottom) {
            if (onRules != null) TextButton(
                onClick = onRules,
                modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.textButtonColors(containerColor = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary),
            ) { Text(stringResource(R.string.community_board_rules)) }
            Spacer(Modifier.height(6.dp))
            Surface(color = AppColors.SurfaceOpaque, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardIdentityIcon(board)
                        Text(board.name, Modifier.weight(1f), color = AppColors.TextPrimary, fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        membership()
                    }
                    if (board.description.isNotBlank()) Text(board.description, color = AppColors.TextSecondary,
                        fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BoardStats(board, Modifier.weight(1f))
                        board.owner?.let { owner ->
                            UserAvatar(owner.displayName, owner.avatarUrl, Modifier.size(22.dp))
                            Text(owner.displayName.orEmpty(), modifier = Modifier.widthIn(max = 120.dp),
                                color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoardIdentityIcon(board: BoardDto, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val icon = when (board.type) {
        "OFFICIAL" -> Icons.Rounded.Campaign
        "CLUB" -> Icons.Rounded.Groups
        else -> Icons.Rounded.Forum
    }
    Box(modifier.size(36.dp).clip(shape).background(AppColors.ChipIdle), contentAlignment = Alignment.Center) {
        val label = board.icon?.trim()?.takeIf { it.isNotEmpty() && it.length <= 12 && "://" !in it }
        if (label != null) {
            Text(label, color = AppColors.AccentInk, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Clip)
        } else {
            Icon(icon, null, Modifier.size(22.dp), tint = AppColors.AccentInk)
        }
    }
}

@Composable
internal fun BoardStats(board: BoardDto, modifier: Modifier = Modifier) {
    val members = board.memberCount ?: return
    val posts = board.todayPostCount ?: return
    Text(stringResource(R.string.community_board_stats, members, posts), modifier,
        color = AppColors.TextSecondary, fontSize = 12.sp)
}

@Composable
internal fun BoardCover(name: String, image: String?, modifier: Modifier = Modifier) {
    val style = remember(name) { boardCoverStyle(name) }
    val tint = Color.hsl(style.hue, .62f, .52f)
    val base = tint.copy(alpha = .28f).compositeOver(AppColors.SurfaceOpaque)
    Box(modifier) {
        Canvas(Modifier.matchParentSize().background(base)) {
            val line = Stroke(width = 3.dp.toPx())
            val unit = minOf(size.width, size.height)
            when (style.motif) {
                0 -> repeat(5) { ring ->
                    drawCircle(tint, unit * (.22f + ring * .12f), Offset(size.width * .3f, unit * .3f), style = line)
                }
                1 -> repeat(5) { stripe ->
                    val x = size.width * .08f + stripe * unit * .35f
                    drawLine(tint, Offset(x, size.height), Offset(x + unit, 0f), strokeWidth = 8.dp.toPx())
                }
                else -> repeat(4) { square ->
                    val side = unit * (.46f + square * .22f)
                    drawRect(tint, Offset(size.width * .16f + square * side * .2f, unit * -.2f),
                        Size(side, side), style = line)
                }
            }
        }
        image?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun BoardJoinButton(joined: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (joined) R.string.community_board_joined else R.string.community_board_join)
    val modifier = Modifier.heightIn(min = 48.dp)
    val padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    if (joined) {
        OutlinedButton(onClick, modifier = modifier, enabled = enabled, contentPadding = padding,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.TextSecondary)) { Text(label) }
    } else {
        Button(onClick, modifier = modifier, enabled = enabled, contentPadding = padding,
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) { Text(label) }
    }
}

@Composable
private fun boardMembershipButton(
    board: BoardDto, viewModel: AppViewModel, sessionId: String, onChanged: (Boolean) -> Unit,
): @Composable () -> Unit {
    val scope = rememberCoroutineScope()
    val fallback = if (board.joined == null) {
        rememberCommunityResource(stringResource(R.string.community_board_membership_failed)) {
            viewModel.communityAuthorized(sessionId) { communityFollowState(it, "boards", board.id) }
        }
    } else null
    val joined = board.joined ?: fallback?.value?.following
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val failure = stringResource(R.string.community_board_membership_failed)
    fun submit(target: Boolean) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            communityResult {
                viewModel.communityAuthorized(sessionId) {
                    if (target) followCommunity(it, "boards", board.id) else unfollowCommunity(it, "boards", board.id)
                }
            }.onSuccess { onChanged(it.following) }.onFailure { error = communityErrorMessage(it, failure) }
            busy = false
        }
    }
    if (confirming && joined == true) OriginAlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.community_board_leave)) },
        text = { Text(stringResource(R.string.community_board_leave_prompt, board.name)) },
        containerColor = AppColors.SurfaceOpaque,
        confirmButton = {
            TextButton(onClick = {
                closeWith { confirming = false; boardMembershipTarget(joined, confirmed = true)?.let(::submit) }
            }) { Text(stringResource(R.string.community_board_leave), color = AppColors.Danger) }
        },
        dismissButton = { TextButton(onClick = ::dismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
    return {
        Column(horizontalAlignment = Alignment.End) {
            BoardJoinButton(joined == true, !busy && joined != null) {
                val target = boardMembershipTarget(joined == true)
                if (target == null) confirming = true else submit(target)
            }
            if (fallback != null && fallback.error != null) {
                TextButton(onClick = { fallback.attempt++ }) { Text(stringResource(R.string.community_board_join_retry)) }
            }
            error?.let { Text(it, color = AppColors.Danger, fontSize = 12.sp, modifier = Modifier.widthIn(max = 120.dp)) }
        }
    }
}

@Composable
private fun BoardPinnedPosts(posts: List<PostDto>, actions: CommunityActions) {
    Surface(shape = RoundedCornerShape(14.dp), color = AppColors.Surface) {
        Column {
            posts.forEach { post ->
                val origin = rememberLaunchSource(post.id, 14.dp, AppColors.Surface)
                val excerpt = remember(post.body) { markdownExcerpt(parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown).markdown) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).launchOrigin(origin)
                        .clickable { origin.launch { actions.openPost(post) } }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.community_board_pinned),
                        Modifier.background(AppColors.ChipIdle, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 12.sp, color = AppColors.AccentInk)
                    Text(post.title?.takeIf(String::isNotBlank) ?: excerpt.ifBlank { stringResource(R.string.community_image_post) },
                        color = AppColors.TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BoardGuestPrompt(board: BoardDto, onLogin: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = AppColors.SurfaceOpaque) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.community_board_login_title), color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            val isClub = board.clubId != null
            Text(stringResource(if (isClub) R.string.community_board_login_club else R.string.community_board_login_prompt),
                color = AppColors.TextSecondary, fontSize = 14.sp)
            TextButton(onClick = onLogin) {
                Text(stringResource(if (isClub) R.string.community_board_login_club_action else R.string.community_board_login_action))
            }
        }
    }
}
