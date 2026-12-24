package cn.tonglu.app.ui

import cn.tonglu.app.ui.components.SettingsGroup
import cn.tonglu.app.ui.components.SettingsNote
import cn.tonglu.app.ui.components.SettingsTopBar
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.data.school.defaultCommunityScope
import cn.tonglu.app.ui.school.LocalSchoolNavigation

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import cn.tonglu.app.data.*
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.tools.ToolCatalog
import cn.tonglu.app.ui.tools.ToolIcon
import cn.tonglu.app.ui.tools.ToolLab
import cn.tonglu.app.ui.glass.LocalScrimUnderlay
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.glass.blurScrimUnderlay
import cn.tonglu.app.ui.glass.topEdgeFade
import cn.tonglu.app.ui.clubs.*
import cn.tonglu.app.ui.books.BooksAction
import cn.tonglu.app.ui.books.BooksEntry
import cn.tonglu.app.ui.books.LocalBooksAccess
import cn.tonglu.app.ui.community.*
import cn.tonglu.app.ui.square.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private fun Modifier.hideCoveredCommunityLayer(covered: Boolean): Modifier =
    if (covered) clearAndSetSemantics { hideFromAccessibility() } else this

/** 分组列表里的彩色图标块（ColorOS / iOS 设置页同款）。 */
@Composable
private fun FeatureTile(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .55f))
    }
}

/** 页头：大标题 + 副标题，右侧一枚主操作胶囊。 */
@Composable
private fun CommunityHeader(title: String, subtitle: String, action: String?, actionIcon: ImageVector?,
    onBack: (() -> Unit)?, onAction: () -> Unit) {
    GlassTopBar(Modifier.padding(start = if (onBack != null) 4.dp else 20.dp, end = 16.dp)) {
        if (onBack != null) BackButton(onClick = onBack)
        Column(Modifier.weight(1f)) {
            Text(title, color = AppColors.TextPrimary, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (action != null) Button(onClick = onAction, modifier = Modifier.launchOrigin(), shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
            if (actionIcon != null) { Icon(actionIcon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
            Text(action, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** 快捷入口胶囊：图标 + 文字，浅色底。 */
@Composable
private fun ShortcutPill(label: String, icon: ImageVector, onClick: () -> Unit) {
    val origin = rememberLaunchSource(label, 24.dp)
    Surface(onClick = { origin.launch(onClick) }, modifier = Modifier.launchOrigin(origin),
        shape = RoundedCornerShape(50), color = AppColors.ChipIdle) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = AppColors.TextPrimary, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun LaboratoryScreen(preferences: ToolPreferences, focusId: String?, onClose: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val enabled = preferences.labEnabled
    val opened = ToolLab.items.filter { it.id in enabled }
    Box(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            SettingsTopBar("实验室", onBack = onClose)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PageGutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                SettingsNote("这些功能还在测试，打开后会出现在「全部工具」里。")
                ToolLab.groups.forEach { group ->
                    val closed = group.items.filter { ToolLab.isClosed(it.id, enabled) }
                    if (closed.isNotEmpty()) LabItems(group.title, closed, false, focusId, preferences::setLabEnabled)
                }
                if (opened.isNotEmpty()) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                        Text("已开启 ${opened.size} 项", color = AppColors.TextPrimary)
                        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            if (expanded) "收起" else "展开", tint = AppColors.TextSecondary)
                    }
                    if (expanded) LabItems(null, opened, true, null, preferences::setLabEnabled)
                }
            }
        }
    }
}

@Composable
private fun LabItems(title: String?, items: List<ToolLab.Item>, enabled: Boolean, focusId: String?, onChange: (String, Boolean) -> Unit) {
    SettingsGroup(title) {
        items.forEach { item -> key(item.id) {
            val entry = ToolCatalog.entries.first { it.id == item.id }
            val focus = if (item.id == focusId) {
                val requester = remember { BringIntoViewRequester() }
                LaunchedEffect(requester) {
                    withFrameNanos { }
                    requester.bringIntoView()
                }
                Modifier.bringIntoViewRequester(requester).background(AppColors.Accent.copy(alpha = .12f))
            } else Modifier
            Row(focus.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = { onChange(item.id, it) })
                .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolIcon(entry.icon, entry.tint, size = 38.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                        Text("测试中", Modifier.background(AppColors.Warning.copy(alpha = .1f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                            color = AppColors.Warning, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(item.description, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = enabled, onCheckedChange = null)
            }
        } }
    }
}

internal enum class ProfileCommunityContent { Posts, Favorites, Detail }

@Composable
internal fun LaboratoryCommunityScreen(state: AppUiState, viewModel: AppViewModel,
    onClose: () -> Unit, onOpenMaterial: (String) -> Unit, topInset: Dp = 0.dp, mainSearch: String? = null,
    visible: Boolean = true, clubsOnly: Boolean = false, initialClubId: String? = null, communityClub: Boolean = false,
    onCommunityNavigate: ((CommunityDestination) -> Unit)? = null,
    onLayerVisibilityChanged: ((Boolean) -> Unit)? = null,
    glassUnderlap: Boolean = false,
    mainHeader: (@Composable (topInset: Dp) -> Unit)? = null,
    onMainSearchChange: ((String) -> Unit)? = null,
    openMainSearch: (() -> Unit)? = null,
    showAvatar: Boolean = false,
    avatarName: String? = null,
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
    showNotifications: Boolean = false,
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    /** App Links / taimilin:// 带进来的帖子 id；打开后回调 [onInitialPostOpened]。 */
    initialPostId: String? = null,
    onInitialPostOpened: () -> Unit = {},
    bottomBarInset: Dp = 0.dp,
    profileContent: ProfileCommunityContent? = null,
    initialPostClubRef: ClubPostRef? = null,
    initialTopicId: String? = null,
    wideCommunity: Boolean = false,
    mainBackdrop: LayerBackdrop? = null,
    mainHeaderBackdrop: LayerBackdrop? = null,
) {
    val community = viewModel.community
    val communityState by community.state.collectAsState()
    val clubs = viewModel.clubs
    val clubState by clubs.state.collectAsState()
    val staff = viewModel.staff
    val staffState by staff.state.collectAsState()
    fun closeLayer(action: () -> Unit) { OverlayDismissGuard.arm(); action() }
    val sessionId = state.session?.sessionId
    val destinations = remember(sessionId, initialTopicId) {
        mutableStateListOf<CommunityDestination>().apply {
            initialTopicId?.let { add(CommunityDestination.Topic(it)) }
        }
    }
    var legacy by remember { mutableStateOf<Boolean?>(null) }
    val modernCommunity = legacy == false || communityClub
    var capabilityError by remember { mutableStateOf<String?>(null) }
    var capabilityAttempt by remember { mutableIntStateOf(0) }
    var localFeedRevision by remember { mutableIntStateOf(0) }
    val feedRevision = localFeedRevision + staffState.staffRevision
    var openedClubId by remember { mutableStateOf<String?>(null) }
    var showClubLayer by remember { mutableStateOf(false) }
    var pendingDestination by remember { mutableStateOf<CommunityDestination?>(null) }
    var pendingBoardOrigin by remember { mutableStateOf<ContainerOrigin?>(null) }
    var detailPostId by remember { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<PostDto?>(null) }
    var openedPack by remember { mutableStateOf<LinkedPackDto?>(null) }
    val showMyPosts = profileContent == ProfileCommunityContent.Posts
    val showFavorites = profileContent == ProfileCommunityContent.Favorites
    val profileDetail = profileContent == ProfileCommunityContent.Detail
    val context = LocalContext.current
    val interactionScope = rememberCoroutineScope()
    val interactions = remember(viewModel, sessionId, context) {
        CommunityPostInteractions(viewModel, sessionId, interactionScope, context)
    }
    var hideOnClose by remember { mutableStateOf(false) }
    var followChanged by remember { mutableStateOf(false) }
    var followingRevision by remember { mutableIntStateOf(0) }
    var composeTarget by remember(sessionId) { mutableStateOf<CommunityComposeTarget?>(null) }
    var composeOrigin by remember(sessionId) { mutableStateOf<ContainerOrigin?>(null) }
    var editingDraft by remember(sessionId) { mutableStateOf<CommunityDraft?>(null) }
    var showDraftList by remember(sessionId) { mutableStateOf(false) }
    val username = state.session?.username
    val draftStore = remember(username, context) {
        username?.let { communityDraftStore(context, it) }
    }
    var drafts by remember(draftStore) { mutableStateOf(emptyList<CommunityDraft>()) }
    fun updateDrafts(update: () -> List<CommunityDraft>): Boolean = try {
        drafts = update()
        true
    } catch (error: Exception) {
        Log.w("CommunityDraft", "本机草稿操作失败（${error.javaClass.simpleName}）")
        Toast.makeText(context, "本机草稿读写失败", Toast.LENGTH_SHORT).show()
        false
    }
    LaunchedEffect(draftStore) { if (draftStore != null) updateDrafts(draftStore::all) }
    val booksAccess = LocalBooksAccess.current
    val showingComposer = composeTarget != null || editingDraft != null || showDraftList
    var showClubCreate by remember { mutableStateOf(false) }
    var clubDraftName by rememberSaveable { mutableStateOf("") }
    var clubDraftCategory by rememberSaveable { mutableStateOf("") }
    var clubDraftDescription by rememberSaveable { mutableStateOf("") }
    var activeActivity by remember { mutableStateOf<ClubActivityDto?>(null) }
    var clubsRequested by remember(sessionId) { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val showingOtherLayer = showClubLayer || showMyPosts || showFavorites || detailPostId != null ||
        openedPack != null || showClubCreate || activeActivity != null
    if (onLayerVisibilityChanged != null) {
        val showingLayer = destinations.isNotEmpty() || showingOtherLayer
        SideEffect { onLayerVisibilityChanged(showingLayer) }
        DisposableEffect(Unit) { onDispose { onLayerVisibilityChanged(false) } }
    }
    val effectiveSearch = mainSearch ?: search
    val schools = LocalSchoolNavigation.current
    val featuredSchoolId = schools?.school?.id
    val featuredScope = defaultCommunityScope(featuredSchoolId).query.takeIf { schools?.assignmentReady == true }
    val clubWorkspace = rememberClubWorkspaceState(clubs::refreshMyClubsMembership)
    val clubActivityActions = remember(viewModel) {
        ClubActivityActions(loadActivities = clubs::clubActivities,
            loadPostBody = { viewModel.apiOrNull().postDetail(it).body },
            loadMyRsvps = { clubs.myClubRsvps() },
            rsvp = { id, status -> clubs.rsvpClubActivity(id, status) })
    }
    suspend fun loadCapability() {
        if (clubsOnly || showMyPosts || initialTopicId != null) return
        capabilityError = null
        communityResult { viewModel.apiOrNull().supportsCommunity() }
            .onSuccess { legacy = !it }
            .onFailure { capabilityError = communityErrorMessage(it, "社区加载失败") }
    }
    LaunchedEffect(clubsOnly, capabilityAttempt, showMyPosts, initialTopicId) { loadCapability() }
    LaunchedEffect(clubsOnly, legacy, sessionId) {
        if (clubsOnly && sessionId != null) {
            clubs.refreshClubs()
            clubsRequested = true
        }
    }
    LaunchedEffect(legacy, profileContent, staffState.staffRevision) {
        if (!clubsOnly && legacy == true && profileContent == null) community.refreshPosts()
    }
    var initialClubOpened by remember(initialClubId) { mutableStateOf(false) }
    LaunchedEffect(initialClubId, clubState.clubs, sessionId) {
        if (!initialClubOpened && sessionId != null && initialClubId != null) {
            clubState.clubs.firstOrNull { it.id == initialClubId }?.let {
                initialClubOpened = true
                clubWorkspace.open(it.toTarget())
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (detailPostId != null) community.closePost() }
    }
    fun navigate(destination: CommunityDestination) {
        val previous = destinations.indexOf(destination)
        if (previous == -1) destinations.add(destination)
        else while (destinations.lastIndex > previous) destinations.removeAt(destinations.lastIndex)
    }
    fun openPost(post: PostDto) {
        val privatePost = post.visibility == "MEMBERS" || post.visibility == "COHORT"
        if (privatePost) {
            val clubId = post.clubId ?: return
            if (sessionId == null) return
            community.openClubPost(clubId, post.channelId, post.id)
        } else community.openPost(post.id)
        detailPostId = post.id
    }
    val publishGate = LocalPublishGate.current
    var deletingPost by remember { mutableStateOf<PostDto?>(null) }
    fun removePost(id: String, done: (Boolean) -> Unit) = community.deletePost(id) { deleted ->
        if (deleted) {
            interactions.hidden[id] = Unit
            localFeedRevision++
        }
        done(deleted)
    }
    val actions = CommunityActions(::navigate, ::openPost, {
        if (sessionId == null) viewModel.openLogin() else reportTarget = it
    }, { openedPack = it },
        compose = {
            val origin = LaunchOrigin.takeContainer()
            val restriction = schools?.postRestriction
            if (restriction != null) Toast.makeText(context, restriction, Toast.LENGTH_SHORT).show()
            else if (sessionId == null) viewModel.openLogin()
            else if (publishGate?.pass() != false) {
                composeOrigin = origin
                composeTarget = it
            }
        },
        openClub = { openedClubId = it; showClubLayer = true },
        createClub = { if (sessionId == null || publishGate?.pass() != false) showClubCreate = true },
        refreshFeeds = { localFeedRevision++ },
        interactions = interactions,
        userId = state.session?.userId,
        deletePost = { deletingPost = it },
    )
    deletingPost?.let { post ->
        DeletePostDialog(onDismiss = { deletingPost = null }) { removePost(post.id) {} }
    }
    val showFeed = !clubsOnly && profileContent == null && legacy != null
    var bannerRequested by remember { mutableStateOf(false) }
    LaunchedEffect(visible, showFeed) {
        if (visible && showFeed) bannerRequested = true
    }
    val managedBanners = if (bannerRequested && legacy == false && mainSearch != null) {
        rememberCommunityResource("首页横幅加载失败") { viewModel.apiOrNull().communityHomeBanners() }
    } else null
    val useFallbackBanners = bannerRequested &&
        (managedBanners == null || managedBanners.error != null || managedBanners.value?.isEmpty() == true)
    val featured = if (useFallbackBanners && legacy == false) key(staffState.staffRevision, featuredScope, featuredSchoolId) {
        rememberCommunityResource("精选帖加载失败") {
            communityFeaturedPosts(viewModel.apiOrNull().scopedCommunityFeed("featured", null, null, featuredScope, featuredSchoolId))
        }
    } else null
    val activities = if (useFallbackBanners) rememberCommunityResource("近期活动加载失败") {
        CommunityActivityBannerApi.service.upcoming()
    } else null
    val featuredPosts = featured?.value.orEmpty().filterNot { it.id in interactions.hidden }
    val upcomingActivities = activities?.value.orEmpty()
    val managed = managedBanners?.value.orEmpty()
    val banner: (@Composable (onHot: () -> Unit) -> Unit)? =
        if (featuredPosts.isEmpty() && upcomingActivities.isEmpty() && managed.isEmpty()) null else {
        { onHot ->
            CommunityBanner(featuredPosts, upcomingActivities,
                visible = visible && !showingOtherLayer && destinations.isEmpty() && !showingComposer && reportTarget == null,
                onPost = actions.openPost, onActivity = { activeActivity = it },
                appGlass = onMainSearchChange != null && legacy == false,
                managed = managed, onManaged = { banner ->
                    when (banner.target) {
                        "/hot/today" -> onHot()
                        "app:guide" -> actions.navigate(CommunityDestination.Rules)
                        else -> openCommunityBannerContact(context, banner.target)
                    }
                })
        }
    }
    val legacyBanner: (@Composable () -> Unit)? = banner?.let { content -> { content {} } }
    val bannerStatus: (@Composable () -> Unit)? =
        if (managedBanners?.error == null && featured?.error == null && activities?.error == null) null else {
        {
            managedBanners?.error?.let { CommunityStatus(error = it) { managedBanners.attempt++ } }
            featured?.error?.let { CommunityStatus(error = it) { featured.attempt++ } }
            activities?.error?.let { CommunityStatus(error = it) { activities.attempt++ } }
        }
    }
    val refreshBanner: suspend () -> Unit = {
        coroutineScope {
            managedBanners?.let { launch { it.load() } }
            featured?.let { launch { it.load() } }
            activities?.let { launch { it.load() } }
        }
    }
    // 深链打开帖子：和列表点击走**同一条** openPost + detailPostId 的路，
    // 详情页、返回、举报、点赞收藏都复用现有实现。
    LaunchedEffect(initialPostId, initialPostClubRef) {
        val id = initialPostId ?: return@LaunchedEffect
        if (detailPostId != id) {
            detailPostId = id
            val club = initialPostClubRef
            if (club == null) community.openPost(id) else community.openClubPost(club.clubId, club.channelId, id)
        }
        onInitialPostOpened()
    }
    val header: @Composable () -> Unit = {
        if (clubsOnly || legacy == true && mainSearch == null) CommunityHeader(
            title = if (clubsOnly) "社团" else "社区",
            subtitle = if (clubsOnly) "找到同好，参加社团活动" else "校园动态、求助、二手与学习资源",
            action = if (!clubsOnly) null else if (sessionId == null) "登录" else "创建社团",
            actionIcon = if (sessionId == null) Icons.AutoMirrored.Rounded.Login else Icons.Rounded.Add,
            onBack = if (mainSearch == null) onClose else null,
            onAction = {
                if (sessionId == null) viewModel.openLogin()
                else showClubCreate = true
            },
        )
        if (clubsOnly && clubWorkspace.target != null) ClubWorkspaceHeader(
            clubWorkspace, state.session != null, clubs::joinClub,
            membership = clubState.clubMembership().of(clubWorkspace.target!!.id))
        if (mainSearch == null && !clubsOnly && legacy != true) {
            BackButton(onClick = onClose)
        }
        if (mainSearch == null) TextField(value = search, onValueChange = { search = it },
            label = { Text(if (clubsOnly) "搜索社团" else "搜索帖子") },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(focusedContainerColor = AppColors.ChipIdle, unfocusedContainerColor = AppColors.ChipIdle, focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
        if (legacy == true) Row(Modifier.padding(horizontal = 12.dp)) {
            TextButton(onClick = { openedClubId = null; showClubLayer = true }) { Text("社团") }
            CommunityRulesLink { navigate(CommunityDestination.Rules) }
        }
    }
    val modernMainFeed = mainSearch != null && legacy == false
    val legacyMainUnderlap = legacy == true && mainBackdrop != null
    val overlayHeader: (@Composable () -> Unit)? = when {
        legacyMainUnderlap -> { { mainHeader?.invoke(0.dp); header() } }
        glassUnderlap && legacy != null && !modernMainFeed -> header
        else -> null
    }
    val detailUnderlay = remember { ScrimUnderlay() }
    if (profileContent == null) Column(Modifier.fillMaxSize().blurScrimUnderlay(detailUnderlay::progress)
        .hideCoveredCommunityLayer(destinations.isNotEmpty() || showingOtherLayer || showingComposer)
        .then(if (!modernMainFeed && !legacyMainUnderlap && mainBackdrop != null) Modifier.layerBackdrop(mainBackdrop) else Modifier)
        .background(if (modernMainFeed) Color.Transparent else if (mainSearch != null) AppColors.Canvas else AppColors.CanvasOpaque)
        // 主搜索栏自己把底色铺到状态栏，外层不再留白，否则加载时顶上会露出一条灰底。
        .padding(top = if (overlayHeader == null && !modernMainFeed && mainHeader == null) topInset else 0.dp)
        .then(when {
            modernMainFeed -> Modifier
            mainSearch != null -> Modifier.navigationBarsPadding()
            else -> Modifier.safeDrawingPadding()
        })) {
        if (!modernMainFeed && !legacyMainUnderlap) mainHeader?.invoke(topInset)
        if (overlayHeader == null) header()
        Box(Modifier.weight(1f)) {
            if (!clubsOnly) when (legacy) {
                true -> {
                    val feed: @Composable (Dp) -> Unit = { headerHeight ->
                        Box(Modifier.fillMaxSize().then(if (mainBackdrop != null)
                            Modifier.topEdgeFade(headerHeight).layerBackdrop(mainBackdrop) else Modifier)) {
                            SquareScreen(
                                communityState, effectiveSearch, onRefresh = community::refreshPosts, onReport = { reportTarget = it },
                                onOpen = ::openPost, onOpenPack = { openedPack = it },
                                onPullRefresh = { category ->
                                    coroutineScope {
                                        launch { community.refreshPostsAndAwait(category) }
                                        launch { loadCapability() }
                                        refreshBanner()
                                    }
                                },
                                feedHeaderHeight = headerHeight,
                                banner = legacyBanner, bannerStatus = bannerStatus, bottomBarInset = bottomBarInset,
                                fixedTabs = mainHeader != null && !LocalGlassNavigationEnabled.current,
                                onCompose = { actions.compose(CommunityComposeTarget()) },
                            )
                        }
                    }
                    if (overlayHeader != null) {
                        CommunityFeedLayout(topInset, overlayHeader, feed,
                            headerModifier = if (mainHeaderBackdrop != null) Modifier.layerBackdrop(mainHeaderBackdrop)
                                else Modifier.background(AppColors.CanvasOpaque))
                    } else feed(0.dp)
                }
                false -> Column(Modifier.fillMaxSize()) {
                    CommunityHome(viewModel, state.session, effectiveSearch,
                        onMainSearchChange ?: { search = it }, feedRevision, actions,
                        banner, bannerStatus, refreshBanner, bottomBarInset,
                        topInset = if (modernMainFeed) topInset else 0.dp, followingRevision = followingRevision,
                        wide = wideCommunity, visible = visible,
                        showAvatar = showAvatar, avatarName = avatarName, avatarPath = avatarPath,
                        onAvatarClick = onAvatarClick,
                        showNotifications = showNotifications,
                        notificationCount = notificationCount, onOpenNotifications = onOpenNotifications,
                        covered = destinations.isNotEmpty() || showingOtherLayer || showingComposer,
                        backdrop = mainBackdrop, headerBackdrop = mainHeaderBackdrop, openSearch = openMainSearch)
                }
                null -> CommunityStatus(busy = capabilityError == null, error = capabilityError) { capabilityAttempt++ }
            }
            else if (sessionId == null) Column(Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                FeatureTile(Icons.Rounded.Groups, Color(0xFFD46F1F), 64.dp)
                Text("登录后加入社团", color = AppColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 18.dp))
                Text("查看社团频道、报名活动，和同好一起交流。", color = AppColors.TextSecondary, fontSize = 14.sp,
                    lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
                Button(onClick = viewModel::openLogin, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp)) { Text("登录或注册", fontSize = 15.sp) }
            }
            else if (initialClubId != null && !initialClubOpened) {
                val loading = !clubsRequested || clubState.clubsLoading
                CommunityStatus(
                    busy = loading,
                    error = clubState.clubsError ?: "未找到该社团".takeUnless { loading },
                    onNext = clubs::refreshClubs,
                )
            } else {
                    ClubsScreen(
                        state = clubState,
                        search = effectiveSearch,
                        requested = clubsRequested,
                        signedIn = true,
                        myUserId = state.session.userId,
                        topInset = 0.dp,
                        onJoin = clubs::joinClub,
                        workspace = clubWorkspace,
                        visible = visible,
                        // 「我的社团关系」快照：由服务端 `clubs/mine` 算好，界面只做展示与优先级判定。
                        membership = clubState.clubMembership(),
                        onRetry = clubs::refreshClubs,
                        // 团长管理动作：只有负责人会用到它（ClubsScreen 里按身份决定要不要往下传）。
                        adminActions = ClubAdminActions(
                            loadRequests = clubs::clubJoinRequests,
                            review = clubs::reviewClubJoinRequest,
                        ),
                        channelActions = ClubChannelActions(
                            loadChannels = clubs::clubChannels,
                            loadMessages = { id, before -> clubs.clubMessages(id, before) },
                            send = { id, text, reply -> clubs.sendClubMessage(id, text, reply) },
                            delete = clubs::deleteClubMessage,
                        ),
                        // 社团帖流（C2 壳；C0 契约 §3.2）：与频道动作分开注入 —— 讨论频道
                        // 主版式换帖子流，历史消息保留 IM 入口。打开帖子走社团路由详情层。
                        postsActions = ClubChannelPostsActions(
                            loadPosts = { clubId, channelId, cursor -> clubs.clubPosts(clubId, channelId, cursor) },
                            createPost = { clubId, channelId, cohortYear, category, body, title ->
                                clubs.createClubPost(clubId, channelId, cohortYear, category, body, title)
                            },
                        ),
                        onOpenPost = { clubId, channelId, postId ->
                            detailPostId = postId
                            community.openClubPost(clubId, channelId, postId)
                        },
                        // 活动动作不随登录态给 null：活动列表是公开的（未登录只看不报名）。
                        activityActions = clubActivityActions,
                        onOpenActivity = { activeActivity = it },
                    )

            }
        }
    }
    destinations.forEach { destination ->
        key(destination) {
            OverlayLayerHost(
                onClose = { closeLayer {
                    destinations.remove(destination)
                    if (profileDetail && destinations.isEmpty()) onClose()
                } },
                modifier = Modifier.blurScrimUnderlay(detailUnderlay::progress)
                    .hideCoveredCommunityLayer(destination != destinations.lastOrNull() || showingOtherLayer),
            ) { requestClose ->
                CommunityPage(destination, viewModel, state.session, feedRevision, actions, requestClose,
                    visible = visible && destination == destinations.lastOrNull() && !showingOtherLayer && !showingComposer)
            }
        }
    }
    if (showClubLayer) {
        OverlayLayerHost(onClose = { closeLayer { showClubLayer = false } }) { requestClose ->
            LaboratoryCommunityScreen(
                state, viewModel, requestClose, onOpenMaterial, visible = visible, clubsOnly = true,
                initialClubId = openedClubId, communityClub = legacy == false,
                onCommunityNavigate = { destination ->
                    closeLayer { showClubLayer = false }
                    navigate(destination)
                },
            )
        }
    }
    LaunchedEffect(showMyPosts, staffState.staffRevision) { if (showMyPosts) community.loadMyPosts() }
    if (showMyPosts) {
        OverlayLayerHost(onClose = { closeLayer(onClose) }) { requestClose ->
            MyPostsScreen(
                posts = communityState.myPosts,
                loading = communityState.myPostsLoading,
                // 传「我的内容」自己的失败文案，不是共用的 error（见 AppUiState.myPostsError）
                error = communityState.myPostsError,
                onBack = requestClose,
                onRefresh = { community.loadMyPosts() },
                onAppeal = { id, reason, done -> community.appealPost(id, reason, done) },
                onDelete = { id -> community.deletePost(id) { if (it) localFeedRevision++ } },
            )
        }
    }

    LaunchedEffect(showFavorites, staffState.staffRevision) { if (showFavorites) community.refreshFavorites() }
    if (showFavorites) {
        OverlayLayerHost(onClose = { closeLayer(onClose) },
            modifier = Modifier.blurScrimUnderlay(detailUnderlay::progress)
                .hideCoveredCommunityLayer(detailPostId != null)) { requestClose ->
            FavoritesScreen(
                posts = communityState.favorites,
                loading = communityState.favoritesLoading,
                error = communityState.favoritesError,
                onBack = requestClose,
                onRefresh = { community.refreshFavorites() },
                onOpen = { postId ->
                    val post = communityState.favorites.first { it.id == postId }
                    detailPostId = postId
                    if (post.clubId != null && (post.visibility == "MEMBERS" || post.visibility == "COHORT")) {
                        community.openClubPost(post.clubId, post.channelId, postId)
                    } else community.openPost(postId)
                },
            )
        }
    }

    val target = composeTarget
    if (target != null && sessionId != null) {
        CommunityPublishMenu(composeOrigin, drafts.size) { action ->
            composeTarget = null
            composeOrigin = null
            when (action) {
                PublishMenuAction.Dynamic -> editingDraft = newCommunityDraft(target, CommunityPostKind.Dynamic)
                PublishMenuAction.Article -> editingDraft = newCommunityDraft(target, CommunityPostKind.Article)
                PublishMenuAction.Book -> booksAccess?.open?.invoke(BooksEntry(action = BooksAction.Publish))
                PublishMenuAction.Drafts -> showDraftList = true
                null -> Unit
            }
        }
    }
    if (sessionId != null && draftStore != null) {
        val editor = editingDraft
        if (editor != null) key(editor.id) {
            CommunityComposer(
                viewModel, sessionId, editor, legacy == true,
                onDismiss = { closeLayer { editingDraft = null } },
                onSaveDraft = { draft -> updateDrafts { draftStore.save(draft) } },
                onPublished = {
                    if (drafts.any { it.id == editor.id }) updateDrafts { draftStore.delete(editor.id) }
                    localFeedRevision++
                    showDraftList = false
                },
            )
        } else if (showDraftList) {
            CommunityDraftList(drafts, onEdit = { editingDraft = it },
                onDelete = { id -> updateDrafts { draftStore.delete(id) } },
                onClose = { closeLayer { showDraftList = false } })
        }
    }
    val active = communityState.activePost?.takeIf { it.id == detailPostId }
    val boardId = active?.boardId
    val boardName = if (modernCommunity && boardId != null) key(boardId) {
        rememberCommunityResource("无法加载圈子名称") { viewModel.apiOrNull().communityBoard(boardId) }.value?.name
    } else null
    LaunchedEffect(active?.id, active?._count?.favorites, communityState.postLiked, communityState.postLikeCount) {
        if (active != null) {
            interactions.likes[active.id] = PostLikeState(communityState.postLiked, communityState.postLikeCount)
            active._count?.favorites?.let { interactions.favorites[active.id] = it }
        }
    }
    if (detailPostId != null) CompositionLocalProvider(LocalScrimUnderlay provides detailUnderlay) {
    PostDetailScreen(
        emojiGateway = viewModel.communityEmoji,
        state = communityState,
        session = state.session,
        onMore = community::moreComments,
        onOrder = community::changeCommentOrder,
        onCommentAction = community::commentAction,
        onBack = {
            closeLayer {
                if (hideOnClose) {
                    detailPostId?.let { interactions.hidden[it] = Unit }
                    hideOnClose = false
                }
                community.closePost()
                detailPostId = null
                if (followChanged) {
                    followingRevision++
                    followChanged = false
                }
                val destination = pendingDestination
                if (destination != null) {
                    pendingBoardOrigin?.let(LaunchOrigin::arm)
                    if (onCommunityNavigate != null) onCommunityNavigate(destination) else navigate(destination)
                } else if (profileDetail && destinations.isEmpty()) onClose()
                pendingDestination = null
                pendingBoardOrigin = null
            }
        },
        onRefresh = { detailPostId?.let(community::refreshComments) },
        onReport = {
            if (sessionId == null) viewModel.openLogin()
            else active?.let { post ->
                val ref = communityState.activePostClubRef
                reportTarget = PostDto(post.id, post.category, post.title, post.body, post.status, post.author,
                    clubId = ref?.clubId, channelId = ref?.channelId, visibility = "MEMBERS".takeIf { ref != null })
            }
        },
        onReply = { body, parentId, done ->
            val id = detailPostId
            if (id != null) community.createComment(id, body, parentId, done) else done("帖子已关闭，请重新打开后再回复")
        },
        onStaffOperation = sessionId?.let { owner ->
            { operation, reason, days -> staff.applyStaffOperation(owner, operation, reason, days) }
        },
        onEditPost = community::editPost,
        onDeletePost = { done -> detailPostId?.let { removePost(it, done) } ?: done(false) },
        onEditComment = community::editComment,
        onOpenPack = { pack -> openedPack = pack },
        onToggleLike = community::togglePostLike,
        onToggleFavorite = community::togglePostFavorite,
        community = modernCommunity,
        boardName = boardName,
        onOpenBoard = {
            pendingBoardOrigin = LaunchOrigin.takeContainer()
            pendingDestination = CommunityDestination.Board(it)
        },
        onOpenTopic = { pendingDestination = CommunityDestination.Topic(it) },
        onRead = if ((modernCommunity || profileDetail) && sessionId != null) community::reportCommunityRead else null,
        readingVisible = visible && reportTarget == null && openedPack == null,
        shareCount = active?.let { interactions.shares[it.id] ?: it.shares },
        onShareOpened = { active?.let { interactions.recordShare(it.id, it.shares != null) } },
        onNotInterested = if (profileContent == null && !clubsOnly && modernCommunity) ({ hideOnClose = true }) else null,
        authorAction = { authorId ->
            if (sessionId == null) {
                TextButton(onClick = viewModel::openLogin) { Text("关注") }
            } else key(authorId, sessionId) {
                CommunityFollowButton(
                    load = { viewModel.communityAuthorized(sessionId) { profileFollowState(it, authorId) } },
                    setFollowing = { following ->
                        viewModel.communityAuthorized(sessionId) {
                            if (following) followProfile(it, authorId) else unfollowProfile(it, authorId)
                        }
                    },
                    onChanged = { followChanged = true },
                    compact = true,
                )
            }
        },
    )
    }

    openedPack?.let { pack ->
        PostPackInstallScreen(pack = pack,
            owner = state.session?.userId ?: state.session?.username ?: SessionStore.LOCAL_OWNER,
            api = viewModel.apiOrNull(), onOpenMaterial = onOpenMaterial,
            onClose = { closeLayer { openedPack = null } })
    }
    if (showClubCreate) ClubCreateScreen(
        name = clubDraftName,
        category = clubDraftCategory,
        description = clubDraftDescription,
        onNameChange = { clubDraftName = it },
        onCategoryChange = { clubDraftCategory = it },
        onDescriptionChange = { clubDraftDescription = it },
        // 关层走 closeLayer（带 1.2s 护栏）；草稿留在 App 级状态里，回来还在。
        onClose = { closeLayer { showClubCreate = false } },
        onCreate = { request, done ->
            clubs.createClub(request) { ok, message ->
                done(ok, message)
                if (ok) {
                    // 成功才清稿（页面收到 ok 后自己播退出动画 → onClose → 这里已清）。
                    clubDraftName = ""; clubDraftCategory = ""; clubDraftDescription = ""
                    localFeedRevision++
                }
            }
        },
    )
    reportTarget?.let { post ->
        if (modernCommunity) CommunityReportDialog(post, onDismiss = { closeLayer { reportTarget = null } },
            appGlass = modernMainFeed && detailPostId == null && destinations.isEmpty()) { category, details, done ->
            val clubId = post.clubId?.takeIf { post.visibility == "MEMBERS" || post.visibility == "COHORT" }
            community.reportPost(post.id, category.label, details, category.name, clubId) { error ->
                done(error)
            }
        }
        else ReportDialog(post, onDismiss = { reportTarget = null }, onSubmit = { reason, details ->
            if (sessionId == null) viewModel.openLogin() else community.reportPost(post.id, reason, details)
            reportTarget = null
        })
    }

    activeActivity?.let { activity ->
        OverlayLayerHost(onClose = { closeLayer { activeActivity = null } }) { requestClose ->
            ClubActivityScreen(
                activity = activity,
                membership = clubState.clubMembership().of(activity.clubId),
                signedIn = state.session != null,
                actions = clubActivityActions,
                onBack = requestClose,
                onOpenPost = { postId ->
                    // 关掉活动层再开帖子层（一层一层来，不叠着开）：
                    // 报名的当前态在活动页里，回到活动页时靠 `rsvps/mine` 重新取，不会丢。
                    closeLayer {
                        activeActivity = null
                        detailPostId = postId
                        community.openPost(postId)
                    }
                },
            )
        }
    }
}
