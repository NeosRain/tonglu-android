package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.publishModifier
import cn.tonglu.app.ui.PageGutter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import cn.tonglu.app.ui.glass.mainHeaderContentWidth
import cn.tonglu.app.ui.mainHeaderFade
import cn.tonglu.app.ui.fabVisible
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.saveable.rememberSaveable
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.data.school.defaultCommunityScope
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolVisitorBanner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import cn.tonglu.app.ui.glass.MainSearchBar
import cn.tonglu.app.ui.glass.MainSearchMode
import cn.tonglu.app.ui.glass.SearchScopeButton
import androidx.compose.material.icons.rounded.LocalFireDepartment
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.LocalMainTopBarScroll
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.glass.topBarScrollPx
import cn.tonglu.app.ui.glass.topEdgeFade
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.nav.settleOnRelease
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.profile.LocalOpenPublicProfile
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
    covered: Boolean,
    showAvatar: Boolean = false,
    avatarName: String? = null,
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
    showNotifications: Boolean = false,
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    backdrop: LayerBackdrop? = null,
    headerBackdrop: LayerBackdrop? = null,
    openSearch: (() -> Unit)? = null,
) {
    var visited by remember { mutableStateOf(visible) }
    if (visible && !visited) SideEffect { visited = true }
    if (!visible && !visited) return

    // 旧 Pager 按下标保存，位置 2 以前是热榜。新状态按频道名恢复，避免误进圈子。
    var savedTab by rememberSaveable { mutableStateOf<String?>(null) }
    val pager = remember {
        PagerState(
            currentPage = communityFeedTabs.indexOf(restoreCommunityHomeTab(savedTab)),
            pageCount = { communityFeedTabs.size },
        )
    }
    LaunchedEffect(pager.settledPage) { savedTab = communityFeedTabs[pager.settledPage].savedValue }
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
    var savedRange by rememberSaveable(schoolId) { mutableStateOf(defaultCommunityScope(schoolId)) }
    // 恢复出来的「本校」可能已经没有学校可对应，这时只能看全省。
    val range = if (schoolId == null) CommunityScope.PROVINCE else savedRange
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
            actions.interactions.comments.refreshed(loadCommunityFeedPage(loadScopedFeed, "recommended", cursor, page))
        }
    } else null
    val following = if (requested(CommunityHomeTab.Following) && sessionId != null) {
        key(sessionId, revision, followingRevision, followChanges, scopeQuery, schoolId) {
            rememberFollowingPosts(viewModel, sessionId, userId, scopeQuery, schoolId, actions.interactions.comments)
        }
    } else null
    val joinedError = stringResource(R.string.community_joined_boards_failed)
    val joined = if (requested(CommunityHomeTab.Circles) && sessionId != null) key(sessionId, revision) {
        rememberCommunityResource(joinedError) { viewModel.communityAuthorized(sessionId) { communityJoinedBoards(it) } }
    } else null

    val headlinesList = rememberLazyListState()
    val followingList = rememberLazyListState()
    val circleGrid = rememberLazyGridState()
    BindMainTopBarScroll {
        when (communityFeedTabs[pager.currentPage]) {
            CommunityHomeTab.Recommended -> headlinesList.topBarScrollPx()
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
    val openHot = {
        focus.clearFocus()
        actions.navigate(CommunityDestination.Hot(range, boardNames, search))
    }
    val heightDp = LocalConfiguration.current.screenHeightDp
    // 列表不在顶部时横幅必须收着，否则会盖住帖子（issue #105）。
    val awayFromTop by remember { derivedStateOf { headlinesList.firstVisibleItemIndex > 0 } }
    val bannerCollapse by animateFloatAsState(if (awayFromTop) 1f else 0f, label = "community banner")
    val headlineBanner: (@Composable () -> Unit)? = banner?.let { content ->
        { content(openHot) }
    }
    val header: @Composable () -> Unit = {
        CommunityChannelHeader(
            search, onSearchChange, closeSearch, tab, selectTab, openSearch, openHot,
            range, schoolId != null, onScope = { savedRange = it },
            banner = headlineBanner.takeIf { showBannerBelowSearch(tab, search, heightDp) },
            bannerCollapse = { bannerCollapse },
            backdrop = backdrop, topInset = topInset,
            showAvatar = showAvatar,
            avatarName = avatarName,
            avatarPath = avatarPath,
            onAvatarClick = onAvatarClick,
            showNotifications = showNotifications,
            notificationCount = notificationCount,
            onOpenNotifications = onOpenNotifications,
            onChangeSchool = { schools?.sheetOpen = true },
        )
    }
    val headerModifier = Modifier.mainHeaderFade()
        .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)
    CommunityFeedLayout(0.dp, header, headerModifier = headerModifier, underlap = backdrop != null, content = { top ->
        Box(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalMainTopBarScroll provides null) {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize().nestedScroll(fabScroll).topEdgeFade(top)
                        .settleOnRelease(pager)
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
                        CommunityHomeTab.Circles -> {
                            val inset = if (wide) WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
                                else bottomBarInset
                            CommunityCircles(circles, joined, actions, session, viewModel, search, scopeQuery,
                                visible && !covered && tab == CommunityHomeTab.Circles,
                                circleGrid, top, PaddingValues(bottom = inset + 16.dp))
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
    search: String, onSearchChange: (String) -> Unit, onClear: () -> Unit,
    tab: CommunityHomeTab, onSelect: (CommunityHomeTab) -> Unit,
    openSearch: (() -> Unit)?, onHot: () -> Unit,
    range: CommunityScope, schoolSelected: Boolean, onScope: (CommunityScope) -> Unit,
    banner: (@Composable () -> Unit)?,
    bannerCollapse: () -> Float = { 0f },
    backdrop: LayerBackdrop? = null, topInset: Dp = 0.dp,
    showAvatar: Boolean = false,
    avatarName: String? = null,
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
    showNotifications: Boolean = false,
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onChangeSchool: () -> Unit = {},
) {
    MainSearchBar(
        backdrop = backdrop,
        topInset = topInset,
        showAvatar = showAvatar,
        avatarName = avatarName,
        avatarPath = avatarPath,
        onAvatarClick = onAvatarClick,
        showNotifications = showNotifications,
        notificationCount = notificationCount,
        onOpenNotifications = onOpenNotifications,
        scope = { enabled ->
            CommunityScopePicker(range, schoolSelected, enabled, onScope, onChangeSchool)
        },
        searchMode = if (openSearch != null) MainSearchMode.Open(openSearch)
            else MainSearchMode.Edit(search, onSearchChange),
        searchHint = "搜帖子、话题",
        below = { enabled -> CommunityChannelTabs(tab, onSelect, onHot, enabled) },
    )
    val hidden = cn.tonglu.app.ui.glass.LocalBarHiddenFraction.current
    // 轮播随上滑收起，范围和频道仍可操作。
    Column(
        Modifier.mainHeaderContentWidth().fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            val f = if (search.isEmpty()) maxOf(hidden(), bannerCollapse()).coerceIn(0f, 1f) else 0f
            val h = (p.height * (1f - f)).roundToInt()
            layout(p.width, h) { p.placeWithLayer(0, h - p.height) { alpha = 1f - f } }
        },
    ) {
        if (banner != null) CommunityBannerFrame(banner)
    }
    SchoolVisitorBanner(Modifier.mainHeaderContentWidth().padding(horizontal = 12.dp))
}

@Composable
private fun CommunityScopePicker(
    range: CommunityScope, schoolSelected: Boolean, enabled: Boolean, onScope: (CommunityScope) -> Unit,
    onChangeSchool: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        SearchScopeButton(
            label = range.label,
            enabled = enabled,
            onClick = { expanded = true },
            testTag = "CommunityScopePicker",
        )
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
            DropdownMenuItem(
                text = { Text("换学校…") },
                enabled = enabled,
                onClick = {
                    expanded = false
                    onChangeSchool()
                },
            )
        }
    }
}

@Composable
private fun CommunityChannelTabs(
    tab: CommunityHomeTab, onSelect: (CommunityHomeTab) -> Unit, onHot: () -> Unit, enabled: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup().padding(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            communityFeedTabs.forEach { channel ->
                val selected = channel == tab
                val reveal = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
                Box(
                    Modifier.bringIntoViewRequester(reveal).sizeIn(minWidth = 44.dp, minHeight = 48.dp)
                        .selectable(selected, enabled = enabled, role = Role.Tab, onClick = { onSelect(channel) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(channel.label), Modifier.padding(horizontal = 3.dp, vertical = 9.dp),
                        color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
                        fontSize = if (selected) 18.sp else 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1)
                    if (selected) Box(Modifier.align(Alignment.BottomCenter).size(width = 24.dp, height = 3.dp)
                        .background(AppColors.Accent, AppSurfaceCapsule))
                }
            }
        }
        Row(
            Modifier.heightIn(min = 48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onHot)
                .semantics { contentDescription = "热榜" }
                .padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp), tint = AppColors.Danger)
            Text("热榜", color = AppColors.TextPrimary, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun rememberFollowingPosts(
    viewModel: AppViewModel, sessionId: String, userId: String?, scope: String?, schoolId: String?,
    comments: PostCommentCounts,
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
            val page = comments.refreshed(communityFollowing(bearer, cursor, scope, schoolId))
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
