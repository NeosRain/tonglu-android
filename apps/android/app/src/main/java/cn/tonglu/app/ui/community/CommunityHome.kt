package cn.tonglu.app.ui.community

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.TopicDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalMainNavigationBottomPadding
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.SquarePullRefresh
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.topEdgeFade
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import kotlin.math.abs

@Composable
internal fun CommunityHome(
    viewModel: AppViewModel,
    sessionId: String?,
    userId: String?,
    search: String,
    onSearchChange: (String) -> Unit,
    revision: Int,
    actions: CommunityActions,
    banner: (@Composable (footer: (@Composable (onImage: Boolean) -> Unit)?) -> Unit)?,
    bannerStatus: (@Composable () -> Unit)?,
    refreshBanner: () -> Unit,
    bottomBarInset: Dp,
    topInset: Dp,
    followingRevision: Int,
    wide: Boolean,
    visible: Boolean,
    notifications: (@Composable () -> Unit)?,
    backdrop: LayerBackdrop? = null,
    headerBackdrop: LayerBackdrop? = null,
) {
    var savedTab by rememberSaveable { mutableStateOf(CommunityHomeTab.Recommended.savedValue) }
    var sort by rememberSaveable { mutableStateOf(if (savedTab == "latest") "latest" else "recommended") }
    var topicName by rememberSaveable {
        mutableStateOf(feedTopicNameOf(savedTab)?.takeIf { it in feedTopicNames })
    }
    var showCircles by rememberSaveable { mutableStateOf(savedTab == CommunityHomeTab.Circles.savedValue) }
    var showSearch by rememberSaveable { mutableStateOf(search.isNotBlank()) }
    val selectedFeed = restoreCommunityHomeTab(savedTab)
        .takeUnless { it == CommunityHomeTab.Circles } ?: CommunityHomeTab.Recommended
    val tab = if (showCircles) CommunityHomeTab.Circles else selectedFeed
    val selectTab: (CommunityHomeTab) -> Unit = {
        showCircles = it == CommunityHomeTab.Circles
        if (!showCircles) savedTab = it.savedValue
    }
    val closeSearch = {
        OverlayDismissGuard.arm()
        showSearch = false
        onSearchChange("")
    }
    val toggleSearch = { if (showSearch) closeSearch() else showSearch = true }
    val closeCircles = { OverlayDismissGuard.arm(); showCircles = false }
    BackHandler(visible && (showSearch || showCircles)) {
        if (showSearch) closeSearch() else closeCircles()
    }
    var visited by remember { mutableStateOf(visible) }
    if (visible && !visited) SideEffect { visited = true }
    if (!visible && !visited) return

    val api = viewModel.apiOrNull()
    val topicCache = remember(sessionId) { mutableStateMapOf<String, TopicDto>() }
    // 今日热榜走独立接口；接口不存在或失败时退回推荐流，标签旁不显示错误。
    val hotFallback = remember(sessionId, revision) { mutableStateOf(false) }
    val activeTopicName = topicName.takeUnless { showCircles }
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
    val hot = key(topicName) { rememberLazyStaggeredGridState() }
    val following = rememberLazyGridState()
    val circleGrid = rememberLazyGridState()
    val bottom = PaddingValues(bottom = maxOf(LocalMainNavigationBottomPadding.current, bottomBarInset + CommunityPostFabClearance))
    val compose = { actions.compose(feedComposeTarget(activeTopicName, activeTopic)) }
    val header: @Composable () -> Unit = {
        if (showCircles) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onClick = closeCircles)
                Text(stringResource(R.string.community_circles), fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                    modifier = Modifier.weight(1f), color = AppColors.TextPrimary)
                CommunitySearchButton(toggleSearch)
                notifications?.invoke()
            }
        } else {
            CommunityFeaturedHeader(tab, selectTab, banner.takeUnless { showSearch },
                bannerStatus.takeUnless { showSearch })
            CommunityFeedFilters(topicName, { topicName = it }, { selectTab(CommunityHomeTab.Circles) },
                toggleSearch, notifications,
                sort = sort.takeIf { tab == CommunityHomeTab.Recommended }, onSort = { sort = it })
        }
        if (showSearch) {
            Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().appSurface(),
                verticalAlignment = Alignment.CenterVertically) {
                SearchField(search, onSearchChange, modifier = Modifier.weight(1f).padding(start = 8.dp),
                    hint = stringResource(R.string.community_search), appGlass = true, focusOnOpen = true)
                IconButton(onClick = closeSearch) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.community_close_search), tint = AppColors.TextPrimary)
                }
            }
        }
    }
    val feedContent: @Composable (Dp) -> Unit = { headerHeight ->
        Box(Modifier.fillMaxSize().topEdgeFade(headerHeight)
            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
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
                                else -> loadCommunityFeedPage(api::communityFeed, sort, cursor, page)
                            }
                        }
                    }
                    SquarePullRefresh(onRefresh = { refreshBanner(); feed.load(reset = true) }, topInset = headerHeight) {
                        CommunityRecommendations(
                            feed, actions, search, boardNames, recommendations, wide, headerHeight, bottom,
                            sort, { sort = it }, activeTopicName, activeTopic != null, compose,
                        )
                    }
                }
                CommunityHomeTab.Hot -> {
                    val feed = key(sessionId, revision, activeTopicName) {
                        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "热榜加载失败",
                            include = { matchesFeedTopic(it, activeTopicName) },
                            moreAvailable = { hotFallback.value && it.size == POST_PAGE_SIZE },
                        ) { cursor, page ->
                            if (hotFallback.value) {
                                loadCommunityFeedPage(api::communityFeed, "recommended", cursor, page)
                            } else {
                                loadHotWithFallback(api::communityHotToday, {
                                    loadCommunityFeedPage(api::communityFeed, "recommended", null, 0)
                                }) { failure ->
                                    Log.w("Community", "今日热榜加载失败，退回推荐流（${failure.javaClass.simpleName}）")
                                    hotFallback.value = true
                                }
                            }
                        }
                    }
                    SquarePullRefresh(onRefresh = {
                        // 下次刷新再试一次热榜接口；恢复了就不用一直停在降级流。
                        hotFallback.value = false
                        refreshBanner()
                        feed.load(reset = true)
                    }, topInset = headerHeight) {
                        CommunityRecommendations(
                            feed, actions, search, boardNames, hot, wide, headerHeight, bottom,
                            CommunityHomeTab.Hot.savedValue, {}, activeTopicName, false, compose,
                        )
                    }
                }
                CommunityHomeTab.Following -> CommunityFollowing(
                    viewModel, sessionId, userId, revision, followingRevision, actions, search, boardNames,
                    following, headerHeight, bottom, selectTab, activeTopicName, refreshBanner,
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
            CommunityPostFab(
                when (tab) {
                    CommunityHomeTab.Recommended -> recommendations
                    CommunityHomeTab.Hot -> hot
                    CommunityHomeTab.Following -> following
                    CommunityHomeTab.Circles -> circleGrid
                },
                bottomBarInset, Modifier.align(Alignment.BottomEnd), compose,
            )
        }
    }
    CommunityFeedLayout(topInset, header, feedContent,
        headerModifier = if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier,
        underlap = backdrop != null)
}

private fun matchesFeedTopic(post: PostDto, name: String?): Boolean =
    name == null || post.topics.orEmpty().any { normalizeTopicName(it.topic.name) == normalizeTopicName(name) }

@Composable
private fun CommunityFeaturedHeader(
    tab: CommunityHomeTab, onSelect: (CommunityHomeTab) -> Unit,
    banner: (@Composable (footer: (@Composable (onImage: Boolean) -> Unit)?) -> Unit)?,
    bannerStatus: (@Composable () -> Unit)?,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    val currentTab by rememberUpdatedState(tab)
    val tabs: @Composable (Boolean) -> Unit = { onImage -> CommunityFeedTabRow(tab, onSelect, onImage) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        AppSurface(Modifier.padding(horizontal = 14.dp).widthIn(max = 560.dp).fillMaxWidth()
            .pointerInput(rtl) {
                var distance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { distance = 0f },
                    onDragEnd = {
                        if (abs(distance) >= 32.dp.toPx()) {
                            select(communityFeedTabAfterSwipe(currentTab, forward = (distance < 0f) != rtl))
                        }
                    },
                ) { _, delta -> distance += delta }
            }) {
            // 横幅把标签叠在图片下沿；没有横幅时标签直接落在同一块玻璃上。
            if (banner != null) banner(tabs) else tabs(false)
            bannerStatus?.invoke()
        }
    }
}

@Composable
private fun CommunityFeedTabRow(
    tab: CommunityHomeTab, onSelect: (CommunityHomeTab) -> Unit, onImage: Boolean,
) {
    val activeInk = if (onImage) Color.White else AppColors.TextPrimary
    val idleInk = if (onImage) Color.White.copy(alpha = .86f) else AppColors.TextSecondary
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        communityFeedTabs.forEach { entry ->
            val active = entry == tab
            Column(
                Modifier.heightIn(min = 48.dp)
                    .selectable(active, role = Role.Tab, onClick = { onSelect(entry) })
                    .padding(vertical = 5.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(entry.label), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (active) activeInk else idleInk,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                Spacer(Modifier.height(3.dp))
                Box(Modifier.width(24.dp).height(2.dp)
                    .then(if (active) Modifier.background(activeInk, AppSurfaceCapsule) else Modifier))
            }
        }
    }
}

@Composable
private fun CommunityRecommendations(
    feed: CommunityList<PostDto>, actions: CommunityActions, search: String, boardNames: Map<String, String>,
    state: LazyStaggeredGridState, wide: Boolean, headerHeight: Dp, bottom: PaddingValues,
    sort: String, onSort: (String) -> Unit, topicName: String?, topicExists: Boolean,
    compose: () -> Unit,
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
        if (search.isNotBlank()) item(key = "search", span = StaggeredGridItemSpan.FullLine) {
            Text("仅在当前列表中查找，没找到可滑到底加载更多", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
        }
        items(posts, key = PostDto::id) { post ->
            CommunityRecommendationCard(post, post.boardId?.let(boardNames::get), actions, appGlass = true)
        }
        item(key = "status", span = StaggeredGridItemSpan.FullLine) {
            val empty = when {
                sort == CommunityHomeTab.Hot.savedValue -> stringResource(R.string.community_hot_empty)
                topicName == null -> "这里还没有帖子，点右下角发第一条吧"
                topicExists && sort == "recommended" -> stringResource(R.string.community_topic_no_recommendations, topicName)
                else -> "还没有 #$topicName 的帖子"
            }
            val emptyAction: (@Composable () -> Unit)? = when {
                sort == CommunityHomeTab.Hot.savedValue -> null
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
private fun CommunityFeedFilters(
    topicName: String?, onTopic: (String?) -> Unit, onCircles: () -> Unit, onSearch: () -> Unit,
    notifications: (@Composable () -> Unit)?, sort: String?, onSort: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    Box(Modifier.height(28.dp).then(if (selected) Modifier.background(AppColors.Accent, AppSurfaceCapsule)
                        else Modifier).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when (name) {
                                null -> stringResource(R.string.community_all_topics)
                                "学习" -> stringResource(R.string.community_learning_topic)
                                else -> name
                            },
                            color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
                            fontSize = 12.sp, maxLines = 1,
                        )
                    }
                }
            }
            Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onCircles).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.community_more_circles), color = AppColors.TextPrimary, fontSize = 12.sp)
                Text(" ›", color = AppColors.TextPrimary, fontSize = 14.sp)
            }
        }
        if (sort != null) CommunitySortControl(sort, onSort)
        CommunitySearchButton(onSearch)
        notifications?.invoke()
    }
}

@Composable
private fun CommunitySearchButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !OverlayDismissGuard.cooling(), modifier = Modifier.size(48.dp)) {
        Icon(Icons.Rounded.Search, stringResource(R.string.community_search), tint = AppColors.TextPrimary)
    }
}

@Composable
private fun CommunitySortControl(sort: String, onSort: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val sortLabels = listOf("recommended" to R.string.community_recommended, "latest" to R.string.community_latest)
    Box {
        TextButton(onClick = { menu = true }, modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(start = 8.dp, end = 0.dp)) {
            Text(stringResource(if (sort == "latest") R.string.community_latest else R.string.community_recommended),
                color = AppColors.TextPrimary, maxLines = 1)
            Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.community_sort), tint = AppColors.TextSecondary)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false },
            modifier = Modifier.appSurface(backdrop = null), shape = AppSurfaceShape,
            containerColor = androidx.compose.ui.graphics.Color.Transparent, tonalElevation = 0.dp, shadowElevation = 0.dp) {
            sortLabels.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(stringResource(label), color = AppColors.TextPrimary) }, onClick = {
                    onSort(value)
                    menu = false
                })
            }
        }
    }
}

@Composable
private fun CommunityFollowing(
    viewModel: AppViewModel, sessionId: String?, userId: String?, revision: Int, followingRevision: Int,
    actions: CommunityActions, search: String, boardNames: Map<String, String>,
    grid: LazyGridState, headerHeight: Dp, bottom: PaddingValues, selectTab: (CommunityHomeTab) -> Unit,
    topicName: String?, refreshBanner: () -> Unit,
) {
    val discover: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { selectTab(CommunityHomeTab.Circles) }) { Text(stringResource(R.string.community_circles)) }
            TextButton(onClick = { selectTab(CommunityHomeTab.Recommended) }) {
                Text(stringResource(CommunityHomeTab.Recommended.label))
            }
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
    val feed = key(sessionId, revision, followingRevision, topicName) {
        val followedAuthors = remember { mutableMapOf<String, Boolean>() }
        var joinedIds by remember { mutableStateOf(emptySet<String>()) }
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "关注的帖子加载失败", include = {
            (it.boardId in joinedIds || it.author?.id?.let(followedAuthors::get) == true) && matchesFeedTopic(it, topicName)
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
    SquarePullRefresh(onRefresh = { refreshBanner(); feed.load(reset = true) }, topInset = headerHeight) {
        CommunityPostGrid(
            feed, actions, search, bottom, headerHeight,
            empty = stringResource(R.string.community_following_empty), boardNames = boardNames,
            emptyAction = discover, gridState = grid, columns = 1, appGlass = true,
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
            val origin = rememberLaunchSource(board.id, AppSurfaceCorner, AppColors.SurfaceOpaque)
            AppSurface(
                onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
                modifier = Modifier.fillMaxWidth().launchOrigin(origin),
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
                    val origin = rememberLaunchSource(board.id, AppSurfaceCorner, AppColors.SurfaceOpaque)
                    AppSurface(
                        onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
                        modifier = Modifier.width(86.dp).launchOrigin(origin),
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
