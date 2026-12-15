package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.publishModifier
import cn.tonglu.app.ui.PageGutter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import cn.tonglu.app.ui.mainHeaderFade
import cn.tonglu.app.ui.fabVisible
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.saveable.rememberSaveable
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.data.school.defaultCommunityScope
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolLabel
import cn.tonglu.app.ui.school.SchoolVisitorBanner

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalMainNavigationBottomPadding
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.PullRefreshQuote
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.GlobalSearchEntry
import cn.tonglu.app.ui.TopBarAvatar
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.mainHeaderGlass
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.LocalMainTopBarScroll
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.glass.topBarScrollPx
import cn.tonglu.app.ui.glass.topEdgeFade
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.profile.LocalOpenPublicProfile
import cn.tonglu.app.ui.rememberLaunchSource
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
internal fun CommunityHome(
    viewModel: AppViewModel,
    session: LocalSession?,
    search: String,
    onSearchChange: (String) -> Unit,
    revision: Int,
    actions: CommunityActions,
    banner: (@Composable (onHot: () -> Unit) -> Unit)?,
    bannerStatus: (@Composable () -> Unit)?,
    refreshBanner: suspend () -> Unit,
    bottomBarInset: Dp,
    topInset: Dp,
    followingRevision: Int,
    wide: Boolean,
    visible: Boolean,
    notifications: (@Composable () -> Unit)?,
    backdrop: LayerBackdrop? = null,
    headerBackdrop: LayerBackdrop? = null,
    openSearch: (() -> Unit)? = null,
) {
    var visited by remember { mutableStateOf(visible) }
    if (visible && !visited) SideEffect { visited = true }
    if (!visible && !visited) return

    val pager = rememberPagerState(
        initialPage = communityFeedTabs.indexOf(restoreCommunityHomeTab(null)),
        pageCount = { communityFeedTabs.size },
    )
    val tab = communityFeedTabs[pager.currentPage]
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val selectTab: (CommunityHomeTab) -> Unit = { selected ->
        focus.clearFocus()
        scope.launch { pager.animateScrollToPage(communityFeedTabs.indexOf(selected)) }
    }
    val closeSearch = {
        OverlayDismissGuard.arm()
        focus.clearFocus()
        onSearchChange("")
    }
    BackHandler(visible && search.isNotEmpty(), onBack = closeSearch)
    val loadedTabs = remember { mutableStateMapOf<CommunityHomeTab, Unit>() }
    if (visible && tab !in loadedTabs) SideEffect { loadedTabs[tab] = Unit }
    fun requested(channel: CommunityHomeTab) = channel in loadedTabs || (visible && tab == channel)

    val api = viewModel.apiOrNull()
    val schools = LocalSchoolNavigation.current
    val schoolId = schools?.school?.id
    var range by rememberSaveable(schoolId) { mutableStateOf(defaultCommunityScope(schoolId)) }
    val scopeQuery = range.query.takeIf { schools?.assignmentReady == true }
    val postRestriction = schools?.postRestriction
    val loadScopedFeed: CommunityFeedPageLoader = { sort, cursor, page ->
        api.scopedCommunityFeed(sort, cursor, page, scopeQuery, schoolId)
    }
    val sessionId = session?.sessionId
    val userId = session?.userId
    var followChanges by remember(sessionId) { mutableIntStateOf(0) }
    var authorRefresh by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val authors = remember(sessionId, revision, followingRevision, authorRefresh) {
        CommunityFeedAuthors(viewModel, sessionId, scope, context) { followChanges++ }
    }
    val circles = key(sessionId, revision) {
        rememberCommunityList(DIRECTORY_PAGE_SIZE, BoardDto::id, "圈子列表加载失败") { cursor, _ ->
            if (sessionId == null) api.communityBoards(cursor)
            else viewModel.communityAuthorized(sessionId) { communityBoards(cursor, it) }
        }
    }
    val catalog = circles.items
    val boardNames = remember(catalog) { catalog.associate { it.id to it.name } }
    val headlines = if (requested(CommunityHomeTab.Recommended)) key(revision, scopeQuery, schoolId) {
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "社区帖子加载失败") { cursor, page ->
            loadCommunityFeedPage(loadScopedFeed, "recommended", cursor, page)
        }
    } else null
    val following = if (requested(CommunityHomeTab.Following) && sessionId != null) {
        key(sessionId, revision, followingRevision, followChanges, scopeQuery, schoolId) {
            rememberFollowingPosts(viewModel, sessionId, userId, scopeQuery, schoolId)
        }
    } else null
    val hot = if (requested(CommunityHomeTab.Hot)) key(revision, scopeQuery, schoolId) {
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "热榜加载失败", moreAvailable = { false }) { _, _ ->
            loadHotWithFallback({ api.communityHotToday(scopeQuery, schoolId) }, {
                loadCommunityFeedPage(loadScopedFeed, "recommended", null, 0)
            }) { failure -> Log.w("Community", "今日热榜加载失败，退回推荐流", failure) }
        }
    } else null
    val online = if (hot != null) rememberCommunityResource("在线人数加载失败") { api.communityPublicStats() } else null
    val joinedError = stringResource(R.string.community_joined_boards_failed)
    val joined = if (requested(CommunityHomeTab.Circles) && sessionId != null) key(sessionId, revision) {
        rememberCommunityResource(joinedError) { viewModel.communityAuthorized(sessionId) { communityJoinedBoards(it) } }
    } else null

    val headlinesList = rememberLazyListState()
    val hotList = rememberLazyListState()
    val followingList = rememberLazyListState()
    val circleGrid = rememberLazyGridState()
    BindMainTopBarScroll {
        when (communityFeedTabs[pager.currentPage]) {
            CommunityHomeTab.Recommended -> headlinesList.topBarScrollPx()
            CommunityHomeTab.Hot -> hotList.topBarScrollPx()
            CommunityHomeTab.Following -> followingList.topBarScrollPx()
            CommunityHomeTab.Circles -> circleGrid.topBarScrollPx()
        }
    }

    var showFab by remember(tab) { mutableStateOf(true) }
    val fabScroll = remember(tab) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                showFab = fabVisible(0, -consumed.y.roundToInt(), showFab)
                return Offset.Zero
            }
        }
    }
    val navigation = LocalMainNavigationBottomPadding.current
    val bottom = communityBottomPadding(navigation, bottomBarInset)
    val openProfile = LocalOpenPublicProfile.current
    val heightDp = LocalConfiguration.current.screenHeightDp
    val headlineBanner: (@Composable () -> Unit)? = banner?.let { content ->
        { content { selectTab(CommunityHomeTab.Hot) } }
    }
    val header: @Composable () -> Unit = {
        CommunityChannelHeader(
            session, search, onSearchChange, closeSearch, tab, selectTab, notifications, openSearch,
            range, schoolId != null, onScope = { range = it },
            banner = headlineBanner.takeIf { showBannerBelowSearch(tab, search, heightDp) },
            onProfile = {
                if (session == null) viewModel.openLogin()
                else openProfile?.invoke(session.userId.ifBlank { session.username })
            },
        )
    }
    val headerModifier = Modifier.mainHeaderFade().then(if (backdrop == null) Modifier.background(AppColors.SurfaceOpaque)
        else Modifier.mainHeaderGlass(backdrop))
        .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)
    CommunityFeedLayout(topInset, header, headerModifier = headerModifier, underlap = backdrop != null, content = { top ->
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalMainTopBarScroll provides null) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize().nestedScroll(fabScroll).topEdgeFade(top)
                        .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                        .background(AppColors.Canvas),
                    key = { communityFeedTabs[it].savedValue },
                ) { page ->
                    when (communityFeedTabs[page]) {
                        CommunityHomeTab.Recommended -> if (headlines != null) {
                            PullRefreshQuote(onRefresh = {
                                coroutineScope {
                                    launch { refreshBanner() }
                                    authorRefresh++
                                    headlines.load(reset = true)
                                }
                            }, topInset = top) {
                                CommunityHeadlines(
                                    headlines, headlinesList, top, bottom, search, actions, authors, userId, boardNames,
                                    empty = "这里还没有帖子，点「＋」发第一条吧",
                                    banner = headlineBanner.takeUnless {
                                        showBannerBelowSearch(CommunityHomeTab.Recommended, search, heightDp)
                                    },
                                    bannerStatus = bannerStatus,
                                    quickChat = if (sessionId != null && schoolId != null && postRestriction == null &&
                                        scopeQuery == CommunityScope.SCHOOL.query) {
                                        {
                                            key(sessionId, schoolId) {
                                                QuickChatCard(viewModel, sessionId, schoolId, headlinesList,
                                                    visible && tab == CommunityHomeTab.Recommended)
                                            }
                                        }
                                    } else null,
                                )
                            }
                        }
                        CommunityHomeTab.Following -> {
                            val discover: @Composable () -> Unit = {
                                Row(horizontalArrangement = Arrangement.Center) {
                                    TextButton(onClick = { selectTab(CommunityHomeTab.Circles) }) { Text("圈子") }
                                    TextButton(onClick = { selectTab(CommunityHomeTab.Recommended) }) { Text("头条") }
                                }
                            }
                            if (sessionId == null) {
                                CommunityGuestFollowing(followingList, top, bottom, viewModel::openLogin, discover)
                            } else if (following != null) {
                                val empty = stringResource(R.string.community_following_empty)
                                PullRefreshQuote(onRefresh = {
                                    authorRefresh++
                                    following.load(reset = true)
                                }, topInset = top) {
                                    CommunityHeadlines(
                                        following, followingList, top, bottom, search, actions, authors, userId,
                                        boardNames, empty, emptyAction = discover,
                                    )
                                }
                            }
                        }
                        CommunityHomeTab.Hot -> if (hot != null && online != null) {
                            PullRefreshQuote(onRefresh = {
                                coroutineScope {
                                    launch { online.load() }
                                    hot.load(reset = true)
                                }
                            }, topInset = top) {
                                CommunityHotList(hot, online, hotList, top, bottom, search, actions)
                            }
                        }
                        CommunityHomeTab.Circles -> {
                            PullRefreshQuote(onRefresh = {
                                coroutineScope {
                                    joined?.let { launch { it.load() } }
                                    circles.load(reset = true)
                                }
                            }, topInset = top) {
                                CommunityCircles(circles, joined, actions, sessionId, viewModel::openLogin, search,
                                    circleGrid, top, PaddingValues(bottom = bottom), wide)
                            }
                        }
                    }
                }
            }
            if (postRestriction != null) Button(
                onClick = {}, enabled = false,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = maxOf(navigation, bottomBarInset) + 6.dp),
                colors = ButtonDefaults.buttonColors(disabledContainerColor = AppColors.ChipIdle,
                    disabledContentColor = AppColors.TextSecondary),
            ) { Text(postRestriction) }
            else AnimatedVisibility(
                visible = showFab,
                modifier = publishModifier(maxOf(navigation, bottomBarInset)),
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
            ) {
                cn.tonglu.app.ui.MainPublishButton("发帖", Modifier) {
                    actions.compose(CommunityComposeTarget())
                }
            }
        }
    })
}

@Composable
internal fun CommunityChannelHeader(
    session: LocalSession?, search: String, onSearchChange: (String) -> Unit, onClear: () -> Unit,
    tab: CommunityHomeTab, onSelect: (CommunityHomeTab) -> Unit, notifications: (@Composable () -> Unit)?,
    openSearch: (() -> Unit)?,
    range: CommunityScope, schoolSelected: Boolean, onScope: (CommunityScope) -> Unit,
    onProfile: () -> Unit,
    banner: (@Composable () -> Unit)?,
) {
    val enabled = !OverlayDismissGuard.cooling()
    val hidden = cn.tonglu.app.ui.glass.LocalBarHiddenFraction.current
    // 搜索和轮播一同收起，范围和频道仍可操作。
    Column(
        Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            val f = if (search.isEmpty()) hidden().coerceIn(0f, 1f) else 0f
            val h = (p.height * (1f - f)).roundToInt()
            layout(p.width, h) { p.placeWithLayer(0, h - p.height) { alpha = 1f - f } }
        },
    ) {
        Row(
            Modifier.fillMaxWidth()
                .padding(top = GlassTokens.TopBarVerticalMarginDp.dp, start = 12.dp, end = 12.dp)
                .height(GlassTokens.TopBarHeightDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TopBarAvatar(session?.displayName, session?.avatarUrl, enabled, 34.dp, onProfile)
            if (openSearch != null) GlobalSearchEntry(Modifier.weight(1f), enabled, openSearch)
            else SearchField(
                search, onSearchChange, modifier = Modifier.weight(1f), enabled = enabled,
                hint = "搜索帖子、话题、圈子", appGlass = true,
            )
            if (search.isNotEmpty()) IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Close, stringResource(R.string.community_close_search), tint = AppColors.TextSecondary)
            }
            SchoolLabel(enabled)
        }
        if (banner != null) CommunityBannerFrame(banner)
    }
    SchoolVisitorBanner(Modifier.padding(horizontal = 12.dp))
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup().padding(start = 12.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            communityFeedTabs.forEach { channel ->
                val selected = channel == tab
                val reveal = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
                Box(
                    Modifier.bringIntoViewRequester(reveal).sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                        .selectable(selected, enabled = enabled, role = Role.Tab, onClick = { onSelect(channel) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(channel.label), Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                        color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                        fontSize = if (selected) 18.sp else 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1)
                    if (selected) Box(Modifier.align(Alignment.BottomCenter).size(width = 24.dp, height = 3.dp)
                        .background(AppColors.Accent, AppSurfaceCapsule))
                }
            }
        }
        CommunityScopePicker(range, schoolSelected, enabled, onScope)
        notifications?.invoke()
    }
    HorizontalDivider(color = AppColors.Divider)
}

@Composable
private fun CommunityScopePicker(
    range: CommunityScope, schoolSelected: Boolean, enabled: Boolean, onScope: (CommunityScope) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.testTag("CommunityScopePicker").height(32.dp).clip(AppSurfaceCapsule)
                .background(AppColors.ChipIdle).clickable(enabled = enabled, role = Role.Button) { expanded = true }
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(range.label, color = AppColors.TextPrimary, fontSize = 13.sp, maxLines = 1)
            Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp), tint = AppColors.TextSecondary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            CommunityScope.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    enabled = enabled && (schoolSelected || option == CommunityScope.PROVINCE),
                    onClick = {
                        expanded = false
                        onScope(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun rememberFollowingPosts(
    viewModel: AppViewModel, sessionId: String, userId: String?, scope: String?, schoolId: String?,
): CommunityList<PostDto> {
    val followedAuthors = remember { mutableMapOf<String, Boolean>() }
    var joinedIds by remember { mutableStateOf(emptySet<String>()) }
    return rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "关注的帖子加载失败", include = {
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
            val page = communityFollowing(bearer, cursor, scope, schoolId)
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
