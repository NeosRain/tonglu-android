package cn.tonglu.app.ui.profile

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.relativeIsoTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card as MiuixCard

@Composable
internal fun ColumnScope.StaffCampusQueue(
    viewModel: AppViewModel,
    sessionId: String,
    revision: Int,
    refresh: Int,
    feedback: String?,
    onSelect: (StaffCampusApplicationDto) -> Unit,
) {
    var rows by remember(sessionId) { mutableStateOf<List<StaffCampusApplicationDto>?>(null) }
    var failure by remember(sessionId) { mutableStateOf<String?>(null) }
    var attempt by remember(sessionId) { mutableIntStateOf(0) }
    LaunchedEffect(sessionId, revision, refresh, attempt) {
        rows = null
        failure = null
        staffResult { viewModel.communityAuthorized(sessionId) { staffCampusApplications(it) } }
            .onSuccess { rows = it }
            .onFailure { failure = it.staffMessage() }
    }
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        feedback?.let { message -> item { Text(message, color = AppColors.TextSecondary) } }
        val applications = rows
        val error = failure
        when {
            error != null -> item { StaffLoadError(error) { attempt++ } }
            applications == null -> item { CircularProgressIndicator(Modifier.size(24.dp), color = AppColors.Accent) }
            applications.isEmpty() -> item { Text("暂无待审校园身份申请", color = AppColors.TextSecondary) }
            else -> items(applications, key = { it.id }) { row ->
                MiuixCard(insideMargin = PaddingValues(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(row.user.displayName ?: row.user.username, style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary)
                    Text("${row.schoolName} · ${campusMethodLabel(row.method)}", color = AppColors.TextSecondary)
                    Text(relativeIsoTime(row.createdAt), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                    TextButton(onClick = { onSelect(row) }) { Text("查看申请", color = AppColors.AccentInk) }
                }
            }
        }
    }
}

@Composable
internal fun StaffCampusReviewOverlay(
    viewModel: AppViewModel,
    sessionId: String,
    application: StaffCampusApplicationDto,
    onClose: () -> Unit,
    onReviewed: (String) -> Unit,
) {
    var busy by remember(application.id) { mutableStateOf(false) }
    OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); onClose() }, backEnabled = !busy) { close ->
        StaffCampusDetails(viewModel, sessionId, application, busy, onBusyChange = { busy = it }, close = close) { message ->
            onReviewed(message)
            close()
        }
    }
}

@Composable
private fun StaffCampusDetails(
    viewModel: AppViewModel,
    sessionId: String,
    application: StaffCampusApplicationDto,
    busy: Boolean,
    onBusyChange: (Boolean) -> Unit,
    close: () -> Unit,
    onReviewed: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var checked by remember { mutableStateOf(false) }
    var decision by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    fun review(status: String, selfConfirmed: Boolean) {
        onBusyChange(true)
        failure = null
        val request = CampusReviewRequest(status, decision.trim(), checked.takeIf { status == "APPROVED" }, true.takeIf { selfConfirmed })
        scope.launch {
            staffResult { viewModel.communityAuthorized(sessionId) { staffCampusReview(it, application.id, request) } }
                .onSuccess { onReviewed(if (status == "APPROVED") "已通过在读核验" else "已拒绝本次申请") }
                .onFailure {
                    failure = it.staffMessage()
                    onBusyChange(false)
                }
        }
    }

    Column(Modifier.fillMaxSize().background(AppColors.Canvas).safeDrawingPadding().imePadding()) {
        StaffHeader("校园身份审核", onClose = close, backEnabled = !busy)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${application.user.displayName ?: application.user.username} · @${application.user.username}", color = AppColors.TextPrimary)
                    Text("学校 · ${application.schoolName}", color = AppColors.TextPrimary)
                    Text("证明姓名 · ${application.applicantName ?: "已清理"}", color = AppColors.TextPrimary)
                    if (application.method == "CHSI") {
                        val reportUrl = chsiReportUrl(application.reportCode)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SelectionContainer(Modifier.weight(1f)) {
                                Text("在线验证码 · ${application.reportCode ?: "未提供 / 已清理"}", color = AppColors.TextPrimary)
                            }
                            TextButton(enabled = reportUrl != null, onClick = {
                                reportUrl?.let {
                                    try {
                                        uriHandler.openUri(it)
                                    } catch (_: IllegalArgumentException) {
                                        failure = "无法打开浏览器，请检查设备上的浏览器设置"
                                    }
                                }
                            }) { Text("查看学信网报告") }
                        }
                        if (reportUrl == null) Text("验证码格式不对，请让申请人重新提交", color = AppColors.Danger)
                    }
                    application.note?.takeIf(String::isNotBlank)?.let { Text("补充说明 · $it", color = AppColors.TextPrimary) }
                    if (application.method == "CHSI") {
                        val screen = application.autoScreen
                        screen?.summary()?.let { Text(it, color = AppColors.TextSecondary) }
                        screen?.fields?.let { fields ->
                            val details = listOfNotNull(
                                fields.name?.let { "姓名 $it" }, fields.school?.let { "学校 $it" },
                                fields.status?.let { "学籍 $it" }, fields.validUntil?.let { "有效期 $it" },
                            )
                            if (details.isNotEmpty()) Text(details.joinToString(" · "), color = AppColors.TextSecondary)
                        }
                    }
                }
            }
            if (application.materialCount > 0) item { StaffCampusPhotos(viewModel, sessionId, application) }
            item {
                if (application.canReview) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = { checked = it }, enabled = !busy)
                        Text("已核对学校、当前在读状态、材料有效性及与申请人的关联", color = AppColors.TextPrimary)
                    }
                    OutlinedTextField(
                        decision, { decision = it.take(300) }, label = { Text("审核结论（必填）") },
                        maxLines = 4, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    )
                } else Text("当前角色不能审核自己的申请", color = AppColors.TextSecondary)
                failure?.let { Text(it, color = AppColors.Danger, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        if (application.canReview) {
            HorizontalDivider(color = AppColors.Divider)
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
                val canAct = !busy && decision.trim().length >= 2
                TextButton(
                    onClick = { if (application.selfApplication) confirmation = "REJECTED" else review("REJECTED", false) },
                    enabled = canAct,
                ) { Text("拒绝") }
                Button(
                    onClick = { if (application.selfApplication) confirmation = "APPROVED" else review("APPROVED", false) },
                    enabled = canAct && checked,
                ) { Text(if (busy) "处理中…" else "通过在读核验") }
            }
        }
    }
    confirmation?.let { status ->
        OriginAlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text("你正在审核自己的申请") },
            text = { Text(if (status == "APPROVED") "确认通过本次在读身份核验？" else "确认拒绝本次申请？") },
            confirmButton = { TextButton(onClick = { closeWith { confirmation = null; review(status, true) } }) { Text("确认") } },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
        )
    }
}

@Composable
private fun StaffCampusPhotos(viewModel: AppViewModel, sessionId: String, application: StaffCampusApplicationDto) {
    var attempt by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<Map<Int, Result<ImageBitmap>>>(emptyMap()) }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sessionId, application.id, attempt) {
        failure = null
        photos = emptyMap()
        staffResult { viewModel.communityAuthorized(sessionId) { staffCampusPreviews(it, application.id) } }
            .onFailure { failure = it.staffMessage() }
            .onSuccess { previews ->
                for (preview in previews) {
                    photos = photos + (preview.index to staffResult {
                        withContext(Dispatchers.IO) {
                            val bytes = viewModel.communityAuthorized(sessionId) {
                                staffCampusMaterial(it, application.id, preview.index, preview.token).use { body -> body.bytes() }
                            }
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            var sample = 1
                            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
                            val options = BitmapFactory.Options().apply { inSampleSize = sample }
                            checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "照片无法预览" }.asImageBitmap()
                        }
                    })
                }
            }
    }
    failure?.let {
        StaffLoadError(it) { attempt++ }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(application.materialCount) { index ->
            val label = if (application.method == "STUDENT_CARD") {
                if (index == 0) "证件正面" else "证件反面"
            } else "证明照片"
            Text(label, color = AppColors.TextPrimary)
            val result = photos[index]
            when {
                result == null -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                result.isFailure -> StaffLoadError(result.exceptionOrNull()!!.staffMessage()) { attempt++ }
                else -> Image(result.getOrThrow(), label, Modifier.fillMaxWidth().heightIn(max = 380.dp), contentScale = ContentScale.Fit)
            }
        }
    }
}
