package cn.tonglu.app.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.TopicDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalMainNavigationBottomPadding
import cn.tonglu.app.ui.SquarePullRefresh
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.CategoryTab
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException

internal enum class CommunityHomeTab(val savedValue: String, val label: Int) {
    Following("following", R.string.community_following),
    Recommended("recommended", R.string.community_recommended),
    Circles("circles", R.string.community_circles),
}

internal fun restoreCommunityHomeTab(saved: String?): CommunityHomeTab =
    CommunityHomeTab.entries.firstOrNull { it.savedValue == saved } ?: CommunityHomeTab.Recommended

@Composable
internal fun CommunityHome(
    viewModel: AppViewModel,
    sessionId: String?,
    userId: String?,
    search: String,
    revision: Int,
    actions: CommunityActions,
    banner: (@Composable () -> Unit)?,
    bannerStatus: (@Composable () -> Unit)?,
    refreshBanner: () -> Unit,
    bottomBarInset: Dp,
    topInset: Dp,
    followingRevision: Int,
    wide: Boolean,
    visible: Boolean,
    header: (@Composable () -> Unit)?,
) {
    var savedTab by rememberSaveable { mutableStateOf(CommunityHomeTab.Recommended.savedValue) }
    val tab = restoreCommunityHomeTab(savedTab)
    val selectTab: (CommunityHomeTab) -> Unit = { savedTab = it.savedValue }
    var sort by rememberSaveable { mutableStateOf(if (savedTab == "latest") "latest" else "recommended") }
    var topicName by rememberSaveable {
        mutableStateOf(feedTopicNameOf(savedTab)?.takeIf { it in feedTopicNames })
    }
    var visited by remember { mutableStateOf(visible) }
    if (visible && !visited) SideEffect { visited = true }
    if (!visible && !visited) return

    val api = viewModel.apiOrNull()
    val topicCache = remember(sessionId) { mutableStateMapOf<String, TopicDto>() }
    val activeTopicName = topicName.takeIf { tab == CommunityHomeTab.Recommended }
    val activeTopic = activeTopicName?.let(topicCache::get)
    if (visible) RecordTopicVisit(activeTopic)

    val circles = key(sessionId, revision) {
        rememberCommunityList(DIRECTORY_PAGE_SIZE, BoardDto::id, "圈子列表加载失败") { cursor, _ ->
            if (sessionId == null) api.communityBoards(cursor)
            else viewModel.communityAuthorized(sessionId) { communityBoards(cursor, it) }
        }
    }
    val catalog = circles.items
    val boardNames = remember(catalog) { catalog.associate { it.id to it.name } }
    val recommendations = key(sort, topicName) { rememberLazyStaggeredGridState() }
    val following = rememberLazyGridState()
    val circleGrid = rememberLazyGridState()
    val bottom = PaddingValues(bottom = maxOf(LocalMainNavigationBottomPadding.current, bottomBarInset + CommunityPostFabClearance))
    val compose = { actions.compose(feedComposeTarget(activeTopicName, activeTopic)) }
    Box(Modifier.fillMaxSize()) {
        CommunityFeedLayout(topInset, header = {
            header?.invoke()
            Row(
                Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                CommunityHomeTab.entries.forEach { entry ->
                    val isSelected = tab == entry
                    CategoryTab(
                        stringResource(entry.label), isSelected,
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).semantics {
                            selected = isSelected
                            role = Role.Tab
                        },
                        headerInk = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
                    ) {
                        selectTab(entry)
                    }
                }
            }
            HorizontalDivider(color = AppColors.Divider)
        }) { headerHeight ->
            when (tab) {
                CommunityHomeTab.Recommended -> {
                    val feed = key(sort, activeTopicName, sessionId, revision) {
                        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "社区帖子加载失败", include = { post ->
                            activeTopicName == null || sort == "latest" ||
                                post.topics.orEmpty().any { it.topic.id == topicCache[activeTopicName]?.id }
                        }) { cursor, page ->
                            val topic = activeTopicName?.let { name ->
                                topicCache[name] ?: resolveTopicForTab(api, name)?.also { topicCache[name] = it }
                            }
                            when {
                                activeTopicName != null && topic == null -> emptyList()
                                topic != null && sort == "latest" -> api.communityTopicPosts(topic.id, cursor)
                                sort == "recommended" -> if (page <= 500) api.communityFeed(sort, null, page) else emptyList()
                                else -> api.communityFeed(sort, cursor, null)
                            }
                        }
                    }
                    SquarePullRefresh(onRefresh = { refreshBanner(); feed.load(reset = true) }, topInset = headerHeight) {
                        CommunityRecommendations(
                            feed, actions, search, boardNames, recommendations, wide, headerHeight, bottom,
                            sort, { sort = it }, activeTopicName, activeTopic != null, { topicName = it },
                            compose, banner, bannerStatus,
                        )
                    }
                }
                CommunityHomeTab.Following -> CommunityFollowing(
                    viewModel, sessionId, userId, revision, followingRevision, actions, search, boardNames,
                    following, headerHeight, bottom, selectTab,
                )
                CommunityHomeTab.Circles -> {
                    val joinedError = stringResource(R.string.community_joined_boards_failed)
                    val joined = if (sessionId == null) null else key(sessionId, revision) {
                        rememberCommunityResource(joinedError) {
                            viewModel.communityAuthorized(sessionId) { communityJoinedBoards(it) }
                        }
                    }
                    SquarePullRefresh(onRefresh = { joined?.let { it.attempt++ }; circles.load(reset = true) }, topInset = headerHeight) {
                        CommunityCircles(circles, joined, actions, sessionId, viewModel::openLogin, search, circleGrid, headerHeight, bottom, wide)
                    }
                }
            }
        }
        CommunityPostFab(
            when (tab) {
                CommunityHomeTab.Recommended -> recommendations
                CommunityHomeTab.Following -> following
                CommunityHomeTab.Circles -> circleGrid
            },
            bottomBarInset, Modifier.align(Alignment.BottomEnd), compose,
        )
    }
}

@Composable
private fun CommunityRecommendations(
    feed: CommunityList<PostDto>, actions: CommunityActions, search: String, boardNames: Map<String, String>,
    state: LazyStaggeredGridState, wide: Boolean, headerHeight: Dp, bottom: PaddingValues,
    sort: String, onSort: (String) -> Unit, topicName: String?, topicExists: Boolean,
    onTopic: (String?) -> Unit, compose: () -> Unit,
    banner: (@Composable () -> Unit)?, bannerStatus: (@Composable () -> Unit)?,
) {
    val posts = visibleCommunityPosts(feed.items, actions, search)
    BindMainTopBarScroll {
        val first = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
        first?.let { -it.offset.y.toFloat() }
            ?: if (state.firstVisibleItemIndex == 0) 0f else Float.POSITIVE_INFINITY
    }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(if (wide) 3 else 2),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = headerHeight + 8.dp, bottom = bottom.calculateBottomPadding()),
        verticalItemSpacing = 10.dp,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
            RecommendationControls(sort, onSort, topicName, onTopic)
        }
        if (banner != null) item(key = "banner", span = StaggeredGridItemSpan.FullLine) { banner() }
        if (bannerStatus != null) item(key = "banner-status", span = StaggeredGridItemSpan.FullLine) { bannerStatus() }
        if (search.isNotBlank()) item(key = "search", span = StaggeredGridItemSpan.FullLine) {
            Text("仅在当前列表中查找，没找到可滑到底加载更多", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
        }
        items(posts, key = PostDto::id) { post ->
            CommunityRecommendationCard(post, post.boardId?.let(boardNames::get), actions)
        }
        item(key = "status", span = StaggeredGridItemSpan.FullLine) {
            val empty = when {
                topicName == null -> "这里还没有帖子，点右下角发第一条吧"
                topicExists && sort == "recommended" -> stringResource(R.string.community_topic_no_recommendations, topicName)
                else -> "还没有 #$topicName 的帖子"
            }
            val emptyAction: (@Composable () -> Unit)? = when {
                topicName == null -> null
                topicExists && sort == "recommended" -> {
                    { TextButton(onClick = { onSort("latest") }) { Text(stringResource(R.string.community_view_latest)) } }
                }
                else -> {
                    { TextButton(onClick = compose) { Text("发第一条") } }
                }
            }
            CommunityFeedStatus(feed, posts, search, empty, emptyAction)
        }
    }
}

@Composable
private fun RecommendationControls(sort: String, onSort: (String) -> Unit, topicName: String?, onTopic: (String?) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).selectableGroup().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            (listOf(null) + feedTopicNames).forEach { name ->
                val selected = name == topicName
                Box(
                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).selectable(
                        selected = selected, role = Role.Tab, onClick = { onTopic(name) },
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name ?: stringResource(R.string.community_all_topics),
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(if (selected) communitySoftTint(AppColors.Accent) else AppColors.ChipIdle)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                        fontSize = 12.sp, maxLines = 1,
                    )
                }
            }
        }
        var menu by remember { mutableStateOf(false) }
        val sortLabels = listOf("recommended" to R.string.community_recommended, "latest" to R.string.community_latest)
        Box {
            TextButton(onClick = { menu = true }, modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(start = 8.dp, end = 0.dp)) {
                Text(stringResource(if (sort == "latest") R.string.community_latest else R.string.community_recommended),
                    color = AppColors.TextPrimary, maxLines = 1)
                Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.community_sort), tint = AppColors.TextSecondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = AppColors.SurfaceOpaque) {
                sortLabels.forEach { (value, label) ->
                    DropdownMenuItem(text = { Text(stringResource(label), color = AppColors.TextPrimary) }, onClick = {
                        onSort(value)
                        menu = false
                    })
                }
            }
        }
    }
}

@Composable
private fun CommunityFollowing(
    viewModel: AppViewModel, sessionId: String?, userId: String?, revision: Int, followingRevision: Int,
    actions: CommunityActions, search: String, boardNames: Map<String, String>,
    grid: LazyGridState, headerHeight: Dp, bottom: PaddingValues, selectTab: (CommunityHomeTab) -> Unit,
) {
    val discover: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { selectTab(CommunityHomeTab.Circles) }) { Text(stringResource(R.string.community_circles)) }
            TextButton(onClick = { selectTab(CommunityHomeTab.Recommended) }) { Text(stringResource(R.string.community_recommended)) }
        }
    }
    if (sessionId == null) {
        CommunityGrid(bottom, headerHeight, grid, fixedColumns = 1) {
            communityFullRow {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("登录后可看关注同学的新动态", color = AppColors.TextSecondary, fontSize = 14.sp)
                    TextButton(onClick = viewModel::openLogin) { Text("去登录") }
                    discover()
                }
            }
        }
        return
    }
    val feed = key(sessionId, revision, followingRevision) {
        val followedAuthors = remember { mutableMapOf<String, Boolean>() }
        var joinedIds by remember { mutableStateOf(emptySet<String>()) }
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "关注的帖子加载失败", include = {
            it.boardId in joinedIds || it.author?.id?.let(followedAuthors::get) == true
        }) { cursor, _ ->
            viewModel.communityAuthorized(sessionId) { bearer ->
                if (cursor == null) {
                    joinedIds = try {
                        communityJoinedBoards(bearer).mapTo(mutableSetOf(), BoardDto::id)
                    } catch (failure: HttpException) {
                        if (failure.code() != 404) throw failure
                        // 老服务没有加入列表，继续显示关注作者的帖子。
                        emptySet()
                    }
                }
                val page = communityFollowing(bearer, cursor)
                // 已加入圈子的帖子直接显示，其余仍按作者关注状态过滤。
                val authorIds = page.filterNot { it.boardId in joinedIds }
                    .mapNotNull { it.author?.id }.distinct().filter { it != userId }
                val unknown = if (cursor == null) authorIds else authorIds.filterNot(followedAuthors::containsKey)
                val statuses = coroutineScope {
                    unknown.map { id -> async { id to profileFollowState(bearer, id).following } }.awaitAll()
                }
                if (cursor == null) followedAuthors.clear()
                followedAuthors.putAll(statuses)
                page
            }
        }
    }
    SquarePullRefresh(onRefresh = { feed.load(reset = true) }, topInset = headerHeight) {
        CommunityPostGrid(
            feed, actions, search, bottom, headerHeight,
            empty = stringResource(R.string.community_following_empty), boardNames = boardNames,
            emptyAction = discover, gridState = grid, columns = 1,
        )
    }
}

@Composable
private fun CommunityCircles(
    circles: CommunityList<BoardDto>, joined: CommunityResource<List<BoardDto>>?, actions: CommunityActions,
    sessionId: String?, login: () -> Unit, search: String,
    grid: LazyGridState, headerHeight: Dp, bottom: PaddingValues, wide: Boolean,
) {
    val boards = circles.items.filter { it.name.contains(search, true) || it.description.contains(search, true) }
    CommunityGrid(bottom, headerHeight, grid, fixedColumns = if (wide) 3 else 2) {
        communityFullRow("joined") { JoinedBoards(joined, login, actions) }
        items(boards, key = BoardDto::id) { board ->
            val origin = rememberLaunchSource(board.id, 14.dp, AppColors.Surface)
            Surface(
                onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
                modifier = Modifier.fillMaxWidth().launchOrigin(origin),
                color = AppColors.Surface, shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    BoardIdentityIcon(board)
                    Text(board.name, color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(board.description, color = AppColors.TextSecondary, fontSize = 12.sp,
                        minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BoardStats(board)
                }
            }
        }
        communityFullRow {
            if (search.isNotBlank() && boards.isEmpty() && circles.items.isNotEmpty() && !circles.busy) {
                CommunityStatus(empty = stringResource(R.string.community_circles_no_match))
            }
            CommunityListStatus(circles, "暂无开放的圈子")
            TextButton(onClick = { if (sessionId == null) login() else actions.navigate(CommunityDestination.Apply) }) {
                Text("申请建圈")
            }
            if (sessionId != null) TextButton(onClick = actions.createClub) { Text("创建社团") }
            CommunityRulesLink { actions.navigate(CommunityDestination.Rules) }
        }
    }
}

@Composable
private fun JoinedBoards(joined: CommunityResource<List<BoardDto>>?, login: () -> Unit, actions: CommunityActions) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.community_joined_boards), color = AppColors.TextPrimary,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        val boards = joined?.value
        if (joined == null) {
            TextButton(onClick = login, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.community_joined_boards_guest))
            }
        } else if (boards.isNullOrEmpty()) {
            CommunityStatus(busy = boards == null && joined.error == null, error = joined.error,
                empty = stringResource(R.string.community_joined_boards_empty)) { joined.attempt++ }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(boards, key = BoardDto::id) { board ->
                    val origin = rememberLaunchSource(board.id, 14.dp, AppColors.Surface)
                    Surface(
                        onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
                        modifier = Modifier.width(86.dp).launchOrigin(origin),
                        color = AppColors.Surface, shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BoardIdentityIcon(board)
                            Text(board.name, color = AppColors.TextPrimary, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            joined.error?.let { CommunityStatus(error = it) { joined.attempt++ } }
        }
    }
}
