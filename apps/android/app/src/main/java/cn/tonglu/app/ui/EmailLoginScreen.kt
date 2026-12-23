package cn.tonglu.app.ui

import cn.tonglu.app.ui.components.AppTextField
import cn.tonglu.app.ui.components.EmailAssistRow
import cn.tonglu.app.ui.glass.GlassTopBar
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.profile.PasswordResetDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 提交给 ViewModel 的表单快照。
 *
 * 为什么用 data class 而不是继续堆位置参数：原来 `onSubmit` 已经有 6 个 `String`/`Boolean`，
 * 再加一个用户名就是 7 个 —— 位置传参一旦错位（把昵称传进用户名的位置）**编译器不会报错**，
 * 只会静默地把数据写错地方。这项目已经因为「位置解构」翻过车，这里直接消灭它。
 */
internal data class EmailAuthInput(
    val identifier: String,
    val password: String,
    val displayName: String,
    val register: Boolean,
    val acceptedTerms: Boolean,
    val emailCode: String,
    val newUsername: String,
)

@Composable
internal fun EmailLoginScreen(
    state: AppUiState,
    onSubmit: (EmailAuthInput) -> Unit,
    onCheckUsername: suspend (String) -> UsernameAvailableDto,
    onPreview: () -> Unit,
    onCaptcha: suspend () -> CaptchaDto,
    onSlider: suspend () -> CaptchaDto = onCaptcha,
    onSendCode: suspend (String, String, String) -> EmailCodeResponse,
    onSendResetCode: suspend (String, String, String) -> ResetCodeResponse,
    onResetPassword: suspend (String, String, String) -> Unit,
    /**
     * 按返回键：退回主界面。**刻意没有默认值** ——
     * 注册了 `BackHandler` 却回调成空实现会把返回键变成「点了没反应」，比退桌面更糟（人会被困住）。
     * 每个调用方都必须明确说清楚返回去哪里。
     */
    onBack: () -> Unit,
) {
    var register by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var newUsername by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    var puzzleNotice by remember { mutableStateOf<String?>(null) }
    var delivery by remember { mutableStateOf<DeliveryNotice?>(null) }
    var deadline by remember { mutableLongStateOf(0L) }
    var captcha by remember { mutableStateOf<CaptchaDto?>(null) }
    var loadingCaptcha by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var waitUntil by rememberSaveable { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var message by remember { mutableStateOf<String?>(null) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showNickname by rememberSaveable { mutableStateOf(false) }
    var errorDismissed by remember(state.error) { mutableStateOf(false) }
    var showReset by rememberSaveable { mutableStateOf(false) }
    var resetOrigin by remember { mutableStateOf<ContainerOrigin?>(null) }
    val forgotSource = rememberLaunchSource("forgot-password", 16.dp, AppColors.SurfaceOpaque)
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scroll = rememberScrollState()
    fun edited() { message = null; errorDismissed = true }
    fun back() { focus.clearFocus(); if (register) register = false else onBack() }
    fun switchMode() {
        focus.clearFocus()
        register = !register
        edited()
        password = ""
        passwordVisible = false
        code = ""
    }
    fun refreshPuzzle(expired: Boolean = false) {
        captcha = null
        position = 0
        puzzleNotice = if (expired) "拼图已刷新，请重新拖动滑块" else null
        generation++
    }
    LaunchedEffect(register) {
        scroll.scrollTo(0)
        if (!register) {
            captcha = null
            position = 0
            puzzleNotice = null
        }
    }
    LaunchedEffect(register, generation) {
        if (!register) return@LaunchedEffect
        loadingCaptcha = true
        try {
            val started = android.os.SystemClock.elapsedRealtime()
            val next = onSlider()
            deadline = started + next.expiresInSeconds * 1000L
            check(deadline > android.os.SystemClock.elapsedRealtime() && !next.piece.isNullOrBlank())
            captcha = next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            captcha = null
        } finally {
            loadingCaptcha = false
        }
    }
    var foreground by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        foreground = true
        onPauseOrDispose { foreground = false }
    }
    LaunchedEffect(register, captcha, sending, foreground) {
        if (!foreground || !register || captcha == null || sending) return@LaunchedEffect
        delay((deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        refreshPuzzle(expired = true)
    }
    LaunchedEffect(waitUntil) { while (System.currentTimeMillis() < waitUntil) { now = System.currentTimeMillis(); delay(1000) }; now = System.currentTimeMillis() }
    val seconds = ((waitUntil - now + 999) / 1000).coerceAtLeast(0)

    // 🔴 返回键必须「退回上一屏」，不能让系统把整个 App 退到桌面（BUGS S57）。
    //
    // 为什么默认行为是错的：这一屏不是 Navigation 的目的地，而是 `TongluApp` 在
    // `session == null && !previewMode` 时 early return 出来的**整棵树** ——
    // 主界面（底栏 / 我的页）那时一个 composable 都没组合，系统返回栈里没有东西可弹，
    // BACK 于是直接 finish 掉 MainActivity。而到这屏只有一条路（主界面 →「注册或登录」），
    // 所以 BACK 的语义就是「回到主界面」，由 `onBack` 补齐。
    //
    // 分两级：表单停在「注册」态时先退回「登录」态，再按一次才回主界面 ——
    // 注册表单只是同一屏里的一个开关、不是独立页面，一次返回全走掉会让人以为填的东西丢了。
    //
    // ⚠️ 放在状态声明**之后**：Kotlin 里 `@Composable fun` 的函数体是按书写顺序解析的，
    // 写在 `var register` 前面会直接 Unresolved reference（本次构建就撞到了）。
    BackHandler { back() }

    // —— 用户名的本地即时校验 + 防抖联网查重 ——
    //
    // 分两段的意义：
    //  ① 本地纯规则（长度/字符集/保留字）**立刻**出结论，不发请求 —— 用户敲错字马上能看到；
    //  ② 只有格式合法时才去查「是否被占用」，而且要等用户停手 450ms。
    //     这个口后端额度是 20 次/分，每字符一次会瞬间打爆，用户看到的会是
    //     「服务暂时不可用」——而他只是在取名字。
    val localCode = remember(newUsername) { UsernamePolicy.checkFormat(newUsername) }
    var usernameTip by remember { mutableStateOf<String?>(null) }
    var usernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var checkingUsername by remember { mutableStateOf(false) }
    LaunchedEffect(register, newUsername) {
        usernameAvailable = null
        checkingUsername = false
        if (!register || newUsername.isBlank()) { usernameTip = null; return@LaunchedEffect }
        if (localCode != UsernamePolicy.CODE_OK) {
            usernameTip = UsernamePolicy.messageFor(localCode)
            return@LaunchedEffect
        }
        usernameTip = null
        checkingUsername = true
        try {
            delay(450) // 等待也算检查中，避免提交上一输入的查重结论。
            val r = onCheckUsername(newUsername)
            usernameAvailable = r.available
            usernameTip = r.message
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 网络未知与已占用分开；最终由注册接口校验，不让离线查重卡死表单。
            usernameTip = "暂时无法检查用户名，提交时会再次验证"
        } finally { checkingUsername = false }
    }

    val canSubmit = !state.busy && !sending && email.isNotBlank() && password.length >= 8 &&
        (!register || (agreed && code.length == 6 && (name.isBlank() || name.trim().length >= 2) &&
            localCode == UsernamePolicy.CODE_OK && !checkingUsername && usernameAvailable != false))
    fun submit() {
        if (!canSubmit) return
        message = null
        errorDismissed = false
        focus.clearFocus()
        keyboard?.hide()
        onSubmit(EmailAuthInput(
            identifier = email, password = password, displayName = name.trim(),
            register = register, acceptedTerms = agreed, emailCode = code,
            newUsername = newUsername.trim(),
        ))
    }

    val dark = AppTheme.darkState
    val green = AppPalette.WeChat.colors(dark).accent
    val fieldFill = if (dark) AppColors.ChipIdle else AppColors.SurfaceOpaque
    val linkColors = ButtonDefaults.textButtonColors(contentColor = AppColors.AccentInk)
    BoxWithConstraints(
        Modifier.fillMaxSize().loginBackdrop(green, dark).safeDrawingPadding().imePadding(),
    ) {
        val wide = maxWidth >= 600.dp
        val viewportHeight = maxHeight
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = viewportHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GlassTopBar(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                containerColor = Color.Transparent,
            ) {
                BackButton(onClick = { back() }, enabled = !state.busy && !sending, contentDescription = if (register) "返回登录" else "返回")
                TextButton(onClick = onPreview, enabled = !state.busy && !sending, colors = linkColors) { Text("暂不登录") }
            }
            if (wide) Spacer(Modifier.weight(1f))
            LoginPanels(wide) { cardModifier ->
                val shape = RoundedCornerShape(24.dp)
                val shadow = green.copy(alpha = .24f)
                Surface(
                    modifier = cardModifier.testTag("EmailLoginCard")
                        .shadow(10.dp, shape, clip = false, ambientColor = shadow, spotColor = shadow),
                    shape = shape, color = AppColors.SurfaceOpaque.copy(alpha = .72f),
                    contentColor = AppColors.TextPrimary,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (dark) .14f else 1f)),
                ) {
                    Column(
                        Modifier.padding(horizontal = if (wide) 22.dp else 18.dp).padding(top = 22.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            if (register) "创建账号" else "欢迎回来",
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        )
                        if (register) Text(
                            "普通邮箱即可，校园认证可稍后完成",
                            style = MaterialTheme.typography.bodyMedium, color = AppColors.TextSecondary,
                        )
                        AppTextField(
                            email, { email = it.trim(); edited() },
                            fill = fieldFill,
                            label = { Text(if (register) "邮箱" else "账号") },
                            placeholder = { Text(if (register) "输入常用邮箱" else "用户名 / 邮箱 / ID") },
                            singleLine = true, enabled = !state.busy && !sending,
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
                                keyboardType = if (register) KeyboardType.Email else KeyboardType.Text,
                                imeAction = ImeAction.Next,
                            ),
                            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                        )
                        EmailAssistRow(email, enabled = !state.busy && !sending, emailOnly = register) { email = it; edited() }
                        if (register) {
                            AppTextField(
                                newUsername, { newUsername = it.take(UsernamePolicy.MAX); edited() },
                                fill = fieldFill,
                                label = { Text("用户名") },
                                placeholder = { Text("${UsernamePolicy.MIN}–${UsernamePolicy.MAX} 位字母、数字或下划线") },
                                singleLine = true, enabled = !state.busy && !sending,
                                isError = localCode != UsernamePolicy.CODE_OK && newUsername.isNotBlank() || usernameAvailable == false,
                                supportingText = {
                                    Text(if (checkingUsername) "正在检查用户名…" else usernameTip ?: "以后可用它登录")
                                },
                                trailingIcon = if (usernameAvailable == true) {
                                    { Icon(Icons.Outlined.Check, "用户名可用", tint = AppColors.TextSecondary) }
                                } else null,
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AppTextField(
                            password, { password = it; edited() },
                            fill = fieldFill,
                            label = { Text(if (register) "密码（至少 8 位）" else "密码") },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        if (passwordVisible) "隐藏密码" else "显示密码")
                                }
                            },
                            singleLine = true, enabled = !state.busy && !sending,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = if (register) ImeAction.Next else ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) },
                                onDone = { submit() },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (register) {
                            TextButton(onClick = {
                                if (showNickname) name = ""
                                showNickname = !showNickname
                                edited()
                            }, enabled = !state.busy && !sending) {
                                Text(if (showNickname) "不设置昵称" else "设置昵称（选填）")
                            }
                            if (showNickname) AppTextField(
                                name, { name = it.take(24); edited() }, label = { Text("昵称（2–24 字）") },
                                fill = fieldFill,
                                singleLine = true, enabled = !state.busy && !sending,
                                isError = name.isNotBlank() && name.trim().length < 2,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text("验证邮箱", style = MaterialTheme.typography.titleSmall)
                            RegistrationPuzzle(
                                challenge = captcha, loading = loadingCaptcha, notice = puzzleNotice,
                                enabled = !state.busy && !sending, position = position,
                                onChange = { position = it; puzzleNotice = null; edited() },
                                onRefresh = { refreshPuzzle() },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppTextField(
                                    code, { code = it.filter(Char::isDigit).take(6); edited() }, label = { Text("邮箱验证码") },
                                    fill = fieldFill,
                                    singleLine = true, enabled = !state.busy && !sending,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { submit() }),
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    enabled = !state.busy && !sending && seconds == 0L && email.contains('@') && position > 0 && captcha != null,
                                    onClick = {
                                        val challenge = captcha ?: return@TextButton
                                        if (android.os.SystemClock.elapsedRealtime() >= deadline) {
                                            refreshPuzzle(expired = true)
                                            return@TextButton
                                        }
                                        val answer = position.toString()
                                        sending = true
                                        focus.clearFocus()
                                        keyboard?.hide()
                                        scope.launch {
                                            try {
                                                val result = onSendCode(email, challenge.id, answer)
                                                delivery = if (result.sent) {
                                                    waitUntil = System.currentTimeMillis() + 60_000
                                                    DeliveryNotice(true, "请查收 $email 的验证码邮件，也可以看看垃圾邮件。")
                                                } else DeliveryNotice(false, "邮件未能发送，请稍后重试。")
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                val detail = if (e is retrofit2.HttpException) {
                                                    runCatching { org.json.JSONObject(e.response()?.errorBody()?.string().orEmpty()).optString("message") }
                                                        .getOrNull()?.takeIf { it.isNotBlank() } ?: "发送失败，请稍后重试"
                                                } else "无法连接服务器，请检查网络"
                                                delivery = DeliveryNotice(false, detail)
                                            } finally {
                                                sending = false
                                                refreshPuzzle()
                                            }
                                        }
                                    },
                                ) { Text(if (sending) "发送中…" else if (seconds > 0) "${seconds}s 后重发" else "获取验证码") }
                            }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .toggleable(agreed, enabled = !state.busy && !sending, role = Role.Checkbox) { agreed = it; edited() }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(agreed, onCheckedChange = null)
                                Text("我已阅读并同意用户协议与隐私政策", style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(start = 8.dp))
                            }
                            LegalDocumentLinks()
                        }
                        val serverError = state.error?.takeUnless { errorDismissed }
                        (serverError ?: message)?.let {
                            Text(it, color = if (serverError != null) MaterialTheme.colorScheme.error else AppColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        Button(
                            onClick = { submit() }, enabled = canSubmit,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Accent, contentColor = AppColors.OnAccent,
                                disabledContainerColor = AppColors.Accent.copy(alpha = .76f),
                                disabledContentColor = AppColors.OnAccent,
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            if (state.busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (state.busy) "正在处理…" else if (register) "注册并登录" else "登录",
                                style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (register) Arrangement.Center else Arrangement.SpaceBetween,
                        ) {
                            if (!register) TextButton(
                                enabled = !state.busy,
                                colors = linkColors,
                                onClick = {
                                    focus.clearFocus()
                                    keyboard?.hide()
                                    resetOrigin = forgotSource.capture()
                                    showReset = true
                                },
                                modifier = Modifier.launchOrigin(forgotSource),
                            ) { Text("忘记密码") }
                            TextButton(onClick = { switchMode() }, enabled = !state.busy && !sending, colors = linkColors) {
                                Text(if (register) "已有账号？登录" else "注册")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (!register) LegalDocumentLinks(Modifier.padding(top = 8.dp, bottom = 16.dp))
        }
    }
    delivery?.let { result ->
        AlertDialog(
            onDismissRequest = { delivery = null },
            title = { Text(if (result.sent) "验证码已发送" else "验证码发送失败") },
            text = { Text(result.detail) },
            confirmButton = { TextButton(onClick = { delivery = null }) { Text("知道了") } },
        )
    }
    if (showReset) PasswordResetDialog(
        initialEmail = email.takeIf { '@' in it }.orEmpty(),
        origin = resetOrigin,
        onCaptcha = onCaptcha,
        onSendCode = onSendResetCode,
        onReset = onResetPassword,
        onSuccess = { account ->
            email = account
            password = ""
            passwordVisible = false
            edited()
            message = "密码已重置，请使用新密码登录"
        },
        onClose = { showReset = false; resetOrigin = null },
    )
}

private fun Modifier.loginBackdrop(green: Color, dark: Boolean): Modifier {
    val canvas = AppColors.CanvasOpaque
    val gradient = Brush.linearGradient(
        if (dark) listOf(green.copy(alpha = .13f).compositeOver(canvas), canvas)
        else listOf(Color(0xFFDDF5E6), Color(0xFFF7F4EC)),
    )
    return drawBehind {
        drawRect(gradient)
        val radius = (size.minDimension * .24f).coerceAtMost(168.dp.toPx())
        drawCircle(green.copy(alpha = .09f), radius, Offset(radius * .48f, radius * .32f))
        drawCircle(green.copy(alpha = .07f), radius * .8f, Offset(size.width - radius * .45f, size.height - radius * .22f))
    }
}

@Composable
private fun LoginPanels(wide: Boolean, card: @Composable (Modifier) -> Unit) {
    if (wide) {
        Row(
            Modifier.widthIn(max = 960.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(.44f).padding(start = 16.dp)) {
                LoginIcon(Modifier.size(84.dp))
                Spacer(Modifier.height(20.dp))
                LoginName(wide = true)
            }
            card(Modifier.weight(.56f))
        }
    } else {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LoginIcon(Modifier.size(56.dp))
                LoginName(wide = false)
            }
            card(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LoginIcon(modifier: Modifier) {
    val icon = R.drawable.ic_launcher_portrait
    Image(painterResource(icon), contentDescription = null, modifier = modifier.testTag("LoginIcon:$icon"))
}

@Composable
private fun LoginName(wide: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 2.dp)) {
        Text(
            AppBrand.CHINESE_NAME, color = AppColors.TextPrimary, fontWeight = FontWeight.Bold,
            fontSize = if (wide) 32.sp else 22.sp, lineHeight = if (wide) 40.sp else 28.sp,
        )
        Text(
            AppBrand.LOGIN_SLOGAN, color = AppColors.TextSecondary,
            style = if (wide) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
        )
    }
}

/**
 * 老用户登录后的**改名引导**（用户名还是自动派生时出现）。
 *
 * 三条刻意的设计：
 * - **不阻塞**：弹窗出现时人已经进主界面了，关掉它照样能用；
 * - 可以「保留当前用户名」：明确放弃后服务端记一笔，之后不再打扰 ——
 *   否则每次登录都弹，而用户可能真的不想改名；
 * - 原 ID 仍然能登录，所以文案里要说清楚，别让用户以为改了就登不回来了。
 */
@Composable
internal fun UsernamePromptDialog(
    state: UsernamePromptState,
    onCheck: (String) -> Unit,
    onSubmit: (String, (() -> Unit) -> Unit) -> Unit,
    onKeep: () -> Unit,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(state.suggested) }
    OriginAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("给自己起个用户名") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "你现在用的 @${state.legacy ?: "?"} 是注册时自动生成的，不太好记。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                AppTextField(
                    input,
                    { input = it.take(UsernamePolicy.MAX); onCheck(it) },
                    label = { Text("用户名") },
                    singleLine = true,
                    isError = state.error != null,
                    supportingText = {
                        Text(
                            state.error ?: if (state.checking) "检查中…"
                            else if (state.available == true) UsernamePolicy.MSG_OK else "只能用字母、数字和下划线",
                            color = when {
                                state.error != null -> MaterialTheme.colorScheme.error
                                state.available == true -> AppColors.Accent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "改完之后原来的 @${state.legacy ?: "?"} 仍然可以登录，不会失效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.busy && state.available == true,
                onClick = { onSubmit(input, this::closeWith) },
            ) { Text(if (state.busy) "保存中…" else "就用这个") }
        },
        dismissButton = {
            TextButton(onClick = { closeWith(onKeep) }) { Text("保留当前用户名") }
        },
    )
}

private data class DeliveryNotice(val sent: Boolean, val detail: String)

private fun decodePuzzle(data: String?): androidx.compose.ui.graphics.ImageBitmap? {
    if (data == null) return null
    return try {
        val bytes = Base64.decode(data.substringAfter(','), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: IllegalArgumentException) {
        null // 调用方显示加载失败并提供重试
    }
}

@Composable
private fun RegistrationPuzzle(
    challenge: CaptchaDto?, loading: Boolean, notice: String?, enabled: Boolean,
    position: Int, onChange: (Int) -> Unit, onRefresh: () -> Unit,
) {
    val board = remember(challenge) { decodePuzzle(challenge?.image) }
    val piece = remember(challenge) { decodePuzzle(challenge?.piece) }
    if (loading) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        return
    }
    if (board == null || piece == null) {
        TextButton(enabled = enabled, onClick = onRefresh) { Text("拼图加载失败，点击重试") }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(notice ?: "拖动滑块，将拼图对准缺口", modifier = Modifier.weight(1f)
            .semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        TextButton(enabled = enabled, onClick = onRefresh) { Text("换一张") }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(320f / 120f).clip(RoundedCornerShape(12.dp))) {
        val widthPx = constraints.maxWidth
        Image(board, "拼图背景", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Image(piece, null, Modifier.offset { IntOffset((widthPx * position / 320f).roundToInt(), 0) }
            .fillMaxWidth(52f / 320f).fillMaxHeight(), contentScale = ContentScale.FillBounds)
    }
    Slider(
        value = position.toFloat(), onValueChange = { onChange(it.roundToInt()) },
        valueRange = 0f..268f, enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "拼图滑块" },
    )
}
