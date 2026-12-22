package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.PageGutter
import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.ClubPostRef
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.PersonalPostDto
import cn.tonglu.app.data.avatarAddress
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.community.CommunityStatus
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.launchClickable
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.relativeIsoTime
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.glass.DarkTopBarBackground
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.topBarScrollPx
import cn.tonglu.app.ui.glass.topEdgeFade
import coil3.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

internal enum class ProfileActivityKind(val label: String, val empty: String) {
    History("浏览历史", "还没有浏览记录"),
    Likes("点赞", "还没有点过赞"),
}

internal data class ProfilePostTarget(val id: String, val club: ClubPostRef?)

internal data class ProfileActivityPost(
    val id: String, val title: String?, val body: String, val author: String,
    val avatarUrl: String?, val time: String?, val target: ProfilePostTarget?,
)

internal class ProfileActivityState {
    var posts by mutableStateOf(emptyList<ProfileActivityPost>())
    var cursor by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var loadError by mutableStateOf<String?>(null)
    var deleting by mutableStateOf(false)
    var request by mutableIntStateOf(0)
    var handledRequest = 0
    var loadedRevision by mutableStateOf<Int?>(null)
}

private fun PersonalPostDto.toActivityPost(time: String?): ProfileActivityPost {
    val target = if (visibility == "MEMBERS" || visibility == "COHORT") {
        clubId?.let { ProfilePostTarget(id, ClubPostRef(it, channelId)) }
    } else ProfilePostTarget(id, null)
    return ProfileActivityPost(id, title, body, author.displayName, author.avatarUrl, time, target)
}

@Composable
internal fun rememberProfileActivity(
    viewModel: AppViewModel, session: LocalSession, active: Boolean, kind: ProfileActivityKind, revision: Int,
): ProfileActivityState = rememberProfileActivity(session.sessionId, active, kind, revision) { cursor ->
    viewModel.communityAuthorized(session.sessionId) { bearer ->
        when (kind) {
            ProfileActivityKind.History -> postHistory(bearer, cursor).let { page ->
                page.items.map { it.toActivityPost(it.viewedAt) } to page.nextCursor
            }
            ProfileActivityKind.Likes -> myLikedPosts(bearer).map { it.toActivityPost(it.likedAt) } to null
        }
    }
}

@Composable
internal fun rememberProfileActivity(
    sessionId: String, active: Boolean, kind: ProfileActivityKind, revision: Int,
    loadPage: suspend (String?) -> Pair<List<ProfileActivityPost>, String?>,
): ProfileActivityState {
    val list = remember(sessionId, kind) { ProfileActivityState() }
    LaunchedEffect(list, active, revision, list.request, list.deleting) {
        if (!active) {
            // 保留旧列表，回来时即使版本没变也从第一页刷新。
            list.loadedRevision = null
            return@LaunchedEffect
        }
        if (list.deleting) return@LaunchedEffect
        val refresh = list.loadedRevision != revision
        val request = list.request
        if (!refresh && list.handledRequest == request) return@LaunchedEffect
        list.loading = true
        list.loadError = null
        val result = try {
            communityResult { loadPage(list.cursor.takeUnless { refresh }) }
        } finally {
            list.loading = false
        }
        result.onSuccess { (posts, nextCursor) ->
            list.posts = if (refresh) posts else (list.posts + posts).distinctBy { it.id }
            list.cursor = nextCursor
            list.loadedRevision = revision
        }.onFailure { list.loadError = communityErrorMessage(it, "${kind.label}加载失败") }
        list.handledRequest = request
    }
    return list
}

@Composable
internal fun ProfileHistoryCard(
    list: ProfileActivityState, onOpenHistory: () -> Unit, onOpenPost: (ProfilePostTarget) -> Unit,
) {
    ProfileGroup(glass = true) {
        ProfileHistoryLink(ProfileActivityKind.History.label, onOpenHistory)
        profileHistoryPreview(list.posts).forEach { post ->
            key(post.id) { ProfileActivityRow(post, onOpenPost) }
        }
        if (list.posts.isEmpty()) {
            if (list.loading || list.loadError != null) {
                CommunityStatus(busy = list.loading, error = list.loadError) { list.request++ }
            } else if (list.loadedRevision != null) {
                Text(ProfileActivityKind.History.empty, color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
internal fun ProfileHistoryLink(label: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().launchClickable(label, 16.dp, onClick = onOpen)
        .heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = AppColors.TextSecondary)
    }
}

@Composable
internal fun ProfileActivityPage(
    kind: ProfileActivityKind, list: ProfileActivityState, viewModel: AppViewModel, sessionId: String,
    onOpenPost: (ProfilePostTarget) -> Unit, onClose: () -> Unit,
) {
    val history = kind == ProfileActivityKind.History
    var deleteOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<ProfileActivityPost?>(null) }
    val canDelete = !list.loading && !list.deleting
    Surface(Modifier.fillMaxSize(), color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
        ProfileListPage(kind.label, onClose, actions = {
            if (history && (list.posts.isNotEmpty() || list.cursor != null)) {
                TextButton(onClick = { deleteTarget = null; deleteOpen = true }, enabled = canDelete) {
                    Text("清空", color = if (canDelete) AppColors.Danger else AppColors.TextSecondary)
                }
            }
        }, itemSpacing = 6.dp) {
            items(list.posts, key = { it.id }) { post ->
                ProfileGroup {
                    val remove: (() -> Unit)? = if (history && canDelete) {
                        { deleteTarget = post; deleteOpen = true }
                    } else null
                    ProfileActivityRow(post, onOpenPost, remove)
                }
            }
            val empty = list.posts.isEmpty() && list.loadedRevision != null
            if (list.loading || list.loadError != null || list.cursor != null || empty) {
                item("profile-activity-status") {
                    CommunityStatus(busy = list.loading, error = list.loadError,
                        empty = kind.empty.takeIf { empty }, more = list.cursor != null) {
                        if (!list.deleting) list.request++
                    }
                }
            }
        }
    }

    if (deleteOpen) {
        ProfileHistoryDeleteDialog(deleteTarget, list, viewModel, sessionId,
            onDismiss = { OverlayDismissGuard.arm(); deleteOpen = false; deleteTarget = null })
    }
}

@Composable
internal fun ProfileListPage(
    title: String, onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    itemSpacing: Dp = 16.dp, content: LazyListScope.() -> Unit,
) {
    val safeTop = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    val listState = rememberLazyListState()
    val dark = GlassTokens.DarkGlass
    val backdrop = if (dark && LocalGlassNavigationEnabled.current) rememberLayerBackdrop() else null
    var headerHeight by remember { mutableIntStateOf(0) }
    val fadeTop = with(LocalDensity.current) { headerHeight.toDp() }
    Box(Modifier.fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxSize().then(if (backdrop == null) Modifier
            else Modifier.topEdgeFade(fadeTop).layerBackdrop(backdrop).background(AppColors.CanvasOpaque)),
            contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(start = PageGutter, end = PageGutter, bottom = 24.dp,
                    top = safeTop.asPaddingValues().calculateTopPadding() + 64.dp),
                verticalArrangement = Arrangement.spacedBy(itemSpacing), content = content)
        }
        Box(Modifier.fillMaxWidth()) {
            if (dark) {
                DarkTopBarBackground(backdrop, { listState.topBarScrollPx() }, Modifier.matchParentSize())
            } else {
                Spacer(Modifier.matchParentSize().background(AppColors.CanvasOpaque))
            }
            GlassTopBar(Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxWidth()
                .onSizeChanged { headerHeight = it.height }.windowInsetsPadding(safeTop)
                .padding(horizontal = 8.dp)) {
                BackButton(onClick = onClose, contentDescription = "返回我的")
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                actions()
            }
        }
    }
}

@Composable
private fun ProfileActivityRow(
    post: ProfileActivityPost, onOpenPost: (ProfilePostTarget) -> Unit, onRemove: (() -> Unit)? = null,
) {
    val target = post.target
    val origin = rememberLaunchSource(post.id, 16.dp, AppColors.SurfaceOpaque)
    val actions = if (target != null || onRemove != null) Modifier.launchOrigin(origin).combinedClickable(
        onClick = { if (target != null) origin.launch { onOpenPost(target) } },
        onLongClick = onRemove, onLongClickLabel = "删除这条浏览记录",
    ) else Modifier
    val thumbnail = remember(post.body, post.avatarUrl, post.author) {
        profileHistoryThumbnail(post.body, avatarAddress(post.avatarUrl), post.author)
    }
    val summary = remember(post.body) { profileHistorySummary(post.body) }
    val time = remember(post.time) { relativeIsoTime(post.time, compactDate = true) }
    ProfileHistoryRowContent(actions, profileHistoryTitle(post.title, post.author), time,
        thumbnail.initial, thumbnail.url, summary)
}

@Composable
internal fun ProfileHistoryRowContent(
    actions: Modifier, title: String, time: String, icon: String, imageUrl: String? = null, summary: String = "",
) {
    Row(Modifier.fillMaxWidth().then(actions).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.Accent.copy(alpha = .12f)),
            contentAlignment = Alignment.Center) {
            Text(icon, color = AppColors.AccentInk, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            imageUrl?.let {
                AsyncImage(it, contentDescription = null, modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = AppColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (time.isNotEmpty()) {
                    Text(time, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
                        maxLines = 1)
                }
            }
            if (summary.isNotEmpty()) {
                Text(summary, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
private fun ProfileHistoryDeleteDialog(
    target: ProfileActivityPost?, list: ProfileActivityState, viewModel: AppViewModel,
    sessionId: String, onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val busy = list.deleting
    var error by remember { mutableStateOf<String?>(null) }
    val title = if (target == null) "清空浏览历史" else "删除这条浏览记录"
    val label = if (target == null) "清空" else "删除"
    OriginAlertDialog(
        onDismissRequest = onDismiss, dismissEnabled = !busy, containerColor = AppColors.SurfaceOpaque,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (target == null) "将清空此账号下的所有帖子浏览记录。" else "将此帖子从浏览历史移除。")
                error?.let { Text(it, color = AppColors.Danger) }
            }
        },
        dismissButton = { TextButton(onClick = ::dismiss, enabled = !busy && !isClosing) { Text("取消") } },
        confirmButton = {
            TextButton(enabled = !busy && !isClosing, onClick = {
                list.deleting = true
                error = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) { bearer ->
                            if (target == null) clearPostHistory(bearer) else removePostHistory(bearer, target.id)
                        }
                    }.onSuccess {
                        list.posts = if (target == null) emptyList() else list.posts.filterNot { it.id == target.id }
                        if (target == null) list.cursor = null
                        else if (list.cursor != null && list.posts.size < PROFILE_HISTORY_PREVIEW_LIMIT) list.request++
                        list.loadError = null
                        closeWith(onDismiss)
                    }.onFailure { error = communityErrorMessage(it, "${label}失败，请重试") }
                    list.deleting = false
                }
            }) { Text(if (busy) "处理中…" else label, color = AppColors.Danger) }
        },
    )
}
