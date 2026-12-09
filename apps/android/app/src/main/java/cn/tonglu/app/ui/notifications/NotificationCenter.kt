package cn.tonglu.app.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.community.CommunityNotificationDto
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.profile.LocalOpenPublicProfile
import cn.tonglu.app.ui.relativeIsoTime
import cn.tonglu.app.ui.rememberLaunchSource
import coil3.compose.AsyncImage

@Composable
internal fun NotificationBell(
    count: Int,
    enabled: Boolean,
    tint: Color,
    onOpen: () -> Unit,
) {
    val origin = rememberLaunchSource("community-notifications", 24.dp, AppColors.Header)
    val label = if (count > 0) stringResource(R.string.community_notifications_badge, unreadBadge(count).orEmpty())
        else stringResource(R.string.community_notifications_title)
    Box(Modifier.size(48.dp).launchOrigin(origin).semantics { contentDescription = label }) {
        Box(
            Modifier.matchParentSize().clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button) { origin.launch(onOpen) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.NotificationsNone, null, tint = tint, modifier = Modifier.size(24.dp))
        }
        unreadBadge(count)?.let { badge ->
            Badge(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 1.dp),
                containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError,
            ) { Text(badge) }
        }
    }
}

@Composable
internal fun NotificationCenter(
    inbox: NotificationInbox,
    onClose: () -> Unit,
    onOpenPost: (NotificationDestination.Post) -> Unit,
) {
    val openProfile = LocalOpenPublicProfile.current
    val navigate: (NotificationDestination) -> Unit = { destination ->
        when (destination) {
            is NotificationDestination.Post -> onOpenPost(destination)
            is NotificationDestination.Profile -> openProfile?.invoke(destination.id)
        }
    }
    var group by rememberSaveable { mutableStateOf(NotificationGroup.Reply) }
    val visit = remember(inbox) { NotificationGroupVisit(inbox::markRead) }
    OverlayLayerHost(onClose = onClose) { requestClose ->
        Box(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = requestClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.community_notifications_back),
                            tint = AppColors.TextPrimary)
                    }
                    Text(stringResource(R.string.community_notifications_title), color = AppColors.TextPrimary,
                        style = MaterialTheme.typography.titleLarge)
                }
                Row(
                    Modifier.fillMaxWidth().selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    NotificationGroup.entries.forEach { tab ->
                        val selected = tab == group
                        Box(
                            Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                .selectable(selected = selected, role = Role.Tab, onClick = { group = tab })
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(tab.label), color = if (selected) AppColors.AccentInk else AppColors.TextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.labelLarge)
                                if (tab.count(inbox.unread) > 0) {
                                    val unread = stringResource(R.string.community_notifications_unread)
                                    Box(Modifier.size(6.dp).background(AppColors.Danger, CircleShape)
                                        .semantics { contentDescription = unread })
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = AppColors.Divider)
                key(group) { NotificationGroupContent(inbox, group, visit, navigate, openProfile) }
            }
        }
    }
}

@Composable
private fun NotificationGroupContent(
    inbox: NotificationInbox,
    group: NotificationGroup,
    visit: NotificationGroupVisit,
    navigate: (NotificationDestination) -> Unit,
    openProfile: ((String) -> Unit)?,
) {
    var items by remember { mutableStateOf(emptyList<CommunityNotificationDto>()) }
    var next by remember { mutableStateOf<String?>(null) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var markAttempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var markError by remember { mutableStateOf(false) }
    var marked by remember { mutableStateOf(false) }
    val loadFailed = stringResource(R.string.community_notifications_load_failed)

    LaunchedEffect(markAttempt) {
        communityResult { visit.open(group) }
            .onSuccess { markError = false; marked = true }
            .onFailure { markError = true }
    }
    LaunchedEffect(loadAttempt) {
        loading = true
        loadError = null
        communityResult { inbox.page(group, cursor) }
            .onSuccess { page ->
                items = if (cursor == null) page.items else (items + page.items).distinctBy { it.id }
                next = page.nextCursor
            }
            .onFailure { loadError = communityErrorMessage(it, loadFailed) }
        loading = false
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (markError) item {
            NotificationStatus(stringResource(R.string.community_notifications_read_failed)) { markAttempt++ }
        }
        items(items, key = { it.id }) { notification ->
            NotificationRow(notification, marked, navigate, openProfile)
            HorizontalDivider(Modifier.padding(start = 68.dp), color = AppColors.Divider)
        }
        item {
            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = AppColors.Accent, strokeWidth = 2.dp)
                }
                loadError != null -> NotificationStatus(loadError.orEmpty()) { loadAttempt++ }
                items.isEmpty() -> NotificationStatus(stringResource(group.empty))
                next != null -> TextButton(
                    onClick = { cursor = next; loading = true; loadAttempt++ },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.community_notifications_more), color = AppColors.AccentInk) }
                else -> Unit
            }
        }
    }
}

@Composable
private fun NotificationStatus(message: String, retry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = AppColors.TextSecondary)
        if (retry != null) TextButton(onClick = retry) {
            Text(stringResource(R.string.community_notifications_retry), color = AppColors.AccentInk)
        }
    }
}

@Composable
private fun NotificationRow(
    notification: CommunityNotificationDto,
    groupRead: Boolean,
    navigate: (NotificationDestination) -> Unit,
    openProfile: ((String) -> Unit)?,
) {
    val actor = notification.actor
    val destination = notification.destination()
    val profile = actor?.takeIf { destination is NotificationDestination.Post && openProfile != null }
    val disabled = notification.contentDeleted || notification.type != "SYSTEM" && destination == null
    val titleColor = if (disabled) AppColors.TextSecondary else AppColors.TextPrimary
    val summary = when {
        notification.contentDeleted -> stringResource(R.string.community_notifications_deleted)
        disabled -> stringResource(R.string.community_notifications_unavailable)
        else -> notification.commentSummary ?: notification.post?.title
    }
    val title = when (notification.type) {
        "SYSTEM" -> notification.text ?: stringResource(R.string.community_notifications_system)
        else -> if (actor != null) notificationTitle(notification, actor.displayName)
            else stringResource(if (notification.contentDeleted) R.string.community_notifications_deleted else R.string.community_notifications_unavailable)
    }
    val time = remember(notification.createdAt) { relativeIsoTime(notification.createdAt) }
    val rowAction = if (destination != null) Modifier.clickable(role = Role.Button) { navigate(destination) } else Modifier
    Row(
        Modifier.fillMaxWidth().then(rowAction).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (actor != null) {
            val profileAction = if (profile != null) Modifier.clickable(role = Role.Button) { openProfile?.invoke(profile.id) } else Modifier
            Box(Modifier.size(48.dp).clip(CircleShape).then(profileAction), contentAlignment = Alignment.Center) {
                UserAvatar(actor.displayName, actor.avatarUrl, Modifier.size(36.dp))
            }
        } else Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone, null, tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = titleColor,
                fontWeight = if (!groupRead && !notification.read) FontWeight.SemiBold else FontWeight.Normal)
            if (!summary.isNullOrBlank() && summary != title) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(time, style = MaterialTheme.typography.labelSmall, color = AppColors.TextSecondary)
        }
        notification.post?.thumbnailUrl?.let { thumbnail ->
            AsyncImage(thumbnail, null, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun notificationTitle(notification: CommunityNotificationDto, name: String): String {
    val label = when (notification.type) {
        "REPLY" -> R.string.community_notifications_item_reply
        "LIKE" -> if (notification.commentId == null) R.string.community_notifications_item_post_like
            else R.string.community_notifications_item_comment_like
        "FAVORITE" -> R.string.community_notifications_item_favorite
        "MENTION" -> if (notification.commentId == null) R.string.community_notifications_item_post_mention
            else R.string.community_notifications_item_comment_mention
        "FOLLOW" -> R.string.community_notifications_item_follow
        else -> R.string.community_notifications_unavailable
    }
    return stringResource(label, name)
}
