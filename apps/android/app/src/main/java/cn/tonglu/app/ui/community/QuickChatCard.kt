package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.PageGutter
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.appSurface
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun QuickChatCard(
    viewModel: AppViewModel, sessionId: String, schoolId: String, list: LazyListState, visible: Boolean,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val onScreen by remember(list) { derivedStateOf { list.layoutInfo.visibleItemsInfo.any { it.key == "quickChat" } } }
    val active = visible && onScreen && lifecycle == Lifecycle.State.RESUMED
    var feed by remember { mutableStateOf<QuickChatFeed?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, refresh) {
        if (!active) return@LaunchedEffect
        while (true) {
            communityResult { viewModel.communityAuthorized(sessionId) { quickChat(it) } }
                .onSuccess { page ->
                    feed = page.takeIf { it.schoolId == schoolId }
                    loadError = if (feed == null) "学校已变更，请刷新社区" else null
                }
                .onFailure { loadError = communityErrorMessage(it, "快聊刷新失败") }
            now = System.currentTimeMillis()
            delay(5_000)
        }
    }
    // 即使刷新失败或请求挂起，过期的行也要消失。
    LaunchedEffect(active, feed) {
        if (!active) return@LaunchedEffect
        now = System.currentTimeMillis()
        for (expiry in feed?.items.orEmpty().map { it.expiresAt }.sorted()) {
            delay(expiry - System.currentTimeMillis())
            now = System.currentTimeMillis()
        }
    }

    QuickChatContent(feed, loadError, now, onRefresh = { refresh++ }) { body ->
        viewModel.communityAuthorized(sessionId) {
            publishQuickChat(it, QuickChatRequest(schoolId, body))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickChatContent(
    feed: QuickChatFeed?, loadError: String?, now: Long, onRefresh: () -> Unit = {},
    publish: suspend (String) -> QuickChatReceipt,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val body = draft.trim()
    val tooLong = body.codePointCount(0, body.length) > 50
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = PageGutter).animateContentSize()) {
        if (!expanded) {
            Row(
                Modifier.fillMaxWidth().height(44.dp).appSurface(AppSurfaceCapsule)
                    .testTag("QuickChatCollapsed").clickable { expanded = true }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(7.dp).background(AppPalette.WeChat.colors(AppTheme.darkState).accent, AppSurfaceCapsule))
                Text("快聊", color = AppColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(quickChatSummary(feed, now), Modifier.weight(1f), color = AppColors.TextSecondary,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(18.dp), tint = AppColors.TextSecondary)
            }
            return@Box
        }
        AppSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("● 今日活跃 ${feed?.activeToday ?: "—"} 人", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("校园快聊 · ≤50字 24h消失 ›", color = AppColors.AccentInk, fontSize = 13.sp,
                            modifier = Modifier.clickable { if (!sending) focus.requestFocus() })
                    }
                    IconButton(onClick = { expanded = false }) {
                        Icon(Icons.Rounded.KeyboardArrowUp, "收起快聊", tint = AppColors.TextSecondary)
                    }
                }
                feed?.items.orEmpty().forEach { item ->
                    val expiry = quickChatExpiry(item.expiresAt - now) ?: return@forEach
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ink = AppColors.AccentInk
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(color = ink, fontWeight = FontWeight.Medium)) { append("${item.displayName}：") }
                            append(item.body)
                        }, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(expiry, color = AppColors.TextSecondary, fontSize = 12.sp)
                    }
                }
                loadError?.let { Text(it, color = AppColors.Danger, fontSize = 13.sp) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicTextField(
                        value = draft, onValueChange = { draft = it; notice = null }, enabled = !sending,
                        modifier = Modifier.weight(1f).focusRequester(focus)
                            .border(1.dp, AppColors.Divider, AppSurfaceShape).padding(10.dp),
                        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(AppColors.Accent), maxLines = 3,
                        decorationBox = { field ->
                            Box {
                                if (draft.isEmpty()) Text("写句快聊（≤50字，24小时自动消失）…",
                                    fontSize = 13.sp, color = AppColors.TextSecondary)
                                field()
                            }
                        },
                    )
                    Button(
                        enabled = !sending && body.isNotEmpty() && !tooLong && feed != null,
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        onClick = {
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
                    ) { Text(if (sending) "发送中" else "快聊") }
                }
                if (tooLong) Text("快聊最多50字", color = AppColors.Danger, fontSize = 13.sp)
                else notice?.let { Text(it, color = AppColors.TextSecondary, fontSize = 13.sp) }
            }
        }
    }
}

internal fun quickChatSummary(feed: QuickChatFeed?, now: Long): String {
    val latest = feed?.items?.firstOrNull { it.expiresAt > now }
    return if (latest != null) "${latest.displayName}：${latest.body}" else "今日活跃 ${feed?.activeToday ?: "—"} 人"
}
