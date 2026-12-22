package cn.tonglu.app.ui

import cn.tonglu.app.ui.components.AppTextField
import cn.tonglu.app.data.ai.WordAiThreads
import cn.tonglu.app.data.ai.AiTurn
import cn.tonglu.app.data.ai.AiChat
import cn.tonglu.app.data.ai.AiAccountPresets
import cn.tonglu.app.data.ai.AiAccountException
import cn.tonglu.app.data.ai.AiAccountConfig
import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.data.ai.AssistantPersona
import cn.tonglu.app.data.english.*
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.launch

/**
 * 单词 AI 讲解的界面层：一个单词一轮对话，最多问 5 条。
 *
 * 两条硬约束：
 * - 没配密钥时不发请求，直接引导去「AI 设置」（避免点了没反应）。
 * - 失败要把厂商的原因说出来（密钥错 / 余额不足 / 地址错），不能只说「请求失败」。
 */
@Composable
internal fun EnglishAiDialog(
    owner: String,
    word: EnglishWord,
    config: AiAccountConfig,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var history by remember(owner, word.id) { mutableStateOf(WordAiThreads.history(owner, word.id)) }
    var asked by remember(owner, word.id) { mutableIntStateOf(WordAiThreads.asked(owner, word.id)) }
    var input by remember(owner, word.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    /**
     * 上一次**失败**的问题（与 `AiScopeDialog` 同一条 FINDINGS #7）。
     *
     * 失败那一条并不进 history（append 只发生在拿到回答之后），所以重试**不能**
     * 从 history 里找 —— 那样拿到的是上一条，点了「重试」却在答另一个问题。
     */
    var retryable by remember(owner, word.id) { mutableStateOf<String?>(null) }
    /** 在飞的那一条请求。「重新开始」要能把它掐掉（FINDINGS #8）。 */
    var job by remember(owner, word.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    /**
     * 会话代号，每次「重新开始」+1（FINDINGS #8）。
     *
     * 光 cancel 还不够保险：请求可能卡在 cancel 不到的地方（读流 / 重试退避）。
     * 回来时代号对不上就说明会话已经换过了，这条答案直接作废 ——
     * 宁可丢一次回答，也不能「清空了却又冒出一条」。
     */
    var generation by remember(owner, word.id) { mutableIntStateOf(0) }
    val listState = rememberScrollState()
    val left = (AiChat.MAX_USER_TURNS - asked).coerceAtLeast(0)

    fun dismiss() { OverlayDismissGuard.arm(); onDismiss() }
    fun send(question: String) {
        val text = question.trim()
        if (text.isBlank() || busy || left <= 0) return
        if (!config.ready()) { error = "还没有配置 API"; return }
        input = ""
        error = null
        busy = true
        val mine = generation
        job = scope.launch {
            try {
                val turns = buildList {
                    add(AiChat.systemTurn())
                    add(AiChat.contextTurn(word))
                    addAll(history)
                    add(AiTurn("user", text))
                }
                val answer = AiChat.chat(config, turns)
                // 会话已被「重新开始」清过：这趟答案不许再落回来（FINDINGS #8）
                if (mine != generation) return@launch
                WordAiThreads.append(owner, word.id, AiTurn("user", text))
                WordAiThreads.append(owner, word.id, AiTurn("assistant", answer))
                history = WordAiThreads.history(owner, word.id)
                asked = WordAiThreads.asked(owner, word.id)
                retryable = null
            } catch (cause: AiAccountException) {
                if (mine == generation) { error = cause.message; retryable = text }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (cause: Exception) {
                android.util.Log.e("AiChat", "chat failed", cause)
                if (mine == generation) {
                    error = "请求失败：${cause.message ?: cause::class.java.simpleName}"
                    retryable = text
                }
            } finally { if (mine == generation) busy = false }
        }
    }
    LaunchedEffect(history.size) { if (history.isNotEmpty()) listState.animateScrollTo(listState.maxValue) }
    // 弹层自识别左边缘拖动（Dialog 收不到系统进度，见 AiScopePanel 里的同一段说明）。
    val motion = rememberOverlayMotion(
        onClose = { dismiss() },
        predictive = OverlayMotion.enabledState,
        selfDrag = true,
    )
    Dialog(onDismissRequest = { motion.requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().overlayMotion(motion, fade = false), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
                    BackButton(onClick = { motion.requestClose() })
                    Text(word.english, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        // 顺序要紧：先把在飞的那条掐掉、会话代号 +1，**再**清历史
                        // （FINDINGS #8）。只清历史的话请求回来照样 append，
                        // 用户看到的是「清空了却又冒出一条」。
                        job?.cancel(); job = null; busy = false
                        generation++
                        WordAiThreads.reset(owner, word.id); history = emptyList(); asked = 0
                        error = null; retryable = null
                    }) { Text("重新开始") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, "AI 设置", modifier = Modifier.size(18.dp)) }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(listState).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("问 AI：${word.english} · ${word.chinese}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // 每次提问都写明用的是哪家、哪个模型（需求：不能让用户猜钱花在哪）
                    if (config.ready()) Text("本次使用：${AiAccountPresets.find(config.presetId).name} · ${config.model}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (history.isEmpty() && !busy) {
                        Text("点下面的问题直接问，也可以自己输入。同一个单词最多问 ${AiChat.MAX_USER_TURNS} 条。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiChat.quickQuestions.forEach { question ->
                                EnglishChip(selected = false, onClick = { send(question) }, label = { Text(question) })
                            }
                        }
                    }
                    history.forEach { turn -> AiBubble(turn) }
                    if (busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("${AssistantPersona.NAME}正在回答…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    error?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!config.ready()) TextButton(onClick = onOpenSettings) { Text("去设置") }
                            // 失败那一条没进 history，所以重试发 retryable，不是 history 里最后一条
                            else retryable?.let { failed ->
                                TextButton(onClick = { error = null; send(failed) }) { Text("重试") }
                            }
                        }
                    }
                    if (left <= 0) Text("这一轮 ${AiChat.MAX_USER_TURNS} 条已经用完，点右上角「重新开始」可以再问。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                if (!config.ready()) {
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("填了自己的 API 才能用 AI 讲解（密钥只存本机）", Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = onOpenSettings) { Text("去设置") }
                        }
                    }
                } else Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppTextField(input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                        placeholder = { Text(if (left > 0) "还能问 $left 条" else "本轮已用完") },
                        enabled = !busy && left > 0, maxLines = 3,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, keyboardType = KeyboardType.Text),
                        keyboardActions = KeyboardActions(onSend = { send(input) }))
                    IconButton(onClick = { send(input) }, enabled = input.isNotBlank() && !busy && left > 0) {
                        Icon(Icons.AutoMirrored.Outlined.Send, "发送")
                    }
                }
            }
        }
    }
}

@Composable
private fun AiBubble(turn: AiTurn) {
    val mine = turn.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Surface(shape = MaterialTheme.shapes.large, color = if (mine) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth(0.92f)) {
            Column(Modifier.padding(14.dp)) {
                Text(if (mine) "我问" else AssistantPersona.NAME, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(turn.content, lineHeight = 22.sp)
            }
        }
    }
}
