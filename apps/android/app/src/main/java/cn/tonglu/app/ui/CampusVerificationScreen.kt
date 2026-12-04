package cn.tonglu.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.tonglu.app.data.PreparedProofPhoto
import cn.tonglu.app.data.ProofPhoto
import cn.tonglu.app.data.campusMethodLabel
import top.yukonga.miuix.kmp.basic.Card as MiuixCard

@Composable
fun CampusVerificationScreen(state: AppUiState, viewModel: AppViewModel, onBack: () -> Unit, onLogin: () -> Unit,
    openEmail: Boolean = false) {
    // 返回由外层统一处理，本页表单没有独立的返回层级。
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val identity = state.campusIdentity
    val busy = state.identityBusy
    val lifecycleOwner = LocalLifecycleOwner.current
    val blue = AppColors.Accent
    var method by rememberSaveable(state.session?.sessionId, openEmail) { mutableStateOf(if (openEmail) "EMAIL" else "CHSI") }
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    // 证明材料不写 SavedState、SharedPreferences 或 Room。
    val sessionId = state.session?.sessionId
    var chsiSubmitted by remember(sessionId) { mutableStateOf(false) }
    var name by remember(sessionId) { mutableStateOf("") }
    var reportCode by remember(sessionId) { mutableStateOf("") }
    var note by remember(sessionId) { mutableStateOf("") }
    var photo by remember(sessionId) { mutableStateOf<Uri?>(null) }
    var backPhoto by remember(sessionId) { mutableStateOf<Uri?>(null) }
    var showConsent by remember(sessionId) { mutableStateOf(false) }
    var showDelete by remember(sessionId) { mutableStateOf(false) }
    var sentTo by remember { mutableStateOf("") }
    var countdownEnd by rememberSaveable { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var withdrawId by remember(sessionId) { mutableStateOf<String?>(null) }
    val prepared = campusProofPhoto(sessionId, photo)
    val preparedBack = campusProofPhoto(sessionId, backPhoto)
    DisposableEffect(lifecycleOwner, state.session?.sessionId) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && state.session != null) viewModel.loadCampusIdentity() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.session?.sessionId) { if (state.session != null) viewModel.loadCampusIdentity() }
    val pendingChsiId = identity?.applications?.firstOrNull { it.method == "CHSI" && it.status == "PENDING" }?.id
    LaunchedEffect(sessionId, pendingChsiId) {
        if (sessionId != null && pendingChsiId != null) repeat(4) {
            delay(6_000)
            viewModel.loadCampusIdentity()
        }
    }
    LaunchedEffect(countdownEnd) {
        while (true) {
            seconds = ((countdownEnd - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
            if (seconds == 0) break
            delay(500)
        }
    }
    fun openOfficial(url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    fun clearDraft() {
        name = ""
        reportCode = ""
        note = ""
        photo = null
        backPhoto = null
    }
    Surface(Modifier.fillMaxSize(), color = AppColors.Canvas) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                Text("校园身份", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (state.session != null) TextButton(onClick = viewModel::loadCampusIdentity, enabled = !busy && !state.identityLoading) { Text("刷新") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (state.session == null) {
                    MiuixCard(insideMargin = PaddingValues(18.dp)) {
                        Text("先登录应用账号", style = MaterialTheme.typography.titleMedium)
                        Text("认证结果与应用账号关联。本机课表和成绩仍可直接使用。", modifier = Modifier.padding(vertical = 12.dp))
                        Button(onClick = onLogin) { Text("登录 / 注册") }
                    }
                } else {
                    MiuixCard(insideMargin = PaddingValues(18.dp)) {
                        Text(identity?.summary() ?: "认证信息", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        identity?.validUntil?.let { Text("在读身份复核期限：${it.take(10)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                        Text("学籍报告和人工材料可用于核验在读身份。校园邮箱仅用于绑定账号。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                        if (state.identityLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), color = blue)
                    }
                    state.identityMessage?.let { message ->
                        val notice = if (chsiSubmitted) message.replaceFirst(
                            "申请已提交，审核结果会显示在这里", "已提交，管理员会在学信网核对后处理",
                        ) else message
                        Text(notice, Modifier.fillMaxWidth().background(blue.copy(alpha = .08f), RoundedCornerShape(14.dp)).padding(14.dp), color = blue)
                    }
                    if (identity != null) {
                        val pending = identity.applications.any { it.status == "PENDING" }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val methods = listOf("CHSI", "MANUAL", "STUDENT_CARD").map { it to campusMethodLabel(it) } + ("EMAIL" to "校园邮箱")
                            methods.forEach { (key, title) ->
                                FilterChip(selected = method == key, onClick = { method = key }, label = { Text(title) }, enabled = !busy)
                            }
                        }
                        MiuixCard(insideMargin = PaddingValues(18.dp)) {
                            if (method == "EMAIL") {
                                Text("绑定校园邮箱", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (!identity.emailAvailable) Text("学校邮箱域名或发信通道尚未配置。可以先选择学信网报告或人工认证。", Modifier.padding(top = 10.dp))
                                else {
                                    Text("支持：${identity.campusEmailDomains.joinToString { "@$it" }}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                                    OutlinedTextField(email, { email = it.take(254) }, label = { Text("学校邮箱") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !busy)
                                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("验证码") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), enabled = !busy)
                                        TextButton(onClick = {
                                            val recipient = email.trim().lowercase()
                                            viewModel.requestCampusEmailCode(recipient) { ok -> if (ok) { sentTo = recipient; countdownEnd = System.currentTimeMillis() + 60000 } }
                                        }, enabled = !busy && seconds == 0 && email.isNotBlank()) { Text(if (seconds > 0) "${seconds}s" else "发送") }
                                    }
                                    Button(onClick = { viewModel.bindCampusEmail(email, code) }, enabled = !busy && code.length == 6 && sentTo == email.trim().lowercase(), modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text("验证邮箱") }
                                }
                            } else {
                                val studentCard = method == "STUDENT_CARD"
                                val title = when (method) {
                                    "CHSI" -> "学籍在线验证报告"
                                    "STUDENT_CARD" -> campusMethodLabel(method)
                                    else -> "人工核验材料"
                                }
                                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(identity.schoolName, color = blue, modifier = Modifier.padding(top = 8.dp))
                                if (method == "CHSI") {
                                    Text("提交学籍报告的在线验证码后，管理员会在学信网核对。", modifier = Modifier.padding(top = 10.dp))
                                    TextButton(onClick = { openOfficial("https://www.chsi.com.cn/xlcx/rhsq.jsp") }) { Text("打开学信网官方申请说明") }
                                } else Text(
                                    if (studentCard) "提交学生证或校园卡正面，反面可选。"
                                    else "选择学生证、电子校园卡或在读证明照片。上传时会缩小图片并移除照片位置元数据。",
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                                OutlinedTextField(name, { name = it.take(40) }, label = { Text("证明上的姓名") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !busy && !pending)
                                if (method == "CHSI") OutlinedTextField(reportCode, { reportCode = it.filter(Char::isLetterOrDigit).take(16) }, label = { Text("在线验证码（12 或 16 位）") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !busy && !pending)
                                else {
                                    val canChoose = !busy && !pending && identity.manualAvailable
                                    MiuixCard(insideMargin = PaddingValues(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                                        Text("请遮挡身份证号、银行卡号等与在读身份无关的信息，只需能看清学校、姓名、学院 / 有效期。", style = MaterialTheme.typography.bodySmall)
                                    }
                                    CampusPhotoField(if (studentCard) "正面照片" else "证明照片", photo, prepared, canChoose) { photo = it }
                                    if (studentCard) CampusPhotoField("反面照片（可选）", backPhoto, preparedBack, canChoose) { backPhoto = it }
                                    if (!identity.manualAvailable) Text("人工材料通道尚未配置，请使用学信网报告", color = MaterialTheme.colorScheme.error)
                                }
                                OutlinedTextField(note, { note = it.take(500) }, label = { Text("补充说明（可选）") }, maxLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !busy && !pending)
                                val validMaterial = if (method == "CHSI") campusReportCodePattern.matches(reportCode.trim())
                                    else prepared?.photo != null && identity.manualAvailable &&
                                        (!studentCard || backPhoto == null || preparedBack?.photo != null)
                                val valid = name.trim().length >= 2 && validMaterial
                                Button(onClick = {
                                    focusManager.clearFocus()
                                    showConsent = true
                                }, enabled = valid && !busy && !pending, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(if (busy) "正在处理…" else if (pending) "已有申请待审核" else "提交审核") }
                            }
                        }
                        if (identity.applications.isNotEmpty()) {
                            Text("申请记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            identity.applications.forEach { application ->
                                MiuixCard(insideMargin = PaddingValues(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(campusMethodLabel(application.method), modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                        Text(application.statusLabel(), color = blue, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text("${application.schoolName} · ${application.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                                    application.decision?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
                                    if (application.status == "PENDING") TextButton(onClick = { withdrawId = application.id }, enabled = !busy) { Text("撤回申请") }
                                }
                            }
                        }
                        TextButton(onClick = {
                            focusManager.clearFocus()
                            showDelete = true
                        }, enabled = !busy) {
                            Text("删除我的认证记录", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (showConsent && identity != null) {
        val chsi = method == "CHSI"
        val photos = if (chsi) emptyList() else listOfNotNull(prepared?.photo?.jpeg, preparedBack?.photo?.jpeg?.takeIf { method == "STUDENT_CARD" })
        val proof = when (method) {
            "CHSI" -> "学信网在线验证码"
            "STUDENT_CARD" -> "学生证或校园卡照片"
            else -> "学生证、电子校园卡或在读证明照片"
        }
        val materialDays = if (method == "STUDENT_CARD") 30 else 7
        OriginAlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("校园身份核验 · 敏感个人信息处理同意") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("我们将收集学校（${identity.schoolName}）、证明上的姓名、$proof，以及你自愿填写的补充说明。")
                    Text("这些信息仅用于核验在读身份，通过后可获得发帖图片、发布二手书等功能的认证资格。")
                    Text(if (chsi) "启用自动核验时，系统会将验证码提交给学信网查询。人工复核时，审核员会在学信网官网用验证码查看报告。" else "持校园身份审核权限的管理员会人工核对照片。")
                    Text("未审材料最长保留 30 天，审结后 $materialDays 天内删除。核验结论保留至有效期届满后 180 天，无有效期的自审结或撤回后保留 180 天，用于防止重复认证与处理申诉。")
                    Text("只有持审核权限的管理员可以查看你提交的姓名和材料，审核访问和操作均留有审计记录。")
                    Text("你可以撤回待审申请、删除认证记录。注销账号时也会删除记录和材料。不同意不影响其他功能。")
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && !identity.applications.any { it.status == "PENDING" }, onClick = {
                    closeWith {
                        showConsent = false
                        val submittedMethod = method
                        viewModel.submitCampusVerification(submittedMethod, name, reportCode, note, photos, campusConsentVersion) { ok ->
                            if (ok) { chsiSubmitted = submittedMethod == "CHSI"; clearDraft() }
                        }
                    }
                }) { Text("同意并提交") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("不同意") } },
        )
    }
    if (showDelete) OriginAlertDialog(
        onDismissRequest = { showDelete = false },
        title = { Text("删除我的认证记录？") },
        text = { Text("删除后将撤销现有校园认证，清除申请记录、姓名、验证码和照片，并保留匿名审计事件。需要认证资格的功能可在重新通过核验后使用。") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                closeWith {
                    showDelete = false
                    viewModel.deleteCampusVerification { ok -> if (ok) clearDraft() }
                }
            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )
    if (withdrawId != null) OriginAlertDialog(onDismissRequest = { withdrawId = null }, title = { Text("撤回申请？") }, text = { Text("原始材料将移除。你可以重新补充材料后提交。") }, confirmButton = { TextButton(onClick = { closeWith { withdrawId?.let(viewModel::withdrawCampusVerification); withdrawId = null } }) { Text("撤回") } }, dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } })
}

private const val campusConsentVersion = "2026-12-04"
private val campusReportCodePattern = Regex("""\d{12}|[AX][A-Za-z0-9]{15}""")

private data class CampusPhotoResult(val uri: Uri, val photo: PreparedProofPhoto? = null, val error: String? = null)

@Composable
private fun campusProofPhoto(sessionId: String?, uri: Uri?): CampusPhotoResult? {
    val context = LocalContext.current.applicationContext
    val result by key(sessionId, uri) {
        produceState<CampusPhotoResult?>(null) {
            if (uri != null) {
                try {
                    value = CampusPhotoResult(uri, photo = withContext(Dispatchers.IO) { ProofPhoto.prepare(context, uri) })
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    value = CampusPhotoResult(uri, error = error.message ?: "照片无法读取，请重新选择")
                }
            }
        }
    }
    return result?.takeIf { it.uri == uri }
}

@Composable
private fun CampusPhotoField(label: String, uri: Uri?, result: CampusPhotoResult?, enabled: Boolean, onChange: (Uri?) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { if (it != null) onChange(it) }
    OutlinedButton(onClick = { picker.launch("image/*") }, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(if (uri == null) "选择$label" else "重新选择$label")
    }
    if (uri != null) {
        if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = AppColors.Accent)
        result?.photo?.let {
            Image(it.preview.asImageBitmap(), "将提交的$label", Modifier.fillMaxWidth().height(200.dp).padding(top = 12.dp), contentScale = ContentScale.Fit)
        }
        result?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        TextButton(onClick = { onChange(null) }, enabled = enabled) { Text("移除$label") }
    }
}
