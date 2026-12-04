package cn.tonglu.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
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
import cn.tonglu.app.data.campus.CHSI_CLIENT_CONSENT
import cn.tonglu.app.data.campus.ChsiCapture
import cn.tonglu.app.data.campus.ChsiPageReader
import cn.tonglu.app.data.campus.ChsiReportDialog
import cn.tonglu.app.data.campus.chsiReportAddress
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
    var showChsi by remember(sessionId) { mutableStateOf(false) }
    var chsiFallback by remember(sessionId) { mutableStateOf(false) }
    var consentForScreenshot by remember(sessionId) { mutableStateOf(false) }
    var capture by remember(sessionId) { mutableStateOf<ChsiCapture?>(null) }
    var captureSubmissionStarted by remember(sessionId) { mutableStateOf(false) }
    var chsiPhoto by remember(sessionId) { mutableStateOf<Uri?>(null) }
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
    val preparedChsi = campusProofPhoto(sessionId, chsiPhoto)
    DisposableEffect(lifecycleOwner, state.session?.sessionId) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && state.session != null) viewModel.loadCampusIdentity() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.session?.sessionId) { if (state.session != null) viewModel.loadCampusIdentity() }
    LaunchedEffect(countdownEnd) {
        while (true) {
            seconds = ((countdownEnd - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
            if (seconds == 0) break
            delay(500)
        }
    }
    var browserError by remember(sessionId) { mutableStateOf<String?>(null) }
    fun openOfficial(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            browserError = null
        } catch (_: android.content.ActivityNotFoundException) {
            browserError = "无法打开系统浏览器，请检查设备上的浏览器设置"
        }
    }
    fun clearDraft() {
        name = ""
        reportCode = ""
        note = ""
        photo = null
        backPhoto = null
        chsiPhoto = null
        chsiFallback = false
        capture = null
    }
    fun submitChsi(photo: ByteArray, extract: String? = null) {
        val device = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.matches(Regex("[a-fA-F0-9]{1,16}")) }?.padStart(16, '0')
        viewModel.submitCampusVerification("CHSI", name, reportCode, note, listOf(photo), CHSI_CLIENT_CONSENT, extract, device) { ok ->
            if (ok) clearDraft()
        }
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
                        Text(message, Modifier.fillMaxWidth().background(blue.copy(alpha = .08f), RoundedCornerShape(14.dp)).padding(14.dp), color = blue)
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
                                    Text(
                                        if (identity.manualAvailable) "在本机打开学信网报告，确认截图和报告字段后提交核验。"
                                        else "截图核验暂不可用，可提交在线验证码供审核员核对。",
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                    TextButton(onClick = { openOfficial("https://www.chsi.com.cn/xlcx/rhsq.jsp") }) { Text("打开学信网官方申请说明") }
                                    browserError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                } else Text(
                                    if (studentCard) "提交学生证或校园卡正面，反面可选。"
                                    else "选择学生证、电子校园卡或在读证明照片。上传时会缩小图片并移除照片位置元数据。",
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                                OutlinedTextField(name, { name = it.take(40) }, label = { Text("证明上的姓名") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), enabled = !busy && !pending)
                                if (method == "CHSI") OutlinedTextField(reportCode, {
                                    reportCode = it.filter(Char::isLetterOrDigit).take(16)
                                    chsiFallback = false
                                    chsiPhoto = null
                                }, label = { Text("在线验证码（12 或 16 位）") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), enabled = !busy && !pending)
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
                                val chsiClient = method == "CHSI" && identity.manualAvailable
                                val validMaterial = if (method == "CHSI") campusReportCodePattern.matches(reportCode.trim())
                                    else prepared?.photo != null && identity.manualAvailable &&
                                        (!studentCard || backPhoto == null || preparedBack?.photo != null)
                                val valid = name.trim().length >= 2 && validMaterial && !busy && !pending
                                if (chsiClient && chsiFallback) {
                                    Text("请截取报告区域，并保留学校、姓名、学籍状态及报告有效期。", modifier = Modifier.padding(top = 10.dp))
                                    TextButton(onClick = { openOfficial(chsiReportAddress(reportCode.trim())) }, enabled = valid) {
                                        Text("在系统浏览器打开报告")
                                    }
                                    CampusPhotoField("报告截图", chsiPhoto, preparedChsi, !busy && !pending) { chsiPhoto = it }
                                    Button(onClick = { preparedChsi?.photo?.let { submitChsi(it.jpeg) } },
                                        enabled = valid && preparedChsi?.photo != null,
                                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                                    ) { Text(if (busy) "正在提交…" else "提交截图") }
                                    TextButton(onClick = { chsiFallback = false; chsiPhoto = null }, enabled = !busy) { Text("返回在线核验") }
                                } else {
                                    Button(onClick = {
                                        focusManager.clearFocus()
                                        consentForScreenshot = false
                                        showConsent = true
                                    }, enabled = valid, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                                        Text(when {
                                            busy -> "正在处理…"
                                            pending -> "已有申请待审核"
                                            chsiClient -> "开始核验"
                                            else -> "提交审核"
                                        })
                                    }
                                    if (chsiClient) TextButton(onClick = {
                                        focusManager.clearFocus()
                                        consentForScreenshot = true
                                        showConsent = true
                                    }, enabled = valid) { Text("手动截图上传") }
                                }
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
        val chsiClient = chsi && identity.manualAvailable
        val photos = if (chsi) emptyList() else listOfNotNull(prepared?.photo?.jpeg, preparedBack?.photo?.jpeg?.takeIf { method == "STUDENT_CARD" })
        val proof = when (method) {
            "CHSI" -> if (chsiClient) "学信网在线验证码、报告截图及读取的报告字段" else "学信网在线验证码"
            "STUDENT_CARD" -> "学生证或校园卡照片"
            else -> "学生证、电子校园卡或在读证明照片"
        }
        val materialDays = if (method == "STUDENT_CARD" || chsiClient) 30 else 7
        OriginAlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("校园身份核验 · 敏感个人信息处理同意") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("我们将收集学校（${identity.schoolName}）、证明上的姓名、$proof，以及你自愿填写的补充说明。")
                    Text("这些信息仅用于核验在读身份，通过后可获得发帖图片、发布二手书等功能的认证资格。")
                    Text(when {
                        chsiClient -> "同意后，可在本机的独立浏览会话打开学信网。请自己完成学信网的验证码。应用会读取报告字段并截取报告区域，待你确认后才上传。截图可能含身份证号等敏感信息，将加密保存。我们会记录读取时间、App 版本，并用设备标识限制短时间内多次失败的申请。读取失败时也可手动上传报告截图，供人工核对。"
                        chsi -> "审核员会在学信网官网用验证码查看报告。"
                        else -> "持校园身份审核权限的管理员会人工核对照片。"
                    })
                    Text("未审材料最长保留 30 天，审结后 $materialDays 天内删除。核验结论保留至有效期届满后 180 天，无有效期的自审结或撤回后保留 180 天，用于防止重复认证与处理申诉。")
                    Text("只有持审核权限的管理员可以查看你提交的姓名和材料，审核访问和操作均留有审计记录。")
                    Text("你可以撤回待审申请、删除认证记录。注销账号时也会删除记录和材料。不同意不影响其他功能。")
                    LegalDocumentLinks()
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && !identity.applications.any { it.status == "PENDING" }, onClick = {
                    closeWith {
                        showConsent = false
                        if (chsiClient) {
                            if (consentForScreenshot) chsiFallback = true else showChsi = true
                        } else {
                            viewModel.submitCampusVerification(method, name, reportCode, note, photos, campusConsentVersion) { ok ->
                                if (ok) clearDraft()
                            }
                        }
                    }
                }) { Text(if (chsiClient) "同意并继续" else "同意并提交") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("不同意") } },
        )
    }
    if (showChsi && sessionId != null) key(sessionId) {
        ChsiReportDialog(reportCode.trim(), onClose = { showChsi = false }, onFallback = {
            showChsi = false
            chsiFallback = true
        }, onRead = {
            showChsi = false
            captureSubmissionStarted = false
            capture = it
        })
    }
    capture?.let { result ->
        Dialog(onDismissRequest = { if (!busy) capture = null }, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
            Surface(shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("确认学信网报告", style = MaterialTheme.typography.titleLarge)
                    ChsiPageReader.displayLabels.forEach { (key, label) ->
                        result.fields[key]?.let { Text("$label · $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    Image(result.screenshot.asImageBitmap(), "将提交的学信网报告截图",
                        Modifier.fillMaxWidth().heightIn(max = 320.dp), contentScale = ContentScale.Fit)
                    state.identityMessage?.takeIf { captureSubmissionStarted && !busy }?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { capture = null }, enabled = !busy) { Text("取消") }
                        Button(onClick = {
                            captureSubmissionStarted = true
                            submitChsi(result.jpeg, result.extractJson())
                        }, enabled = !busy) {
                            Text(if (busy) "正在提交…" else "提交")
                        }
                    }
                }
            }
        }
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
