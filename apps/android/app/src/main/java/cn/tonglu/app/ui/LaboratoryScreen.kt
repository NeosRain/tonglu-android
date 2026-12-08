package cn.tonglu.app.ui

import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import cn.tonglu.app.data.*
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.glass.LocalScrimUnderlay
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.glass.blurScrimUnderlay
import cn.tonglu.app.ui.clubs.*
import cn.tonglu.app.ui.books.BooksAction
import cn.tonglu.app.ui.books.BooksEntry
import cn.tonglu.app.ui.books.LocalBooksAccess
import cn.tonglu.app.ui.community.*
import cn.tonglu.app.ui.square.*

private data class LabFeature(val id: String, val title: String, val description: String,
    val icon: ImageVector, val tint: Color)
private val labFeatures = listOf(
    LabFeature(COMMUNITY_PREF, "社区", "校园讨论、兴趣圈子与社团活动", Icons.Rounded.Forum, Color(0xFF2F9E8F)),
)

internal fun SharedPreferences.communityEnabled(): Boolean = communityEnabled(
    getBoolean(COMMUNITY_PREF, false).takeIf { contains(COMMUNITY_PREF) },
    getBoolean("square", false), getBoolean("clubs", false),
)

internal fun SharedPreferences.migrateCommunityPreference() {
    if (!contains(COMMUNITY_PREF) && (contains("square") || contains("clubs"))) {
        edit().putBoolean(COMMUNITY_PREF, communityEnabled()).apply()
    }
}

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
    Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 20.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = AppColors.TextPrimary)
        }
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
    Surface(onClick = { origin.launch(onClick) }, modifier = Modifier.launchOrigin(origin), shape = RoundedCornerShape(50), color = AppColors.Surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Divider)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = AppColors.TextPrimary, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun LaboratoryScreen(state: AppUiState, viewModel: AppViewModel,
    onClose: () -> Unit, onOpenMaterial: (String) -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("laboratory", 0) }
    val enabled = remember { mutableStateMapOf<String, Boolean>().apply {
        put(COMMUNITY_PREF, preferences.communityEnabled())
    } }
    var module by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = AppColors.TextPrimary) }
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().align(Alignment.CenterHorizontally).padding(horizontal = 4.dp)) {
            Text("实验室", color = AppColors.TextPrimary, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp))
            Text("选择你想尝试的功能。关闭入口会保留已有内容，开关只在本机生效。", color = AppColors.TextSecondary,
                fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
            Text("可选功能", color = AppColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
            Surface(shape = RoundedCornerShape(24.dp), color = AppColors.SurfaceOpaque) {
                Column {
                    labFeatures.forEachIndexed { index, feature ->
                        val on = enabled[feature.id] == true
                        fun toggle(checked: Boolean) {
                            preferences.edit().putBoolean(feature.id, checked).apply()
                            enabled[feature.id] = checked
                        }
                        Row(Modifier.fillMaxWidth().clickable { toggle(!on) }.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            FeatureTile(feature.icon, feature.tint)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text(feature.title, color = AppColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                Text(feature.description, color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                            Switch(checked = on, onCheckedChange = ::toggle, colors = SwitchDefaults.colors(
                                checkedTrackColor = AppColors.Accent, checkedThumbColor = AppColors.OnAccent))
                        }
                        androidx.compose.animation.AnimatedVisibility(on) {
                            Row(Modifier.fillMaxWidth().launchClickable(feature.id) { module = feature.id }
                                .padding(start = 70.dp, end = 16.dp, top = 2.dp, bottom = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("进入${feature.title}", color = AppColors.Accent, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = AppColors.Accent)
                            }
                        }
                        if (index < labFeatures.lastIndex) HorizontalDivider(Modifier.padding(start = 70.dp), color = AppColors.Divider)
                    }
                }
            }
        }
    }
    module?.takeIf { enabled[COMMUNITY_PREF] == true }?.let {
        OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); module = null }) { requestClose ->
            LaboratoryCommunityScreen(state, viewModel, requestClose, onOpenMaterial)
        }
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
    mainHeader: (@Composable () -> Unit)? = null,
    /** App Links / taimilin:// 带进来的帖子 id；打开后回调 [onInitialPostOpened]。 */
    initialPostId: String? = null,
    onInitialPostOpened: () -> Unit = {},
    bottomBarInset: Dp = 0.dp,
    profileContent: ProfileCommunityContent? = null,
    initialPostClubRef: ClubPostRef? = null,
    initialTopicId: String? = null,
) {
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
    val feedRevision = localFeedRevision + state.staffRevision
    var openedClubId by remember { mutableStateOf<String?>(null) }
    var showClubLayer by remember { mutableStateOf(false) }
    var pendingDestination by remember { mutableStateOf<CommunityDestination?>(null) }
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
    val clubWorkspace = rememberClubWorkspaceState()
    val clubActivityActions = remember(viewModel) {
        ClubActivityActions(loadActivities = viewModel::clubActivities,
            loadPostBody = { viewModel.apiOrNull().postDetail(it).body },
            loadMyRsvps = { viewModel.myClubRsvps() },
            rsvp = { id, status -> viewModel.rsvpClubActivity(id, status) })
    }
    LaunchedEffect(clubsOnly, capabilityAttempt, showMyPosts, initialTopicId) {
        if (clubsOnly || showMyPosts || initialTopicId != null) return@LaunchedEffect
        capabilityError = null
        communityResult { viewModel.apiOrNull().supportsCommunity() }
            .onSuccess { legacy = !it }
            .onFailure { capabilityError = communityErrorMessage(it, "社区加载失败") }
    }
    LaunchedEffect(clubsOnly, legacy, sessionId) {
        if (clubsOnly && sessionId != null) {
            viewModel.refreshClubs()
            clubsRequested = true
        }
    }
    LaunchedEffect(legacy, profileContent, state.staffRevision) {
        if (!clubsOnly && legacy == true && profileContent == null) viewModel.refreshPosts()
    }
    var initialClubOpened by remember(initialClubId) { mutableStateOf(false) }
    LaunchedEffect(initialClubId, state.clubs, sessionId) {
        if (!initialClubOpened && sessionId != null && initialClubId != null) {
            state.clubs.firstOrNull { it.id == initialClubId }?.let {
                initialClubOpened = true
                clubWorkspace.open(it.toTarget())
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (detailPostId != null) viewModel.closePost() }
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
            viewModel.openClubPost(clubId, post.channelId, post.id)
        } else viewModel.openPost(post.id)
        detailPostId = post.id
    }
    val actions = CommunityActions(::navigate, ::openPost, {
        if (sessionId == null) viewModel.openLogin() else reportTarget = it
    }, { openedPack = it },
        compose = {
            val origin = LaunchOrigin.takeContainer()
            if (sessionId == null) viewModel.openLogin()
            else {
                composeOrigin = origin
                composeTarget = it
            }
        },
        openClub = { openedClubId = it; showClubLayer = true },
        createClub = { showClubCreate = true },
        refreshFeeds = { localFeedRevision++ },
        interactions = interactions,
    )
    val showFeed = !clubsOnly && profileContent == null && legacy != null
    var bannerRequested by remember { mutableStateOf(false) }
    LaunchedEffect(visible, showFeed) {
        if (visible && showFeed) bannerRequested = true
    }
    val featured = if (bannerRequested && legacy == false) key(state.staffRevision) {
        rememberCommunityResource("精选帖加载失败") {
            communityFeaturedPosts(viewModel.apiOrNull().communityFeed("featured", null, null))
        }
    } else null
    val activities = if (bannerRequested) rememberCommunityResource("近期活动加载失败") {
        CommunityActivityBannerApi.service.upcoming()
    } else null
    val featuredPosts = featured?.value.orEmpty().filterNot { it.id in interactions.hidden }
    val upcomingActivities = activities?.value.orEmpty()
    val banner: (@Composable () -> Unit)? = if (featuredPosts.isEmpty() && upcomingActivities.isEmpty()) null else {
        {
            CommunityBanner(featuredPosts, upcomingActivities,
                visible = visible && !showingOtherLayer && destinations.isEmpty() && !showingComposer && reportTarget == null,
                onPost = actions.openPost, onActivity = { activeActivity = it })
        }
    }
    val bannerStatus: (@Composable () -> Unit)? = if (featured?.error == null && activities?.error == null) null else {
        {
            featured?.error?.let { CommunityStatus(error = it) { featured.attempt++ } }
            activities?.error?.let { CommunityStatus(error = it) { activities.attempt++ } }
        }
    }
    val refreshBanner: () -> Unit = {
        featured?.let { it.attempt++ }
        activities?.let { it.attempt++ }
    }
    // 深链打开帖子：和列表点击走**同一条** openPost + detailPostId 的路，
    // 详情页、返回、举报、点赞收藏都复用现有实现。
    LaunchedEffect(initialPostId, initialPostClubRef) {
        val id = initialPostId ?: return@LaunchedEffect
        if (detailPostId != id) {
            detailPostId = id
            val club = initialPostClubRef
            if (club == null) viewModel.openPost(id) else viewModel.openClubPost(club.clubId, club.channelId, id)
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
            clubWorkspace, state.session != null, viewModel::joinClub,
            membership = state.clubMembership().of(clubWorkspace.target!!.id))
        if (mainSearch == null && !clubsOnly && legacy != true) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = AppColors.TextPrimary)
            }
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
    val overlayHeader = header.takeIf { glassUnderlap && legacy != null }
    val detailUnderlay = remember { ScrimUnderlay() }
    if (profileContent == null) Column(Modifier.fillMaxSize().blurScrimUnderlay(detailUnderlay::progress)
        .hideCoveredCommunityLayer(destinations.isNotEmpty() || showingOtherLayer || showingComposer)
        .background(if (mainSearch != null) AppColors.Canvas else AppColors.CanvasOpaque)
        .padding(top = if (overlayHeader == null) topInset else 0.dp)
        .then(if (mainSearch != null) Modifier.navigationBarsPadding() else Modifier.safeDrawingPadding())) {
        mainHeader?.invoke()
        if (overlayHeader == null) header()
        Box(Modifier.weight(1f)) {
            if (!clubsOnly) when (legacy) {
                true -> {
                    val feed: @Composable (Dp) -> Unit = { headerHeight ->
                        SquareScreen(
                            state, effectiveSearch, onRefresh = viewModel::refreshPosts, onReport = { reportTarget = it },
                            onOpen = ::openPost, onOpenPack = { openedPack = it },
                            onPullRefresh = { category -> viewModel.refreshPosts(category); capabilityAttempt++; refreshBanner() },
                            feedHeaderHeight = headerHeight,
                            banner = banner, bannerStatus = bannerStatus, bottomBarInset = bottomBarInset,
                            fixedTabs = mainHeader != null,
                            onCompose = { actions.compose(CommunityComposeTarget()) },
                        )
                    }
                    if (overlayHeader != null) CommunityFeedLayout(topInset, overlayHeader, feed) else feed(0.dp)
                }
                false -> Column(Modifier.fillMaxSize()) {
                    CommunityHome(viewModel, sessionId, effectiveSearch, feedRevision, actions,
                        banner, bannerStatus, refreshBanner, bottomBarInset,
                        overlayHeader = overlayHeader, topInset = topInset, followingRevision = followingRevision,
                        fixedTabs = mainHeader != null, recordTopicVisits = visible)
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
                val loading = !clubsRequested || state.clubsLoading
                CommunityStatus(
                    busy = loading,
                    error = state.clubsError ?: "未找到该社团".takeUnless { loading },
                    onNext = viewModel::refreshClubs,
                )
            } else {
                    ClubsScreen(
                        state,
                        effectiveSearch,
                        topInset = 0.dp,
                        onJoin = viewModel::joinClub,
                        workspace = clubWorkspace,
                        visible = visible,
                        // 「我的社团关系」快照：由服务端 `clubs/mine` 算好，界面只做展示与优先级判定。
                        membership = state.clubMembership(),
                        onRetry = viewModel::refreshClubs,
                        // 团长管理动作：只有负责人会用到它（ClubsScreen 里按身份决定要不要往下传）。
                        adminActions = ClubAdminActions(
                            loadRequests = viewModel::clubJoinRequests,
                            review = viewModel::reviewClubJoinRequest,
                        ),
                        channelActions = ClubChannelActions(
                            loadChannels = viewModel::clubChannels,
                            loadMessages = { id, before -> viewModel.clubMessages(id, before) },
                            send = { id, text, reply -> viewModel.sendClubMessage(id, text, reply) },
                            delete = viewModel::deleteClubMessage,
                        ),
                        // 社团帖流（C2 壳；C0 契约 §3.2）：与频道动作分开注入 —— 讨论频道
                        // 主版式换帖子流，历史消息保留 IM 入口。打开帖子走社团路由详情层。
                        postsActions = ClubChannelPostsActions(
                            loadPosts = { clubId, channelId, cursor -> viewModel.clubPosts(clubId, channelId, cursor) },
                            createPost = { clubId, channelId, cohortYear, category, body, title ->
                                viewModel.createClubPost(clubId, channelId, cohortYear, category, body, title)
                            },
                        ),
                        onOpenPost = { clubId, channelId, postId ->
                            detailPostId = postId
                            viewModel.openClubPost(clubId, channelId, postId)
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
                CommunityPage(destination, viewModel, sessionId, state.session?.userId, feedRevision, actions, requestClose)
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
    LaunchedEffect(showMyPosts, state.staffRevision) { if (showMyPosts) viewModel.loadMyPosts() }
    if (showMyPosts) {
        OverlayLayerHost(onClose = { closeLayer(onClose) }) { requestClose ->
            MyPostsScreen(
                posts = state.myPosts,
                loading = state.myPostsLoading,
                // 传「我的内容」自己的失败文案，不是共用的 error（见 AppUiState.myPostsError）
                error = state.myPostsError,
                onBack = requestClose,
                onRefresh = { viewModel.loadMyPosts() },
                onAppeal = { id, reason, done -> viewModel.appealPost(id, reason, done) },
            )
        }
    }

    LaunchedEffect(showFavorites, state.staffRevision) { if (showFavorites) viewModel.refreshFavorites() }
    if (showFavorites) {
        OverlayLayerHost(onClose = { closeLayer(onClose) },
            modifier = Modifier.blurScrimUnderlay(detailUnderlay::progress)
                .hideCoveredCommunityLayer(detailPostId != null)) { requestClose ->
            FavoritesScreen(
                posts = state.favorites,
                loading = state.favoritesLoading,
                error = state.favoritesError,
                onBack = requestClose,
                onRefresh = { viewModel.refreshFavorites() },
                onOpen = { postId ->
                    val post = state.favorites.first { it.id == postId }
                    detailPostId = postId
                    if (post.clubId != null && (post.visibility == "MEMBERS" || post.visibility == "COHORT")) {
                        viewModel.openClubPost(post.clubId, post.channelId, postId)
                    } else viewModel.openPost(postId)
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
    val active = state.activePost?.takeIf { it.id == detailPostId }
    val boardId = active?.boardId
    val boardName = if (modernCommunity && boardId != null) key(boardId) {
        rememberCommunityResource("无法加载圈子名称") { viewModel.apiOrNull().communityBoard(boardId) }.value?.name
    } else null
    LaunchedEffect(active?.id, active?._count?.favorites, state.postLiked, state.postLikeCount) {
        if (active != null) {
            interactions.likes[active.id] = PostLikeState(state.postLiked, state.postLikeCount)
            active._count?.favorites?.let { interactions.favorites[active.id] = it }
        }
    }
    if (detailPostId != null) CompositionLocalProvider(LocalScrimUnderlay provides detailUnderlay) {
    PostDetailScreen(
        emojiGateway = viewModel.communityEmoji,
        state = state,
        onMore = viewModel::moreComments,
        onOrder = viewModel::changeCommentOrder,
        onCommentAction = viewModel::commentAction,
        onBack = {
            closeLayer {
                if (hideOnClose) {
                    detailPostId?.let { interactions.hidden[it] = Unit }
                    hideOnClose = false
                }
                viewModel.closePost()
                detailPostId = null
                if (followChanged) {
                    followingRevision++
                    followChanged = false
                }
                val destination = pendingDestination
                if (destination != null) {
                    if (onCommunityNavigate != null) onCommunityNavigate(destination) else navigate(destination)
                } else if (profileDetail && destinations.isEmpty()) onClose()
                pendingDestination = null
            }
        },
        onRefresh = { detailPostId?.let(viewModel::refreshComments) },
        onReport = {
            if (sessionId == null) viewModel.openLogin()
            else active?.let { post ->
                val ref = state.activePostClubRef
                reportTarget = PostDto(post.id, post.category, post.title, post.body, post.status, post.author,
                    clubId = ref?.clubId, channelId = ref?.channelId, visibility = "MEMBERS".takeIf { ref != null })
            }
        },
        onReply = { body, parentId, done ->
            val id = detailPostId
            if (id != null) viewModel.createComment(id, body, parentId, done) else done("帖子已关闭，请重新打开后再回复")
        },
        onStaffOperation = sessionId?.let { owner ->
            { operation, reason, days -> viewModel.applyStaffOperation(owner, operation, reason, days) }
        },
        onEditPost = viewModel::editPost,
        onEditComment = viewModel::editComment,
        onOpenPack = { pack -> openedPack = pack },
        onToggleLike = viewModel::togglePostLike,
        onToggleFavorite = viewModel::togglePostFavorite,
        community = modernCommunity,
        boardName = boardName,
        onOpenBoard = { pendingDestination = CommunityDestination.Board(it) },
        onOpenTopic = { pendingDestination = CommunityDestination.Topic(it) },
        onRead = if ((modernCommunity || profileDetail) && sessionId != null) viewModel::reportCommunityRead else null,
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
            viewModel.createClub(request) { ok, message ->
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
        if (modernCommunity) CommunityReportDialog(post, onDismiss = { closeLayer { reportTarget = null } }) { category, details, done ->
            val clubId = post.clubId?.takeIf { post.visibility == "MEMBERS" || post.visibility == "COHORT" }
            viewModel.reportPost(post.id, category.label, details, category.name, clubId) { error ->
                done(error)
            }
        }
        else ReportDialog(post, onDismiss = { reportTarget = null }, onSubmit = { reason, details ->
            if (sessionId == null) viewModel.openLogin() else viewModel.reportPost(post.id, reason, details)
            reportTarget = null
        })
    }

    activeActivity?.let { activity ->
        OverlayLayerHost(onClose = { closeLayer { activeActivity = null } }) { requestClose ->
            ClubActivityScreen(
                activity = activity,
                membership = state.clubMembership().of(activity.clubId),
                signedIn = state.session != null,
                actions = clubActivityActions,
                onBack = requestClose,
                onOpenPost = { postId ->
                    // 关掉活动层再开帖子层（一层一层来，不叠着开）：
                    // 报名的当前态在活动页里，回到活动页时靠 `rsvps/mine` 重新取，不会丢。
                    closeLayer {
                        activeActivity = null
                        detailPostId = postId
                        viewModel.openPost(postId)
                    }
                },
            )
        }
    }
}
