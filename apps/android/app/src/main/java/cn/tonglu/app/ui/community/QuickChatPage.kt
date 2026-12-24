package cn.tonglu.app.ui.community

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.glass.appSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun Context.quickChatVisits() = getSharedPreferences("quick_chat_visits", Context.MODE_PRIVATE)
internal val LocalSession.quickChatOwner get() = userId.ifBlank { "username:$username" }

internal suspend fun AppViewModel.loadQuickChat(sessionId: String): QuickChatFeed =
    communityAuthorized(sessionId) { quickChat(it, limit = 50) }

// 本地计时独立于网络，刷新挂起也能准时移除消息。
@Composable
internal fun quickChatNow(feed: QuickChatFeed?, active: Boolean, showHours: Boolean = false): Long {
    val now by produceState(System.currentTimeMillis(), feed, active) {
        if (!active) return@produceState
        while (true) {
            value = System.currentTimeMillis()
            val next = feed?.items.orEmpty().map { it.expiresAt - value }.filter { it > 0 }.minOfOrNull {
                if (showHours && it >= 3_600_000) it % 3_600_000 + 1 else it
            } ?: break
            delay(next)
        }
    }
    return now
}

@Composable
internal fun QuickChatPage(
    session: LocalSession, schoolId: String, visible: Boolean, onBack: () -> Unit,
    load: suspend (String) -> QuickChatFeed, publish: suspend (String) -> QuickChatReceipt,
) {
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = visible && lifecycle == Lifecycle.State.RESUMED
    var feed by remember { mutableStateOf<QuickChatFeed?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    // 每次读到新内容都算看过，停留期间收到的消息退出后不再计入「条新」。
    LaunchedEffect(session.quickChatOwner, feed) {
        context.quickChatVisits().edit().putLong(session.quickChatOwner, System.currentTimeMillis()).apply()
    }
    LaunchedEffect(session.sessionId, schoolId, active, refresh) {
        if (!active) return@LaunchedEffect
        while (true) {
            communityResult { load(session.sessionId) }
                .onSuccess { page ->
                    feed = page.takeIf { it.schoolId == schoolId }
                    loadError = if (feed == null) "学校已变更，请刷新社区" else null
                }
                .onFailure { loadError = communityErrorMessage(it, "快聊刷新失败") }
            delay(5_000)
        }
    }
    QuickChatContent(feed, loadError, quickChatNow(feed, active, showHours = true), onBack, { refresh++ }, publish)
}

@Composable
internal fun QuickChatContent(
    feed: QuickChatFeed?, loadError: String?, now: Long, onBack: () -> Unit, onRefresh: () -> Unit,
    publish: suspend (String) -> QuickChatReceipt,
) {
    Column(Modifier.fillMaxSize().background(AppColors.Canvas)) {
        CommunityPageHeader("# 校园快聊", onBack)
        Text("今日活跃 ${feed?.activeToday ?: "—"} 人 · 消息 24 小时后消失",
            Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp),
            color = AppColors.TextSecondary, fontSize = 12.sp)
        if (loadError != null) CommunityStatus(error = loadError, onNext = onRefresh)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val messages = feed?.items.orEmpty().filter { it.expiresAt > now }
            when {
                feed == null -> if (loadError == null) CommunityStatus(busy = true)
                messages.isEmpty() -> CommunityStatus(empty = "还没有人说话，来说第一句吧")
                else -> QuickChatMessages(messages, now)
            }
        }
        QuickChatInput(feed != null, onRefresh, publish)
    }
}

@Composable
private fun QuickChatMessages(messages: List<QuickChatItem>, now: Long) {
    val list = rememberLazyListState()
    // 接口最新在前，反向布局让 0 对应底部。更新前已在底部才跟随，否则让稳定 key 保住阅读位置。
    val latest = messages.first()
    val follow = remember(latest) { !list.canScrollBackward }
    LaunchedEffect(latest) {
        if (follow) list.requestScrollToItem(0)
    }
    LazyColumn(
        Modifier.fillMaxSize(), state = list, reverseLayout = true,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        itemsIndexed(messages, key = { index, item -> item.id ?: index }) { _, item ->
            val mine = item.mine
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp,
                if (mine) Alignment.End else Alignment.Start)) {
                if (!mine) UserAvatar(item.displayName, item.avatarUrl, Modifier.size(32.dp))
                Column(Modifier.fillMaxWidth(.75f), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Text("${if (mine) "我" else item.displayName} · ${quickChatExpiry(item.expiresAt - now)}",
                        color = AppColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    val bubble = if (mine) Modifier.background(AppColors.Accent, AppSurfaceShape) else Modifier.appSurface()
                    Text(item.body, bubble.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = if (mine) AppColors.OnAccent else AppColors.TextPrimary, fontSize = 15.sp)
                }
                if (mine) UserAvatar(item.displayName, item.avatarUrl, Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun QuickChatInput(ready: Boolean, onRefresh: () -> Unit, publish: suspend (String) -> QuickChatReceipt) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val publishGate = cn.tonglu.app.ui.LocalPublishGate.current
    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val body = draft.trim()
    val tooLong = body.codePointCount(0, body.length) > 50
    Column(Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque).padding(horizontal = 12.dp, vertical = 6.dp)) {
        if (tooLong) Text("快聊最多50字", color = AppColors.Danger, fontSize = 13.sp)
        else notice?.let { Text(it, color = AppColors.TextSecondary, fontSize = 13.sp) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = draft, onValueChange = { draft = it; notice = null }, enabled = !sending,
                modifier = Modifier.weight(1f).background(AppColors.ChipIdle, AppSurfaceShape).padding(12.dp),
                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(AppColors.Accent), maxLines = 3,
                decorationBox = { field ->
                    Box {
                        if (draft.isEmpty()) Text("说一句，最多 50 字", fontSize = 13.sp, color = AppColors.TextSecondary)
                        field()
                    }
                },
            )
            Button(
                enabled = !sending && body.isNotEmpty() && !tooLong && ready,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
                contentPadding = PaddingValues(horizontal = 14.dp),
                onClick = {
                    if (publishGate?.pass() == false) return@Button
                    sending = true
                    scope.launch {
                        try {
                            communityResult { publish(body) }.onSuccess {
                                if (it.moderationState == "REJECTED") {
                                    notice = "快聊未通过审核，请修改后再试"
                                } else {
                                    draft = ""
                                    focusManager.clearFocus()
                                    notice = if (it.visible) null else "快聊待审核，暂不可见"
                                    onRefresh()
                                }
                            }.onFailure { notice = communityErrorMessage(it, "快聊发送失败") }
                        } finally {
                            sending = false
                        }
                    }
                },
            ) { Text(if (sending) "发送中" else "发送") }
        }
    }
}
