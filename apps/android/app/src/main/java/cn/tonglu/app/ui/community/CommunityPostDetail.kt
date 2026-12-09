package cn.tonglu.app.ui.community

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.CommunityRead
import cn.tonglu.app.data.community.PostReportCategory
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import kotlinx.coroutines.delay
import cn.tonglu.app.ui.OriginAlertDialog

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommunityPostLabels(
    post: PostDetailDto, boardName: String?, onOpenBoard: (String) -> Unit, onOpenTopic: (String) -> Unit,
) {
    val topics = post.topics.orEmpty()
    if (post.boardId == null && topics.isEmpty()) return
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        post.boardId?.let { id ->
            // 圈子和话题用同一种胶囊：圈子多一个图标，话题就是 # 开头。
            val origin = rememberLaunchSource(id, 18.dp, AppColors.ChipIdle)
            CommunityLabelChip(label = boardName ?: "圈子", icon = Icons.Outlined.Groups,
                modifier = Modifier.launchOrigin(origin)) { origin.launch { onOpenBoard(id) } }
        }
        topics.forEach { (topic) ->
            CommunityLabelChip(label = "#" + topic.name) { onOpenTopic(topic.id) }
        }
    }
}

/** 详情正文下方的圈子 / 话题胶囊；颜色全部走语义色，跟随三套配色。 */
@Composable
private fun CommunityLabelChip(
    label: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(50))
            .background(AppColors.ChipIdle)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(15.dp), tint = AppColors.TextSecondary)
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 12.sp, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun TrackCommunityRead(
    postId: String, sessionId: String, visible: Boolean, onRead: (String, String, CommunityRead, Int) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val read = remember(postId, sessionId) { CommunityRead() }
    var previousMillis by remember(read) { mutableLongStateOf(0L) }
    var reported by remember(read) { mutableIntStateOf(0) }
    val report by rememberUpdatedState(onRead)
    LaunchedEffect(postId, sessionId, visible, lifecycle) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val started = SystemClock.elapsedRealtime()
            report(sessionId, postId, read, 0)
            fun reportElapsed(duration: Long) {
                val total = ((previousMillis + duration) / 1000).coerceAtMost(1800).toInt()
                if (total > reported) {
                    report(sessionId, postId, read, total - reported)
                    reported = total
                }
            }
            try {
                while (reported < 1800) {
                    delay(30_000)
                    reportElapsed(SystemClock.elapsedRealtime() - started)
                }
            } finally {
                val duration = SystemClock.elapsedRealtime() - started
                reportElapsed(duration)
                previousMillis += duration
            }
        }
    }
}

@Composable
internal fun CommunityReportDialog(
    post: PostDto, onDismiss: () -> Unit,
    appGlass: Boolean = false,
    onSubmit: (PostReportCategory, String?, (String?) -> Unit) -> Unit,
) = CommunityReportDialog(post.id, "举报内容", post.title ?: post.body, onDismiss, appGlass, onSubmit)

@Composable
internal fun CommunityReportDialog(
    targetId: String, title: String, subject: String, onDismiss: () -> Unit,
    appGlass: Boolean = false,
    onSubmit: (PostReportCategory, String?, (String?) -> Unit) -> Unit,
) {
    var category by remember(targetId) { mutableStateOf<PostReportCategory?>(null) }
    var details by remember(targetId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    OriginAlertDialog(
        onDismissRequest = { onDismiss() }, dismissEnabled = !busy,
        containerColor = AppColors.SurfaceOpaque,
        appGlass = appGlass,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(subject, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = AppColors.TextSecondary, fontSize = 14.sp)
                PostReportCategory.entries.forEach { option ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = category == option, enabled = !busy, onClick = { category = option })
                        Text(option.label, color = AppColors.TextPrimary)
                    }
                }
                CommunityField(details, { details = it }, "补充说明（可选）", 1000, !busy, lines = 2, appGlass = appGlass)
                error?.let { Text(it, color = AppColors.Danger) }
            }
        },
        confirmButton = {
            val selected = category
            TextButton(enabled = !busy && selected != null, onClick = {
                if (selected != null) {
                    busy = true
                    error = null
                    onSubmit(selected, details.trim().ifBlank { null }) {
                        error = it
                        busy = false
                        if (it == null) closeWith(onDismiss)
                    }
                }
            }) { Text(if (busy) "提交中…" else "提交") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = this::dismiss) { Text("取消") } },
    )
}
