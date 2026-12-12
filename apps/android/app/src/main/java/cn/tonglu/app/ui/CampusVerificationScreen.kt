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
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    openEmail: Boolean = false, openChsi: Boolean = false) {
    // 返回由外层统一处理，本页表单没有独立的返回层级。
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val controller = viewModel.identity
    val identityState by controller.state.collectAsStateWithLifecycle()
    val identity = identityState.campusIdentity
    val busy = identityState.identityBusy
    val lifecycleOwner = LocalLifecycleOwner.current
    val sessionId = state.session?.sessionId
    var method by rememberSaveable(sessionId, openEmail, openChsi) {
        mutableStateOf(when {
            openEmail -> CampusMethod.EMAIL
            openChsi -> CampusMethod.CHSI
            else -> null
        })
    }
    var updating by rememberSaveable(sessionId) { mutableStateOf(false) }
    var email by remember(sessionId) { mutableStateOf("") }
    var code by remember(sessionId) { mutableStateOf("") }
    // 证明材料不写 SavedState、SharedPreferences 或 Room。
    var showChsi by remember(sessionId) { mutableStateOf(false) }
    var chsiFallback by remember(sessionId) { mutableStateOf(false) }
    var consentForScreenshot by remember(sessionId) { mutableStateOf(false) }
    var capture by remember(sessionId) { mutableStateOf<ChsiCapture?>(null) }
    var captureSubmissionStarted by remember(sessionId) { mutableStateOf(false) }
    var chsiPhoto by remember(sessionId) { mutableStateOf<Uri?>(null) }
    var name by remember(sessionId) { mutableStateOf("") }
    var reportCode by remember(sessionId) { mutableStateOf("") }
    var photo by remember(sessionId) { mutableStateOf<Uri?>(null) }
    var showConsent by remember(sessionId) { mutableStateOf(false) }
    var showDelete by remember(sessionId) { mutableStateOf(false) }
    var sentTo by remember(sessionId) { mutableStateOf("") }
    var countdownEnd by rememberSaveable(sessionId) { mutableLongStateOf(0L) }
    var seconds by remember(sessionId) { mutableIntStateOf(0) }
    var withdrawId by remember(sessionId) { mutableStateOf<String?>(null) }
    val prepared = campusProofPhoto(sessionId, photo)
    val preparedChsi = campusProofPhoto(sessionId, chsiPhoto)
    DisposableEffect(lifecycleOwner, state.session?.sessionId) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && state.session != null) controller.loadCampusIdentity() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state.session?.sessionId) { if (state.session != null) controller.loadCampusIdentity() }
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
        photo = null
        chsiPhoto = null
        chsiFallback = false
        capture = null
    }
    fun onProofSubmitted(ok: Boolean) {
        if (ok) {
            clearDraft()
            method = null
        }
    }
    fun submitChsi(photo: ByteArray, extract: String? = null) {
        val device = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?.takeIf { it.matches(Regex("[a-fA-F0-9]{1,16}")) }?.padStart(16, '0')
        controller.submitCampusVerification("CHSI", name, reportCode, "", listOf(photo), CHSI_CLIENT_CONSENT, extract, device, ::onProofSubmitted)
    }
    val selectedMethod = method
    val showVerified = identity?.studentVerified == true && !updating && selectedMethod == null
    val scroll = key(selectedMethod, showVerified) { rememberScrollState() }
    Surface(Modifier.fillMaxSize(), color = AppColors.Canvas, contentColor = AppColors.TextPrimary) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onClick = onBack)
                Text("校园身份", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (sessionId != null && !showVerified) {
                    TextButton(onClick = controller::loadCampusIdentity, enabled = !busy && !identityState.identityLoading) { Text("刷新") }
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(scroll).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    sessionId == null -> MiuixCard(insideMargin = PaddingValues(18.dp)) {
                        Text("先登录应用账号", style = MaterialTheme.typography.titleMedium)
                        Text("认证结果与应用账号关联。本机课表和成绩仍可直接使用。", modifier = Modifier.padding(vertical = 12.dp))
                        Button(onClick = onLogin) { Text("登录 / 注册") }
                    }
                    showVerified && identity != null -> {
                        MiuixCard(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
                            Text(identity.schoolName, style = MaterialTheme.typography.titleLarge)
                            Text("已核验", color = AppColors.AccentInk, modifier = Modifier.padding(top = 6.dp))
                            identity.validUntil?.let {
                                Text("复核期限：${it.take(10)}", style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.TextSecondary, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                        TextButton(onClick = { updating = true }, enabled = !busy,
                            colors = ButtonDefaults.textButtonColors(contentColor = AppColors.AccentInk)) { Text("更新认证") }
                    }
                    else -> {
                        if (identityState.identityLoading || (identity == null && identityState.identityMessage == null)) {
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                        }
                        identityState.identityMessage?.let { message ->
                            Text(message, Modifier.fillMaxWidth().background(AppColors.ChipIdle, RoundedCornerShape(14.dp)).padding(14.dp),
                                color = AppColors.TextPrimary)
                        }
                        if (identity != null) {
                            val pending = identity.applications.any { it.status == "PENDING" }
                            if (selectedMethod == null) {
                                key(sessionId) {
                                    CampusMethodPicker(
                                        identity, busy, onSelect = { method = it },
                                        onWithdraw = { withdrawId = it }, onDelete = { showDelete = true },
                                        onShowStatus = { updating = false },
                                    )
                                }
                            } else {
                                MiuixCard(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(18.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(selectedMethod.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        if (selectedMethod == CampusMethod.EMAIL) {
                                            if (!identity.emailAvailable) {
                                                Text("校园邮箱暂不可用，请选择其他方式。", color = AppColors.TextSecondary)
                                            } else {
                                                CampusFormHint("校园邮箱仅用于绑定账号。")
                                                CampusTextField(email, { email = it.take(254) }, "学校邮箱", !busy, keyboardType = KeyboardType.Email)
                                                CampusFormHint(identity.campusEmailDomains.joinToString(prefix = "支持：") { "@$it" })
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    CampusTextField(code, { code = it.filter(Char::isDigit).take(6) }, "验证码", !busy,
                                                        modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number)
                                                    TextButton(onClick = {
                                                        val recipient = email.trim().lowercase()
                                                        controller.requestCampusEmailCode(recipient) { ok ->
                                                            if (ok) {
                                                                sentTo = recipient
                                                                countdownEnd = System.currentTimeMillis() + 60000
                                                            }
                                                        }
                                                    }, enabled = !busy && seconds == 0 && email.isNotBlank()) {
                                                        Text(if (seconds > 0) "${seconds}s" else "发送")
                                                    }
                                                }
                                                Button(onClick = { controller.bindCampusEmail(email, code) },
                                                    enabled = !busy && code.length == 6 && sentTo == email.trim().lowercase(),
                                                    modifier = Modifier.fillMaxWidth()) { Text("验证邮箱") }
                                            }
                                        } else {
                                            val chsi = selectedMethod == CampusMethod.CHSI
                                            val studentCard = selectedMethod == CampusMethod.STUDENT_CARD
                                            val chsiClient = chsi && identity.manualAvailable
                                            CampusFormHint(when {
                                                chsiClient && chsiFallback -> "截取包含学校、姓名、学籍状态和有效期的报告。"
                                                chsiClient -> "打开报告，确认内容后提交。"
                                                chsi -> "填写报告验证码，交给审核员核对。"
                                                else -> "请遮挡身份证号、银行卡号等无关信息。"
                                            })
                                            CampusTextField(name, { name = it.take(40) }, "证明上的姓名", !busy && !pending)
                                            if (chsi) {
                                                CampusTextField(reportCode, {
                                                    reportCode = it.filter(Char::isLetterOrDigit).take(16)
                                                    chsiFallback = false
                                                    chsiPhoto = null
                                                }, "在线验证码（12 或 16 位）", !busy && !pending)
                                                CampusFormLink("学信网报告申请说明") { openOfficial("https://www.chsi.com.cn/xlcx/rhsq.jsp") }
                                            } else {
                                                CampusPhotoField(if (studentCard) "正面照片" else "证明照片", photo, prepared,
                                                    !busy && !pending && identity.manualAvailable) { photo = it }
                                                if (!identity.manualAvailable) {
                                                    Text("照片审核暂不可用，请使用学信网报告。", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                            val validMaterial = if (chsi) campusReportCodePattern.matches(reportCode.trim())
                                                else prepared?.photo != null && identity.manualAvailable
                                            val valid = name.trim().length >= 2 && validMaterial && !busy && !pending
                                            if (chsiClient && chsiFallback) {
                                                CampusFormLink("在系统浏览器打开报告", enabled = valid) { openOfficial(chsiReportAddress(reportCode.trim())) }
                                                CampusPhotoField("报告截图", chsiPhoto, preparedChsi, !busy && !pending) { chsiPhoto = it }
                                                Button(onClick = { preparedChsi?.photo?.let { submitChsi(it.jpeg) } },
                                                    enabled = valid && preparedChsi?.photo != null,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) { Text(if (busy) "正在提交…" else "提交截图") }
                                                TextButton(onClick = { chsiFallback = false; chsiPhoto = null }, enabled = !busy) { Text("返回在线核验") }
                                            } else {
                                                Button(onClick = {
                                                    focusManager.clearFocus()
                                                    consentForScreenshot = false
                                                    showConsent = true
                                                }, enabled = valid, modifier = Modifier.fillMaxWidth()) {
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
                                            if (chsi) browserError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                        }
                                    }
                                }
                                TextButton(onClick = {
                                    focusManager.clearFocus()
                                    updating = identity.studentVerified
                                    method = null
                                }, enabled = !busy) { Text("换一种方式") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showConsent && identity != null && selectedMethod != null) {
        val chsi = selectedMethod == CampusMethod.CHSI
        val chsiClient = chsi && identity.manualAvailable
        val photos = if (chsi) emptyList() else listOfNotNull(prepared?.photo?.jpeg)
        val proof = when (selectedMethod) {
            CampusMethod.CHSI -> if (chsiClient) "学信网在线验证码、报告截图及读取的报告字段" else "学信网在线验证码"
            CampusMethod.STUDENT_CARD -> "学生证或校园卡照片"
            else -> "学生证、电子校园卡或在读证明照片"
        }
        val materialDays = if (selectedMethod == CampusMethod.STUDENT_CARD || chsiClient) 30 else 7
        OriginAlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("校园身份核验 · 敏感个人信息处理同意") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("我们将收集学校（${identity.schoolName}）、证明上的姓名、$proof。")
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
                            controller.submitCampusVerification(selectedMethod.name, name, reportCode, "", photos, campusConsentVersion, onDone = ::onProofSubmitted)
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
                    identityState.identityMessage?.takeIf { captureSubmissionStarted && !busy }?.let {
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
                    controller.deleteCampusVerification { ok -> if (ok) clearDraft() }
                }
            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )
    if (withdrawId != null) OriginAlertDialog(onDismissRequest = { withdrawId = null }, title = { Text("撤回申请？") }, text = { Text("原始材料将移除。你可以重新补充材料后提交。") }, confirmButton = { TextButton(onClick = { closeWith { withdrawId?.let(controller::withdrawCampusVerification); withdrawId = null } }) { Text("撤回") } }, dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } })
}

private const val campusConsentVersion = "2026-12-04"
private val campusReportCodePattern = Regex("""\d{12}|[AX][A-Za-z0-9]{15}""")

private enum class CampusMethod(val label: String) {
    CHSI("学信网报告"),
    EMAIL("校园邮箱"),
    STUDENT_CARD("学生证/校园卡照片"),
    MANUAL("人工认证"),
}

@Composable
private fun CampusMethodPicker(
    identity: CampusIdentityDto,
    busy: Boolean,
    onSelect: (CampusMethod) -> Unit,
    onWithdraw: (String) -> Unit,
    onDelete: () -> Unit,
    onShowStatus: () -> Unit,
) {
    var showRecords by rememberSaveable { mutableStateOf(false) }
    Text("用哪种方式认证？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    CampusMethod.entries.forEach { option ->
        val description = when (option) {
            CampusMethod.CHSI -> if (identity.manualAvailable) "最快，1 分钟提交" else "填写在线验证码，等待人工审核"
            CampusMethod.EMAIL -> "仅绑定账号，收到验证码即可完成"
            CampusMethod.STUDENT_CARD -> "上传证件正面，等待人工审核"
            CampusMethod.MANUAL -> "上传证件或在读证明，等待审核"
        }
        Surface(
            onClick = { onSelect(option) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = AppColors.Surface,
            contentColor = AppColors.TextPrimary,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(option.label, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
            }
        }
    }

    if (identity.applications.any { it.status == "PENDING" }) Text("校园身份审核中", color = AppColors.TextSecondary)
    TextButton(onClick = { showRecords = !showRecords }) {
        Text(if (showRecords) "收起申请记录与管理" else "申请记录与管理")
    }
    if (showRecords) {
        identity.applications.forEach { application ->
            MiuixCard(insideMargin = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(campusMethodLabel(application.method), modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    Text(application.statusLabel(), color = AppColors.AccentInk, style = MaterialTheme.typography.bodySmall)
                }
                Text("${application.schoolName} · ${application.createdAt.take(10)}", style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary, modifier = Modifier.padding(top = 8.dp))
                application.decision?.let { Text(it, modifier = Modifier.padding(top = 8.dp)) }
                if (application.status == "PENDING") {
                    TextButton(onClick = { onWithdraw(application.id) }, enabled = !busy) { Text("撤回申请") }
                }
            }
        }
        TextButton(onClick = onDelete, enabled = !busy) {
            Text("删除我的认证记录", color = MaterialTheme.colorScheme.error)
        }
    }
    if (identity.studentVerified) {
        TextButton(onClick = onShowStatus) { Text("返回认证状态") }
    }
}

@Composable
private fun CampusTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = AppColors.ChipIdle,
            unfocusedContainerColor = AppColors.ChipIdle,
            disabledContainerColor = AppColors.ChipIdle,
            focusedIndicatorColor = AppColors.Accent,
            cursorColor = AppColors.Accent,
        ),
    )
}

@Composable
private fun CampusFormHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
}

@Composable
private fun CampusFormLink(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 0.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = AppColors.AccentInk),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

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
    FilledTonalButton(onClick = { picker.launch("image/*") }, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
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
