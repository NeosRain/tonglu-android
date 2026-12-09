package cn.tonglu.app.ui.profile

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.*
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.*
import cn.tonglu.app.ui.community.CommunityPageHeader
import cn.tonglu.app.ui.community.CommunityReportDialog
import cn.tonglu.app.ui.community.CommunityResource
import cn.tonglu.app.ui.community.CommunityStatus
import cn.tonglu.app.ui.community.rememberCommunityResource
import cn.tonglu.app.ui.glass.DarkTopBarBackground
import cn.tonglu.app.ui.glass.topBarFadeFraction
import cn.tonglu.app.ui.glass.topBarScrollPx
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val LocalOpenPublicProfile = staticCompositionLocalOf<((String) -> Unit)?> { null }
internal val LocalOpenProfileEditor = staticCompositionLocalOf<((String, ((PublicProfileDto) -> Unit)?) -> Unit)?> { null }
internal val LocalOpenProfileSection = staticCompositionLocalOf<((String, ProfileSection) -> Unit)?> { null }
internal val LocalOwnPublicProfile = staticCompositionLocalOf<CommunityResource<PublicProfileDto>?> { null }

@Composable
internal fun Modifier.publicProfileLink(id: String?, corner: androidx.compose.ui.unit.Dp = 0.dp): Modifier {
    val open = LocalOpenPublicProfile.current
    return if (id.isNullOrBlank() || open == null) this
    else launchClickable(id, corner) { open(id) }
}

@Composable
internal fun PublicProfileNavigation(viewModel: AppViewModel, session: LocalSession?, content: @Composable () -> Unit) {
    val sessionId = session?.sessionId
    val navigation = remember(sessionId) { ProfileBackStack() }
    val pages = navigation.destinations
    val ownProfile = remember(sessionId) { session?.let { CommunityResource<PublicProfileDto>() } }
    if (session != null && ownProfile != null && ownProfile.attempt > 0) {
        LaunchedEffect(ownProfile, ownProfile.attempt) {
            val previous = ownProfile.value
            ownProfile.error = null
            val id = session.userId.ifBlank { session.username }
            val result = communityResult { viewModel.readPublicProfile(session.sessionId) { publicProfile(id, it) } }
            if (ownProfile.value === previous) {
                result.onSuccess { ownProfile.value = it }
                    .onFailure { ownProfile.error = communityErrorMessage(it, "资料和计数加载失败") }
            }
        }
    }
    fun updateOwnProfile(updated: PublicProfileDto) {
        if (updated.own && ownProfile != null) {
            ownProfile.value = updated
            ownProfile.error = null
        }
    }
    CompositionLocalProvider(
        LocalOpenPublicProfile provides { id -> navigation.openProfile(id) },
        LocalOpenProfileEditor provides navigation::openEditor,
        LocalOpenProfileSection provides navigation::openProfile,
        LocalOwnPublicProfile provides ownProfile,
    ) {
        Box(Modifier.fillMaxSize()) {
            content()
            pages.forEachIndexed { index, page -> key(index, page, sessionId) {
                val active = index == pages.lastIndex
                val close = {
                    OverlayDismissGuard.arm()
                    navigation.close(page)
                }
                when (page) {
                    is ProfileDestination.Edit -> if (sessionId != null) {
                        EditProfileRoute(page, sessionId, viewModel, active, close) { updated ->
                            page.updateSource?.invoke(updated)
                            updateOwnProfile(updated)
                        }
                    }
                    is ProfileDestination.Public -> OverlayLayerHost(backEnabled = active, onClose = close) { back ->
                        PublicProfileRoute(page, sessionId, viewModel, back, active, ::updateOwnProfile)
                    }
                }
            } }
        }
    }
}

@Composable
private fun EditProfileRoute(
    destination: ProfileDestination.Edit, sessionId: String, viewModel: AppViewModel,
    active: Boolean, onClose: () -> Unit, onProfileChanged: (PublicProfileDto) -> Unit,
) {
    val resource = rememberCommunityResource("资料加载失败") {
        viewModel.readPublicProfile(sessionId) { publicProfile(destination.id, it) }
    }
    var viewingLevel by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val motion = rememberOverlayMotionImpl(
        onClose = onClose, predictive = OverlayMotion.enabledState, selfDrag = false,
        backEnabled = active && !viewingLevel, container = false, takePending = false,
        beforeClose = { !saving },
    )
    Box(Modifier.fillMaxSize().overlayMotion(motion, fade = false).background(AppColors.CanvasOpaque)) {
        val profile = resource.value
        if (profile?.own == true && profile.privacy != null) {
            val cover = rememberProfileCover(profile, sessionId, viewModel)
            EditPublicProfileScreen(profile, cover?.value, cover?.error, sessionId, viewModel,
                back = motion::requestClose, onOpenMyLevel = { viewingLevel = true },
                onSaving = { saving = it }, onProfileChanged = { updated ->
                    resource.value = updated
                    onProfileChanged(updated)
                })
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                CommunityPageHeader("编辑资料", motion::requestClose)
                CommunityStatus(busy = profile == null && resource.error == null,
                    error = resource.error ?: "只能编辑自己的资料".takeIf { profile != null }) {
                    resource.attempt++
                }
            }
        }
    }
    if (viewingLevel) {
        OverlayLayerHost(backEnabled = active, onClose = { OverlayDismissGuard.arm(); viewingLevel = false }) { close ->
            MyLevelScreen(
                load = { viewModel.loadMyLevel() },
                onToggleGrowth = { viewModel.setGrowthOptOut(it) },
                onClose = close,
            )
        }
    }
}

@Composable
private fun rememberProfileCover(profile: PublicProfileDto, sessionId: String?, viewModel: AppViewModel) =
    key(profile.coverUrl) {
        profile.coverUrl?.let { path ->
            rememberCommunityResource("背景图加载失败") {
                val bytes = viewModel.readPublicProfile(sessionId) { profileCover(profile.id, path.substringAfterLast('/'), it) }
                withContext(Dispatchers.IO) {
                    bytes.use { BitmapFactory.decodeStream(it.byteStream())?.asImageBitmap() ?: error("背景图无法读取") }
                }
            }
        }
    }

internal enum class ProfileSection(val path: String, val title: String) {
    Posts("posts", "帖子"), Likes("liked-posts", "获得点赞的帖子"), Following("following", "关注的人"),
    Followers("followers", "粉丝"), Boards("followed-boards", "加入的圈子"),
}

private sealed interface ProfileEntry {
    val id: String
    data class Post(val value: ProfilePostDto) : ProfileEntry { override val id get() = value.id }
    data class Person(val value: ProfilePersonDto) : ProfileEntry { override val id get() = value.id }
    data class Board(val value: ProfileBoardDto) : ProfileEntry { override val id get() = value.id }
}

@Composable
private fun PublicProfileRoute(
    destination: ProfileDestination.Public, sessionId: String?, viewModel: AppViewModel, back: () -> Unit,
    active: Boolean, onProfileChanged: (PublicProfileDto) -> Unit,
) {
    val id = destination.id
    val resource = rememberCommunityResource("主页加载失败") { viewModel.readPublicProfile(sessionId) { publicProfile(id, it) } }
    val profile = resource.value
    val scope = rememberCoroutineScope()
    val openEditor = LocalOpenProfileEditor.current
    var reporting by remember { mutableStateOf(false) }
    var posted by remember { mutableStateOf(false) }
    var following by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var openPost by remember { mutableStateOf<String?>(null) }
    var section by remember { mutableStateOf(destination.section ?: ProfileSection.Posts) }
    var listRevision by remember { mutableIntStateOf(0) }
    fun showSavedProfile(updated: PublicProfileDto) {
        val avatarChanged = resource.value?.avatarUrl != updated.avatarUrl
        resource.value = updated
        onProfileChanged(updated)
        if (avatarChanged) scope.launch {
            communityResult {
                viewModel.readPublicProfile(sessionId) { publicProfile(updated.id, it) }
            }.onSuccess { refreshed ->
                val shown = resource.value
                if (shown != null && shown.avatarUrl == refreshed.avatarUrl) {
                    resource.value = shown.copy(avatarColor = refreshed.avatarColor)
                }
            }.onFailure {
                if (resource.value?.avatarUrl == updated.avatarUrl) {
                    resource.error = communityErrorMessage(it, "头像配色加载失败")
                }
            }
        }
    }

    if (profile == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            CommunityPageHeader("个人主页", back)
            CommunityStatus(busy = resource.error == null, error = resource.error) { resource.attempt++ }
        }
        return
    }
    val cover = rememberProfileCover(profile, sessionId, viewModel)
    LaunchedEffect(profile) { onProfileChanged(profile) }
    val followsHidden = (section == ProfileSection.Following || section == ProfileSection.Followers) &&
        profile.privacy?.showFollows == false
    val list = if (followsHidden) null else key(profile.id, section, listRevision) {
        rememberProfileList(profile.id, section, sessionId, viewModel)
    }

    PublicProfilePage(profile, back, cover = cover?.value, startAtSection = destination.section != null, actions = {
        if (profile.own) {
            ProfileAction("编辑资料", enabled = active && openEditor != null) {
                openEditor?.invoke(profile.id, ::showSavedProfile)
            }
        }
        else if (sessionId == null) ProfileAction("登录后关注或举报", onClick = viewModel::openLogin)
        else {
            ProfileAction(if (profile.viewerFollowing == true) "已关注" else "关注", enabled = !following) {
                following = true
                actionError = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) {
                            if (profile.viewerFollowing == true) unfollowProfile(it, profile.id) else followProfile(it, profile.id)
                        }
                    }.onSuccess { result ->
                        val changed = result.following != profile.viewerFollowing
                        resource.value = profile.copy(viewerFollowing = result.following, stats = profile.stats.copy(
                            followers = profile.stats.followers?.let { count ->
                                if (changed) (count + if (result.following) 1 else -1).coerceAtLeast(0) else count
                            },
                        ))
                        if (section == ProfileSection.Followers) listRevision++
                    }.onFailure { actionError = communityErrorMessage(it, "关注操作失败") }
                    following = false
                }
            }
            TextButton(onClick = { reporting = true; posted = false }) { Text("举报", color = AppColors.TextSecondary) }
        }
    }, onPosts = { section = ProfileSection.Posts }, onLikes = { section = ProfileSection.Likes },
        onFollowing = { section = ProfileSection.Following }, onFollowers = { section = ProfileSection.Followers }) {
        item("tabs") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                cover?.error?.let { Text(it, color = AppColors.TextSecondary) }
                resource.error?.let { Text(it, color = AppColors.Danger) }
                actionError?.let { Text(it, color = AppColors.Danger) }
                if (posted) Text("举报已提交", color = AppColors.TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = section == ProfileSection.Posts, onClick = { section = ProfileSection.Posts }, label = { Text("帖子") })
                    if (profile.followedBoardsVisible) FilterChip(selected = section == ProfileSection.Boards,
                        onClick = { section = ProfileSection.Boards }, label = { Text(stringResource(R.string.community_joined_boards_profile)) })
                }
                if (section != ProfileSection.Posts && section != ProfileSection.Boards) {
                    Text(section.title, modifier = Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = AppColors.Divider)
            }
        }
        if (list != null) {
            items(list.rows, key = { "${section.path}:${it.id}" }) { row ->
                ProfileListEntry(row) { openPost = it }
            }
            item("list-status") {
                CommunityStatus(busy = list.busy, error = list.error, more = list.more,
                    empty = "暂无内容".takeIf { list.rows.isEmpty() }) { list.request++ }
            }
        } else {
            item("follows-hidden") {
                Text("你已在编辑资料中隐藏这个列表。", color = AppColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }

    if (reporting && sessionId != null) {
        CommunityReportDialog(profile.id, "举报主页", profile.displayName, onDismiss = { reporting = false }) { category, details, done ->
            scope.launch {
                communityResult {
                    viewModel.communityAuthorized(sessionId) { reportProfile(it, profile.id, CreateReportRequest(category.label, details, category.name)) }
                }.onSuccess { posted = true; done(null) }
                    .onFailure { done(communityErrorMessage(it, "举报提交失败")) }
            }
        }
    }
    openPost?.let { postId ->
        OverlayLayerHost(backEnabled = active, onClose = { OverlayDismissGuard.arm(); openPost = null }) { close ->
            val postResource = rememberCommunityResource("帖子加载失败") { viewModel.apiOrNull().postDetail(postId) }
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                CommunityPageHeader("帖子", close)
                val post = postResource.value
                if (post == null) CommunityStatus(busy = postResource.error == null, error = postResource.error) { postResource.attempt++ }
                else Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                    post.title?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
                    MarkdownBody(post.body, textColor = AppColors.TextPrimary, mutedColor = AppColors.TextSecondary, accentColor = AppColors.Accent)
                }
            }
        }
    }
}

private class ProfileListState {
    var rows by mutableStateOf(emptyList<ProfileEntry>())
    var page by mutableIntStateOf(0)
    var more by mutableStateOf(false)
    var busy by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var request by mutableIntStateOf(0)
}

@Composable
private fun rememberProfileList(id: String, section: ProfileSection, sessionId: String?, viewModel: AppViewModel): ProfileListState {
    val list = remember { ProfileListState() }
    LaunchedEffect(list.request) {
        list.busy = true
        list.error = null
        communityResult {
            viewModel.readPublicProfile(sessionId) { bearer ->
                when (section) {
                    ProfileSection.Posts, ProfileSection.Likes -> profilePosts(id, section.path, list.page, bearer).map { ProfileEntry.Post(it) }
                    ProfileSection.Boards -> profileBoards(id, list.page, bearer).map { ProfileEntry.Board(it) }
                    ProfileSection.Followers, ProfileSection.Following -> profilePeople(id, section.path, list.page, bearer).map { ProfileEntry.Person(it) }
                }
            }
        }.onSuccess { result ->
            list.rows = (list.rows + result.items).distinctBy { it.id }
            list.more = result.hasMore
            list.page++
        }.onFailure { list.error = communityErrorMessage(it, "列表加载失败") }
        list.busy = false
    }
    return list
}

@Composable
private fun ProfileListEntry(row: ProfileEntry, openPost: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        when (row) {
                is ProfileEntry.Person -> {
                    val person = row.value
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        UserAvatar(person.displayName, person.avatarUrl, Modifier.size(42.dp).publicProfileLink(person.id, 21.dp))
                        Column(Modifier.weight(1f).publicProfileLink(person.id)) {
                            Text(person.displayName)
                            Text("@${person.username}", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                is ProfileEntry.Post -> {
                    val post = row.value
                    ProfilePostEntry(post.title, post.body, post.likes?.let { "$it 赞" },
                        Modifier.launchClickable(post.id, 8.dp) { openPost(post.id) })
                }
                is ProfileEntry.Board -> Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(row.value.name, fontWeight = FontWeight.SemiBold)
                    Text(row.value.description, color = AppColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
        }
        HorizontalDivider(color = AppColors.Divider)
    }
}

@Composable
internal fun ProfilePostEntry(title: String?, body: String?, metadata: String?, modifier: Modifier, titleMaxLines: Int = Int.MAX_VALUE) {
    Column(Modifier.fillMaxWidth().then(modifier).padding(vertical = 12.dp)) {
        title?.let { Text(it, fontWeight = FontWeight.SemiBold, maxLines = titleMaxLines, overflow = TextOverflow.Ellipsis) }
        body?.let { Text(it, color = AppColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        metadata?.let { Text(it, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun <T> ProfilePageDto<T>.map(transform: (T) -> ProfileEntry) = ProfilePageDto(items.map(transform), hasMore)

@Composable
internal fun PublicProfilePage(
    profile: PublicProfileDto, back: () -> Unit, cover: ImageBitmap? = null, example: Boolean = false,
    startAtSection: Boolean = false,
    actions: @Composable () -> Unit = {},
    onPosts: (() -> Unit)? = null, onLikes: (() -> Unit)? = null,
    onFollowing: (() -> Unit)? = null, onFollowers: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit = {},
) {
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val statusBars = WindowInsets.statusBars
    val topBarHeight = with(density) { 52.dp.roundToPx() } + statusBars.getTop(density)
    LaunchedEffect(list, startAtSection) {
        if (startAtSection) list.scrollToItem(1, -topBarHeight)
    }
    val fadeDistance = with(density) { 60.dp.toPx() }
    val scope = rememberCoroutineScope()
    val motion = scope.coroutineContext[MotionDurationScale]
    val fraction = { topBarFadeFraction(list.topBarScrollPx(), fadeDistance, motion?.scaleFactor == 0f) }
    val canvas = AppColors.CanvasOpaque
    Box(Modifier.fillMaxSize().background(canvas)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 16.dp)) {
            item("cover") {
                Column {
                    Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    ProfileCover(profile, cover, parallax = {
                        if (motion?.scaleFactor == 0f || list.firstVisibleItemIndex != 0) 0f
                        else (list.firstVisibleItemScrollOffset * .18f).coerceAtMost(fadeDistance)
                    })
                    ProfileIdentity(profile, actions = actions)
                    if (example) Text("示例数据 · 调试预览", color = AppColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    ProfileStatistics(profile.stats, onPosts, onLikes, onFollowing, onFollowers, onSelect = {
                        scope.launch {
                            if (motion?.scaleFactor == 0f) list.scrollToItem(1) else list.animateScrollToItem(1)
                        }
                    })
                }
            }
            content()
        }
        Box(Modifier.fillMaxWidth()) {
            if (AppTheme.darkState) DarkTopBarBackground(null, { list.topBarScrollPx() }, Modifier.matchParentSize())
            else Box(Modifier.matchParentSize().graphicsLayer { alpha = fraction() }
                .background(Brush.verticalGradient(listOf(canvas, canvas.copy(alpha = .94f), canvas.copy(alpha = 0f)))))
            Row(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back, modifier = Modifier.background(canvas.copy(alpha = .94f), CircleShape)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = AppColors.TextPrimary)
                }
                Text(profile.displayName, modifier = Modifier.padding(start = 8.dp).graphicsLayer { alpha = fraction() },
                    color = AppColors.TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun ProfileCover(profile: PublicProfileDto, cover: ImageBitmap?, localCover: Any? = null, parallax: () -> Float = { 0f }) {
    val tint = profile.avatarColor?.let { Color(android.graphics.Color.parseColor(it)) } ?: AppColors.Accent
    val surface = AppColors.SurfaceOpaque
    Box(Modifier.fillMaxWidth().aspectRatio(3f).clipToBounds()
        .background(Brush.linearGradient(listOf(tint.copy(alpha = .34f), surface, AppColors.ChipIdle)))) {
        val imageModifier = Modifier.fillMaxSize().graphicsLayer { translationY = parallax() }
        if (localCover != null) AsyncImage(localCover, null, modifier = imageModifier, contentScale = ContentScale.Crop)
        else if (cover != null) Image(cover, null, modifier = imageModifier, contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun ProfileIdentity(profile: PublicProfileDto, localAvatar: Any? = null, actions: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.height(48.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.requiredSize(76.dp).offset(y = (-12).dp).clip(CircleShape)
                    .background(AppColors.CanvasOpaque).border(1.dp, AppColors.Divider, CircleShape).padding(4.dp)) {
                    if (localAvatar != null) AsyncImage(localAvatar, "头像预览", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    else UserAvatar(profile.displayName, profile.avatarUrl, Modifier.fillMaxSize())
                }
            }
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.End) { actions() }
        }
        Text(profile.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("@${profile.username}", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        profile.bio?.takeIf { it.isNotBlank() }?.let { Text(it, modifier = Modifier.padding(top = 5.dp)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (profile.verifiedStudent) VerifiedStudentBadge()
            if ("developer" in profile.badges.orEmpty()) DeveloperBadge()
            profile.level?.let { ProfileBadge("Lv$it", AppColors.TextSecondary) }
            profile.profileTags.forEach { ProfileBadge(it, AppColors.TextSecondary) }
        }
    }
}

@Composable
internal fun VerifiedStudentBadge() {
    ProfileBadge("在读已核验", noticeForeground(AppColors.Accent))
}

@Composable
internal fun DeveloperBadge() {
    ProfileBadge("开发者", noticeForeground(ProfilePurple))
}

@Composable
internal fun ProfileBadge(label: String, color: Color) {
    Text(label, color = color, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(CircleShape).background(AppColors.ChipIdle).padding(horizontal = 9.dp, vertical = 5.dp))
}

@Composable
internal fun ProfileAction(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) { Text(label) }
}

@Composable
internal fun ProfileStatistics(
    stats: ProfileStatsDto, onPosts: (() -> Unit)? = null, onLikes: (() -> Unit)? = null,
    onFollowing: (() -> Unit)? = null, onFollowers: (() -> Unit)? = null, onSelect: () -> Unit = {},
) {
    fun action(callback: (() -> Unit)?): (() -> Unit)? = callback?.let { { it(); onSelect() } }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        ProfileStat("帖子", stats.posts, action(onPosts))
        stats.likes?.let { ProfileStat("获赞", it, action(onLikes)) }
        stats.following?.let { ProfileStat("关注", it, action(onFollowing)) }
        stats.followers?.let { ProfileStat("粉丝", it, action(onFollowers)) }
    }
}

@Composable
private fun ProfileStat(label: String, count: Int, onClick: (() -> Unit)?) {
    val size = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp)
    Row((if (onClick == null) size else Modifier.clickable(onClick = onClick).then(size)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(count.toString(), fontWeight = FontWeight.SemiBold)
        Text(label, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}
