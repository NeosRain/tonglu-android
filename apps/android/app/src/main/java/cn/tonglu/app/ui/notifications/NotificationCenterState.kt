package cn.tonglu.app.ui.notifications

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.community.CommunityNotificationDto
import cn.tonglu.app.data.community.NotificationUnreadDto
import cn.tonglu.app.data.community.ReadNotificationsRequest
import cn.tonglu.app.data.community.communityResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal enum class NotificationGroup(val value: String, val label: Int, val empty: Int) {
    Reply("reply", R.string.community_notifications_reply, R.string.community_notifications_empty_reply),
    Like("like", R.string.community_notifications_like, R.string.community_notifications_empty_like),
    Mention("mention", R.string.community_notifications_mention, R.string.community_notifications_empty_mention),
    Follow("follow", R.string.community_notifications_follow, R.string.community_notifications_empty_follow),
    System("system", R.string.community_notifications_system, R.string.community_notifications_empty_system);

    fun count(counts: NotificationUnreadDto) = when (this) {
        Reply -> counts.reply
        Like -> counts.like
        Mention -> counts.mention
        Follow -> counts.follow
        System -> counts.system
    }
}

internal sealed interface NotificationDestination {
    data class Post(val id: String, val clubId: String?, val channelId: String?) : NotificationDestination
    data class Profile(val id: String) : NotificationDestination
}

internal fun CommunityNotificationDto.destination(): NotificationDestination? = when {
    contentDeleted -> null
    post != null -> NotificationDestination.Post(post.id, post.clubId, post.channelId)
    type == "FOLLOW" && actor != null -> NotificationDestination.Profile(actor.id)
    else -> null
}

internal fun unreadBadge(count: Int): String? = when {
    count <= 0 -> null
    count > 99 -> "99+"
    else -> count.toString()
}

internal class NotificationGroupVisit(private val markRead: suspend (NotificationGroup) -> Unit) {
    private var group: NotificationGroup? = null
    private var marked = false

    suspend fun open(next: NotificationGroup) {
        if (group != next) {
            group = next
            marked = false
        }
        if (marked) return
        markRead(next)
        marked = true
    }
}

internal class NotificationInbox(private val viewModel: AppViewModel, private val sessionId: String) {
    private val writes = Mutex()
    var unread by mutableStateOf(NotificationUnreadDto())
        private set

    suspend fun refresh() {
        writes.withLock {
            communityResult { viewModel.communityAuthorized(sessionId) { communityUnread(it) } }
                .onSuccess { unread = it }
                .onFailure { Log.w("NotificationInbox", "社区消息未读数刷新失败（${it.javaClass.simpleName}）") }
        }
    }

    suspend fun markRead(group: NotificationGroup) {
        writes.withLock {
            unread = viewModel.communityAuthorized(sessionId) { readCommunityNotifications(it, ReadNotificationsRequest(group.value)) }
        }
    }

    suspend fun page(group: NotificationGroup, cursor: String?) =
        viewModel.communityAuthorized(sessionId) { communityNotifications(it, group.value, cursor) }
}

@Composable
internal fun rememberNotificationInbox(viewModel: AppViewModel, sessionId: String?, communityVisible: Boolean): NotificationInbox? {
    val inbox = remember(viewModel, sessionId) { sessionId?.let { NotificationInbox(viewModel, it) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val visible = rememberUpdatedState(communityVisible)
    LaunchedEffect(inbox, lifecycle) {
        if (inbox == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var initial = true
            snapshotFlow { visible.value }.collect { inCommunity ->
                if (initial || inCommunity) inbox.refresh()
                initial = false
            }
        }
    }
    return inbox
}
