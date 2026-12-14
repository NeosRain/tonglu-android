package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.PageGutter
import cn.tonglu.app.ui.glass.GlassTopBar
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.MarkdownBody
import cn.tonglu.app.ui.community.decodeCommunityPostLayout
import cn.tonglu.app.ui.community.parseCommunityPostMedia
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.square.PostMediaGrid
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.relativeIsoTime
import kotlinx.coroutines.launch
import retrofit2.HttpException
import top.yukonga.miuix.kmp.basic.Card as MiuixCard

private enum class StaffQueueTab(val label: String) {
    Posts("待审帖子"), Comments("待审评论"), Appeals("申诉"), Competitions("竞赛待发布"),
}

private data class StaffQueueEntry(
    val target: StaffTarget,
    val title: String,
    val body: String,
    val author: String?,
    val createdAt: String,
    val details: List<String>,
    val actions: List<StaffAction> = listOf(StaffAction.Approve, StaffAction.Reject),
)

private fun <T> StaffQueueDto<T>.entries(transform: (T) -> StaffQueueEntry) = StaffQueueDto(items.map(transform), total)

private suspend fun AppViewModel.loadStaffQueue(sessionId: String, tab: StaffQueueTab) =
    communityAuthorized(sessionId) { bearer ->
        when (tab) {
            StaffQueueTab.Competitions -> error("竞赛使用独立审核队列")
            StaffQueueTab.Posts -> staffPosts(bearer).entries { post ->
                StaffQueueEntry(
                    StaffTarget(StaffTargetKind.Post, post.id, post.id, post.updatedAt),
                    post.title ?: "帖子", post.body, post.author?.displayName, post.createdAt,
                    buildList {
                        post.riskScore?.let { add("风险分 ${it}") }
                        addAll(post.riskLabels.orEmpty())
                        if (post.reportCount > 0) add("${post.reportCount} 条举报")
                    },
                )
            }
            StaffQueueTab.Comments -> staffComments(bearer).entries { comment ->
                StaffQueueEntry(
                    StaffTarget(StaffTargetKind.Comment, comment.id, comment.postId, comment.updatedAt),
                    comment.post.title ?: "帖子评论", comment.body, comment.author?.displayName, comment.createdAt,
                    comment.reports.map { it.reason },
                )
            }
            StaffQueueTab.Appeals -> staffAppeals(bearer).entries { appeal ->
                StaffQueueEntry(
                    StaffTarget(StaffTargetKind.Appeal, appeal.id, appeal.postId),
                    appeal.post.title ?: "帖子申诉", appeal.post.body, appeal.user?.displayName, appeal.createdAt,
                    listOf("申诉理由：${appeal.reason}"),
                    listOf(StaffAction.AcceptAppeal, StaffAction.RejectAppeal),
                )
            }
        }
    }

@Composable
internal fun StaffReviewScreen(
    viewModel: AppViewModel,
    sessionId: String,
    revision: Int,
    canReviewCompetitions: Boolean,
    onClose: () -> Unit,
) {
    var tab by remember { mutableStateOf<StaffQueueTab?>(StaffQueueTab.Posts) }
    var attempt by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<StaffQueueEntry?>(null) }
    var selectedCampus by remember(sessionId) { mutableStateOf<StaffCampusApplicationDto?>(null) }
    var operation by remember { mutableStateOf<StaffOperation?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var queue by remember(tab) { mutableStateOf<StaffQueueDto<StaffQueueEntry>?>(null) }
    var error by remember(tab) { mutableStateOf<String?>(null) }
    val activeTab = if (tab == StaffQueueTab.Competitions && !canReviewCompetitions) StaffQueueTab.Posts else tab
    LaunchedEffect(sessionId, activeTab, revision, attempt) {
        queue = null
        error = null
        if (activeTab != null && activeTab != StaffQueueTab.Competitions) staffResult { viewModel.loadStaffQueue(sessionId, activeTab) }
            .onSuccess { queue = it }
            .onFailure { error = it.staffMessage() }
    }

    Column(Modifier.fillMaxSize().background(AppColors.Canvas).safeDrawingPadding()) {
        StaffHeader("审核中心", onClose, onRefresh = { attempt++ })
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = PageGutter).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tabs = StaffQueueTab.entries.filter { it != StaffQueueTab.Competitions || canReviewCompetitions }
                .map { it to it.label } + (null to "校园身份")
            tabs.forEach { (option, label) ->
                val active = activeTab == option
                Box(
                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape)
                        .selectable(selected = active, role = Role.Tab) { tab = option; confirmation = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.heightIn(min = 36.dp)
                            .background(if (active) AppColors.Accent else AppColors.ChipIdle, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (active) AppColors.OnAccent else AppColors.TextPrimary,
                            style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
        key(activeTab) {
            if (activeTab == null) {
                StaffCampusQueue(viewModel, sessionId, revision, attempt, confirmation) { selectedCampus = it }
            } else if (activeTab == StaffQueueTab.Competitions) {
                StaffCompetitionQueue(viewModel, sessionId, revision, attempt, Modifier.weight(1f))
            } else LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(PageGutter),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                confirmation?.let { message -> item { Text(message, color = AppColors.TextSecondary) } }
                val page = queue
                val failure = error
                when {
                    failure != null -> item { StaffLoadError(failure) { attempt++ } }
                    page == null -> item { CircularProgressIndicator(color = AppColors.Accent, modifier = Modifier.size(24.dp)) }
                    page.items.isEmpty() -> item { Text("暂无${activeTab.label}", color = AppColors.TextSecondary) }
                    else -> {
                        item {
                            Text(
                                if (page.items.size < page.total) "共 ${page.total} 条，另有 ${page.total - page.items.size} 条未展示"
                                else "共 ${page.total} 条",
                                color = AppColors.TextSecondary,
                            )
                        }
                        items(page.items, key = { it.target.id }) { entry ->
                            MiuixCard(insideMargin = PaddingValues(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.fillMaxWidth().clickable(role = Role.Button) { selected = entry },
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary)
                                    Text(entry.body, maxLines = 3, overflow = TextOverflow.Ellipsis, color = AppColors.TextPrimary)
                                    Text(entry.byline, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                                StaffQueueActions(entry) { operation = it }
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { entry ->
        OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); selected = null }) { close ->
            StaffEntryDetails(viewModel, sessionId, entry, onClose = close) { operation = it }
        }
    }

    selectedCampus?.let { application ->
        StaffCampusReviewOverlay(viewModel, sessionId, application, onClose = { selectedCampus = null }) { message ->
            confirmation = message
            attempt++
        }
    }

    operation?.let { pending ->
        StaffReasonDialog(
            pending,
            onDismiss = { operation = null },
            onRefresh = { operation = null; selected = null; attempt++ },
            onSubmit = { reason, days -> viewModel.staff.applyStaffOperation(sessionId, pending, reason, days) },
            onSuccess = {
                confirmation = "已${pending.action.label}"
                operation = null
                selected = null
            },
        )
    }
}

private val StaffQueueEntry.byline: String
    get() = listOfNotNull(author, relativeIsoTime(createdAt).takeIf { it.isNotBlank() }).joinToString(" · ")

@Composable
internal fun StaffHeader(title: String, onClose: () -> Unit, onRefresh: (() -> Unit)? = null, backEnabled: Boolean = true) {
    GlassTopBar(Modifier.padding(end = 12.dp)) {
        BackButton(onClick = onClose, enabled = backEnabled)
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = AppColors.TextPrimary)
        onRefresh?.let { TextButton(onClick = it) { Text("刷新", color = AppColors.AccentInk) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffQueueActions(entry: StaffQueueEntry, onAction: (StaffOperation) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        entry.actions.forEach { action ->
            val reject = action == StaffAction.Reject || action == StaffAction.RejectAppeal
            TextButton(onClick = { onAction(StaffOperation(entry.target, action)) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(action.label, color = if (reject) AppColors.Danger else AppColors.AccentInk)
            }
        }
    }
}

@Composable
private fun StaffEntryDetails(
    viewModel: AppViewModel, sessionId: String, entry: StaffQueueEntry, onClose: () -> Unit,
    onAction: (StaffOperation) -> Unit,
) {
    var logs by remember { mutableStateOf<List<StaffLogDto>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(sessionId, entry.target, attempt) {
        error = null
        staffResult {
            viewModel.communityAuthorized(sessionId) {
                staffHistory(it, checkNotNull(entry.target.kind.historyPath), entry.target.historyId)
            }
        }.onSuccess { logs = it }.onFailure { error = it.staffMessage() }
    }
    Column(Modifier.fillMaxSize().background(AppColors.Canvas).safeDrawingPadding()) {
        StaffHeader("审核详情", onClose)
        LazyColumn(
            contentPadding = PaddingValues(PageGutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            item {
                Text(entry.title, style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary)
                Text(entry.byline, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                val body = remember(entry.body) { decodeCommunityPostLayout(entry.body).markdown }
                val media = remember(body) { parseCommunityPostMedia(body) }
                if (media.markdown.isNotBlank()) {
                    Box(Modifier.padding(top = 8.dp)) {
                        MarkdownBody(media.markdown, fontSizeSp = 16, accentColor = AppColors.Accent, showDocumentTitle = false)
                    }
                }
                PostMediaGrid(body, urls = media.images)
                if (media.extraImages > 0) {
                    Text("另有 ${media.extraImages} 张图片", color = AppColors.TextSecondary)
                }
                entry.details.forEach { Text(it, color = AppColors.TextSecondary, modifier = Modifier.padding(top = 4.dp)) }
            }
            item { Text("处置历史", style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary) }
            val failure = error
            val history = logs
            when {
                failure != null -> item { StaffLoadError(failure) { attempt++ } }
                history == null -> item { CircularProgressIndicator(color = AppColors.Accent, modifier = Modifier.size(24.dp)) }
                history.isEmpty() -> item { Text("暂无处置记录", color = AppColors.TextSecondary) }
                else -> items(history, key = { it.id }) { log -> StaffHistoryRow(log) }
            }
        }
        HorizontalDivider(color = AppColors.Divider)
        Box(Modifier.padding(horizontal = 16.dp)) { StaffQueueActions(entry, onAction) }
    }
}

@Composable
private fun StaffHistoryRow(log: StaffLogDto) {
    val actor = when (log.actorType) {
        "SYSTEM" -> "系统"
        "AUTHOR" -> "作者"
        "ADMIN" -> log.adminId?.let { "员工 ${it}" } ?: "管理员（未记录具体账号）"
        else -> log.actorType
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(staffLogLabel(log.action), color = AppColors.TextPrimary, style = MaterialTheme.typography.titleSmall)
        Text("${actor} · ${relativeIsoTime(log.createdAt)}", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        log.reason?.takeIf { it.isNotBlank() }?.let { Text(it, color = AppColors.TextPrimary) }
        HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun staffLogLabel(action: String): String = when (action) {
    "MANUAL_APPROVE", "COMMENT_APPROVE" -> "审核通过"
    "MANUAL_REJECT", "COMMENT_REJECT" -> "审核拒绝"
    "MANUAL_QUARANTINE", "COMMENT_QUARANTINE" -> "隐藏待审"
    "ADMIN_POST_FEATURE" -> "置顶到横幅"
    "ADMIN_POST_UNFEATURE" -> "取消横幅置顶"
    "ADMIN_POST_DELETE", "COMMENT_DELETE" -> "删除"
    "ADMIN_POST_RESTORE" -> "恢复已删除帖子"
    "APPEAL_SUBMIT" -> "提交申诉"
    "APPEAL_ACCEPT" -> "通过申诉"
    "APPEAL_REJECT" -> "驳回申诉"
    else -> action
}

@Composable
internal fun StaffLoadError(error: String, onRetry: () -> Unit) {
    Column {
        Text(error, color = AppColors.Danger)
        TextButton(onClick = onRetry) { Text("重试", color = AppColors.AccentInk) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StaffReasonDialog(
    operation: StaffOperation,
    onDismiss: () -> Unit,
    onSubmit: suspend (String, Int) -> Unit,
    onSuccess: () -> Unit,
    onRefresh: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val action = operation.action
    val isMute = action == StaffAction.Mute
    val limit = if (isMute) 200 else 300
    val reasons = when (action) {
        StaffAction.Approve, StaffAction.Restore, StaffAction.RestoreDeleted, StaffAction.AcceptAppeal -> listOf("复核通过", "误判纠正")
        StaffAction.Feature -> listOf("社区优质内容", "重要社区公告")
        StaffAction.Unfeature -> listOf("展示期结束", "横幅内容更新")
        else -> listOf("违反社区规范", "广告或引流", "重复内容")
    }
    var selected by remember(operation) { mutableStateOf<String?>(null) }
    var custom by remember(operation) { mutableStateOf("") }
    var days by remember(operation) { mutableIntStateOf(1) }
    var busy by remember(operation) { mutableStateOf(false) }
    var failure by remember(operation) { mutableStateOf<Throwable?>(null) }
    val reason = if (selected == "自定义") custom.trim() else selected.orEmpty()
    val status = (failure as? HttpException)?.code()
    val stale = status == 404 || status == 409

    OriginAlertDialog(
        onDismissRequest = onDismiss,
        dismissEnabled = !busy,
        containerColor = AppColors.SurfaceOpaque,
        title = { Text(action.label, color = AppColors.TextPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("处置原因（必填）", color = AppColors.TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (reasons + "自定义").forEach { option ->
                        StaffChoice(option, selected == option, !busy) { selected = option }
                    }
                }
                if (selected == "自定义") {
                    TextField(
                        value = custom, onValueChange = { if (it.length <= limit) custom = it },
                        label = { Text("填写原因") }, supportingText = { Text("${custom.length}/${limit}") },
                        minLines = 2, maxLines = 4, enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = AppColors.ChipIdle, unfocusedContainerColor = AppColors.ChipIdle,
                            focusedIndicatorColor = AppColors.Accent, cursorColor = AppColors.Accent,
                        ),
                    )
                }
                if (isMute) {
                    Text("禁言时长", color = AppColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 7, 30).forEach { duration ->
                            StaffChoice("${duration} 天", days == duration, !busy) { days = duration }
                        }
                    }
                }
                if (busy) Text("提交中…", color = AppColors.TextSecondary)
                failure?.let { Text(it.staffMessage(), color = AppColors.Danger) }
            }
        },
        confirmButton = {
            val dialog = this
            if (stale && onRefresh != null) {
                TextButton(onClick = { closeWith(onRefresh) }) { Text("刷新", color = AppColors.AccentInk) }
            } else {
                TextButton(
                    enabled = reason.isNotBlank() && !busy && !stale,
                    onClick = {
                        busy = true
                        failure = null
                        scope.launch {
                            staffResult { onSubmit(reason, days) }
                                .onSuccess { busy = false; dialog.closeWith(onSuccess) }
                                .onFailure { busy = false; failure = it }
                        }
                    },
                ) { Text("确认", color = if (reason.isNotBlank() && !busy && !stale) AppColors.AccentInk else AppColors.TextMuted) }
            }
        },
        dismissButton = { TextButton(onClick = this::dismiss, enabled = !busy) { Text("取消", color = AppColors.TextSecondary) } },
    )
}

@Composable
private fun StaffChoice(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(border = null,
        selected = selected, onClick = onClick, label = { Text(label) }, enabled = enabled,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = AppColors.ChipIdle, labelColor = AppColors.TextPrimary,
            selectedContainerColor = AppColors.Accent, selectedLabelColor = AppColors.OnAccent,
        ),
    )
}
