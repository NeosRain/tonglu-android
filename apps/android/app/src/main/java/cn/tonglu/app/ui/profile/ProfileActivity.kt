package cn.tonglu.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.ClubPostRef
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.PersonalPostDto
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.community.CommunityStatus
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal enum class ProfileActivityTab(val label: String, val empty: String) {
    History("浏览历史", "暂无浏览记录"),
    Posts("我的帖子", "还没有发布帖子"),
    Favorites("收藏", "还没有收藏帖子"),
    Likes("点赞", "还没有点过赞"),
}

internal data class ProfilePostTarget(val id: String, val club: ClubPostRef?)

internal data class ProfileActivityPost(
    val id: String, val title: String?, val body: String, val author: String?, val time: String?,
    val target: ProfilePostTarget?, val status: String? = null,
)

internal class ProfileActivityState {
    var posts by mutableStateOf(emptyList<ProfileActivityPost>())
    var cursor by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    var loadError by mutableStateOf<String?>(null)
    var request by mutableIntStateOf(0)
    var loadedRevision: Int? = null
}

private fun postTarget(id: String, visibility: String?, clubId: String?, channelId: String?): ProfilePostTarget? =
    if (visibility == "MEMBERS" || visibility == "COHORT") {
        clubId?.let { ProfilePostTarget(id, ClubPostRef(it, channelId)) }
    } else ProfilePostTarget(id, null)

private fun PersonalPostDto.toActivityPost(time: String?) = ProfileActivityPost(
    id, title, body, author.displayName, time, postTarget(id, visibility, clubId, channelId),
)

@Composable
internal fun rememberProfileActivity(
    viewModel: AppViewModel, session: LocalSession, active: Boolean, tab: ProfileActivityTab, revision: Int,
): ProfileActivityState {
    val list = remember(session.sessionId, tab, active) { ProfileActivityState() }
    LaunchedEffect(list, active, revision, list.request) {
        if (!active) return@LaunchedEffect
        list.loading = true
        list.loadError = null
        val refresh = list.loadedRevision != revision
        val result = communityResult {
            viewModel.communityAuthorized(session.sessionId) { bearer ->
                when (tab) {
                    ProfileActivityTab.History -> postHistory(bearer, list.cursor.takeUnless { refresh }).let { page ->
                        page.items.map { it.toActivityPost(it.viewedAt) } to page.nextCursor
                    }
                    ProfileActivityTab.Posts -> myPosts(bearer).map { post ->
                        val status = when {
                            post.deletedAt != null -> "已下线"
                            post.moderationState == "QUARANTINED" -> "审核中"
                            post.moderationState == "REJECTED" -> "未通过"
                            post.moderationState == "APPEALING" -> "申诉中"
                            post.status == "HIDDEN" -> "已下线"
                            post.status != "PUBLISHED" -> "暂不可查看"
                            else -> null
                        }
                        ProfileActivityPost(post.id, post.title, post.body, session.displayName, post.createdAt,
                            postTarget(post.id, post.visibility, post.clubId, post.channelId).takeIf { status == null }, status)
                    } to null
                    ProfileActivityTab.Favorites -> myFavorites(bearer).map { post ->
                        ProfileActivityPost(post.id, post.title, post.body, post.author?.displayName, post.favoritedAt ?: post.createdAt,
                            postTarget(post.id, post.visibility, post.clubId, post.channelId))
                    } to null
                    ProfileActivityTab.Likes -> myLikedPosts(bearer).map { it.toActivityPost(it.likedAt) } to null
                }
            }
        }
        result.onSuccess { (posts, nextCursor) ->
            list.posts = if (refresh) posts else (list.posts + posts).distinctBy { it.id }
            list.cursor = nextCursor
            list.loadedRevision = revision
        }.onFailure { list.loadError = communityErrorMessage(it, "${tab.label}加载失败") }
        list.loading = false
    }
    return list
}

internal fun LazyListScope.profileActivityItems(
    tab: ProfileActivityTab, list: ProfileActivityState, deleting: Boolean,
    onSelect: (ProfileActivityTab) -> Unit, onOpen: (ProfilePostTarget) -> Unit,
    onRemove: (ProfileActivityPost) -> Unit, onClear: () -> Unit,
) {
    item("profile-activity-tabs") {
        ProfileGroup {
            Row(Modifier.fillMaxWidth().selectableGroup().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                ProfileActivityTab.entries.forEach { option ->
                    val selected = option == tab
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AppColors.ChipIdle else Color.Transparent)
                        .selectable(selected, role = Role.Tab, enabled = !deleting) { onSelect(option) }
                        .padding(horizontal = 2.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(option.label, color = if (selected) AppColors.AccentInk else AppColors.TextSecondary,
                            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    }
                }
            }
            if (tab == ProfileActivityTab.History && list.posts.isNotEmpty()) {
                TextButton(onClick = onClear, enabled = !list.loading && !deleting,
                    modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                    Text("清空", color = if (!list.loading && !deleting) AppColors.Danger else AppColors.TextSecondary)
                }
            }
        }
    }
    items(list.posts, key = { "profile-activity-${tab.name}-${it.id}" }) { post ->
        ProfileGroup {
            val target = post.target
            val remove: (() -> Unit)? = if (tab == ProfileActivityTab.History && !list.loading && !deleting) {
                { onRemove(post) }
            } else null
            val actions = if (target != null) Modifier.combinedClickable(
                enabled = !deleting, onLongClickLabel = "删除这条浏览记录", onLongClick = remove, onClick = { onOpen(target) },
            ) else Modifier
            val metadata = listOfNotNull(post.author, post.time?.let(::formatProfileActivityTime), post.status).joinToString(" · ")
            ProfilePostEntry(post.title?.takeIf { it.isNotBlank() } ?: post.body.lineSequence().firstOrNull { it.isNotBlank() } ?: "帖子",
                post.body.takeIf { !post.title.isNullOrBlank() }, metadata.takeIf { it.isNotBlank() },
                actions.padding(horizontal = 16.dp), titleMaxLines = 2)
        }
    }
    if (list.loading || list.loadError != null || list.cursor != null || list.posts.isEmpty()) {
        item("profile-activity-status") {
            CommunityStatus(busy = list.loading, error = list.loadError, empty = tab.empty.takeIf { list.posts.isEmpty() },
                more = list.cursor != null && !deleting) { list.request++ }
        }
    }
}

@Composable
internal fun ProfileHistoryDeleteDialog(
    target: ProfileActivityPost?, list: ProfileActivityState, viewModel: AppViewModel,
    sessionId: String, onDeleting: (Boolean) -> Unit, onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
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
                busy = true
                onDeleting(true)
                error = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) { bearer ->
                            if (target == null) clearPostHistory(bearer) else removePostHistory(bearer, target.id)
                        }
                    }.onSuccess {
                        list.posts = if (target == null) emptyList() else list.posts.filterNot { it.id == target.id }
                        if (target == null) list.cursor = null
                        list.loadError = null
                        closeWith(onDismiss)
                    }.onFailure { error = communityErrorMessage(it, "${label}失败，请重试") }
                    busy = false
                    onDeleting(false)
                }
            }) { Text(if (busy) "处理中…" else label, color = AppColors.Danger) }
        },
    )
}

private val profileActivityTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())

private fun formatProfileActivityTime(time: String): String = try {
    profileActivityTimeFormat.format(Instant.parse(time))
} catch (_: java.time.format.DateTimeParseException) {
    time
}
