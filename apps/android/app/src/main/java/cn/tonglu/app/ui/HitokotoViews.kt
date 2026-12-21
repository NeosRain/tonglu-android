package cn.tonglu.app.ui

import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.Hitokoto
import cn.tonglu.app.data.HitokotoQuote
import cn.tonglu.app.data.HitokotoStore
import cn.tonglu.app.ui.learning.claimFloorGuide
import cn.tonglu.app.ui.pullrefresh.HomePullFrame
import cn.tonglu.app.ui.pullrefresh.PullRefreshMachine
import cn.tonglu.app.ui.pullrefresh.PullRelease
import cn.tonglu.app.ui.pullrefresh.PullSource
import cn.tonglu.app.ui.pullrefresh.homePullFrame
import cn.tonglu.app.ui.pullrefresh.quoteReadingMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import kotlin.math.abs
import kotlin.math.roundToInt

/** 下拉露出的头部高度（转圈圈 + 一言两行） */
private val PullHeight = 84.dp

/** 拉过这个距离就触发刷新 */
private val PullTrigger = 52.dp

/**
 * 下拉区相对「顶栏占位」的额外下移量（dp）。
 * 各页面首个条目的顶部内边距是「8dp + topInset」，这里跟着对齐，
 * 下拉区就正好贴在内容上方，不会和内容打架。
 */
private val PullTopGap = 8.dp

internal class PullRefreshQuoteState(private val store: HitokotoStore) {
    private val writes = Mutex()
    var current by mutableStateOf<HitokotoQuote?>(null)
        private set

    suspend fun load() {
        val (cached, currentHour) = withContext(Dispatchers.IO) { store.load() to store.cachedThisHour() }
        if (current == null) current = cached
        if (cached == null || !currentHour) refresh()
        while (true) {
            delay(Hitokoto.millisToNextHour())
            refresh()
        }
    }

    suspend fun refresh() {
        val quote = Hitokoto.fetch() ?: return
        writes.withLock {
            current = quote
            withContext(Dispatchers.IO) { store.save(quote) }
        }
    }
}

@Composable
internal fun rememberPullRefreshQuote(): PullRefreshQuoteState {
    val context = LocalContext.current
    val state = remember(context) { PullRefreshQuoteState(HitokotoStore(context)) }
    LaunchedEffect(state) { state.load() }
    return state
}

/**
 * 下拉刷新：往下一拉，顶部先转圈圈，转圈圈下面显示「一言」。
 *
 * 松手时预取下一条一言，本次阅读不等待预取。
 *
 * ## 必须给 topInset（踩过坑）
 * 玻璃顶栏是**叠加层**，覆盖顶部安全区和控件区。下拉区如果从自己 Box 的 y=0 起画，
 * 转圈圈和一言就被顶栏整个盖住了 —— 用户反馈「一言完全被搜索框挡住」就是这么来的。
 * 所以下拉区要整体下移 [topInset]，做成「从顶栏底下滑出来」。
 *
 * @param onRefresh 返回前应完成页面数据刷新
 * @param topInset 顶栏占位高度（玻璃模式含顶部安全区，普通模式传 0）
 */
@Composable
internal fun PullRefreshQuote(
    onRefresh: suspend () -> Unit,
    topInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
    idleHint: String = "下拉换一条",
    quoteState: PullRefreshQuoteState = rememberPullRefreshQuote(),
    enabled: Boolean = true,
    onFloor: ((HomePullFrame) -> Unit)? = null,
    showFloorGuide: Boolean = false,
    onFloorFrame: (HomePullFrame) -> Unit = {},
    heldFrame: HomePullFrame? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val heightPx = with(density) { PullHeight.toPx() }
    val triggerPx = with(density) { PullTrigger.toPx() }
    // 下拉区的静止位置：顶栏之下 + 与内容首条对齐的间距
    val basePx = with(density) { (topInset + PullTopGap).toPx() }
    val scope = rememberCoroutineScope()
    val refreshPage by rememberUpdatedState(onRefresh)
    val openFloor by rememberUpdatedState(onFloor)
    val floorTriggerPx = if (onFloor != null) with(density) { 156.dp.toPx() } else null
    val machine = remember(quoteState, triggerPx, heightPx, floorTriggerPx, enabled) {
        PullRefreshMachine(triggerPx, heightPx, quoteState.current, floorTriggerPx, enabled)
    }
    var pull by remember(machine) { mutableStateOf(machine.state) }
    var pointerDown by remember(machine) { mutableStateOf(false) }
    var softReturn by remember(machine) { mutableStateOf(false) }
    val pullSpec = when {
        pull.dragging || heldFrame != null -> snap<Float>()
        softReturn -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
        else -> spring(stiffness = Spring.StiffnessMediumLow)
    }
    // 引导只驱动画面，不向状态机发送手势。手指落下立即交还控制权。
    val guide = remember(machine) { Animatable(0f) }
    LaunchedEffect(machine, showFloorGuide, pointerDown) {
        guide.snapTo(0f)
        if (!enabled || floorTriggerPx == null || !showFloorGuide || pointerDown) return@LaunchedEffect
        val prefs = context.getSharedPreferences("tonglu_settings", android.content.Context.MODE_PRIVATE)
        val key = "quiz_floor_shown"
        if (!claimFloorGuide(prefs.getBoolean(key, false)) { prefs.edit().putBoolean(key, true).apply() })
            return@LaunchedEffect
        guide.animateTo(floorTriggerPx, tween(520))
        delay(700)
        guide.animateTo(0f, tween(400))
    }
    // 刷新时一言停在 84dp，高于刷新线。只有手指和首次引导能拉开二楼。
    val frame = if (floorTriggerPx != null) {
        val dragOffset = if (enabled && pull.dragging && !pull.spinning) pull.offsetPx else 0f
        val returning by animateFloatAsState(dragOffset, pullSpec)
        val previewOffset = when {
            !enabled -> 0f
            pull.dragging -> dragOffset
            else -> maxOf(returning, guide.value)
        }
        val next = homePullFrame(previewOffset, triggerPx, floorTriggerPx, heightPx)
        SideEffect { onFloorFrame(next) }
        heldFrame ?: next.takeIf { previewOffset > 0f && !pull.spinning && !pull.reading }
    } else null
    // 松手刷新从纸内的实际位置展开到阅读高度，不能把整张纸的位移加回来。
    val target = if (pull.dragging && frame != null) frame.contentTopPx else pull.offsetPx
    val animatedOffset by animateFloatAsState(target, pullSpec)
    val offset = frame?.pullPx ?: if (!enabled) 0f else if (pull.dragging) pull.offsetPx else animatedOffset
    val quoteOffset = frame?.contentTopPx ?: offset
    val quoteTop = if (frame != null) basePx + frame.quoteTopPx else basePx + offset - heightPx
    val fadeDistance = if (floorTriggerPx == null) heightPx else triggerPx
    val opacity = frame?.quoteAlpha ?: (offset / fadeDistance).coerceIn(0f, 1f)
    var quote by remember(machine) { mutableStateOf(pull.quote) }
    val quoteAlpha by key(quote) {
        var visible by remember { mutableStateOf(quote == null) }
        LaunchedEffect(Unit) { visible = true }
        animateFloatAsState(if (visible) 1f else 0f, tween(180))
    }

    fun publish() {
        pull = machine.state
        // 状态归零后弹簧还在收起，保留这一帧的旧句直到下次拉开。
        if (pull.offsetPx > 0f) quote = pull.quote
    }

    LaunchedEffect(machine, quoteState.current) {
        machine.quoteArrived(quoteState.current)
        publish()
    }

    var sentence by remember(machine) { mutableStateOf<Job?>(null) }
    LaunchedEffect(machine, pull.reading) {
        if (pull.reading) {
            delay(quoteReadingMillis(quote?.text.orEmpty()))
            machine.readingFinished()
            publish()
        }
    }

    fun release() {
        val released = pull.offsetPx
        val action = machine.releaseAction(SystemClock.elapsedRealtime())
        if (pull.dragging) {
            softReturn = floorTriggerPx != null && pull.deadlineMillis == null && action == PullRelease.None
        }
        publish()
        if (action == PullRelease.Floor) {
            openFloor?.invoke(homePullFrame(released, triggerPx, checkNotNull(floorTriggerPx), heightPx))
        }
        if (action != PullRelease.Refresh) return
        val deadline = checkNotNull(pull.deadlineMillis)
        sentence?.cancel()
        sentence = scope.launch { quoteState.refresh() }
        scope.launch {
            val page = launch {
                try {
                    refreshPage()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("PullRefresh", "页面刷新失败", error)
                } finally {
                    if (isActive) {
                        machine.pageFinished()
                        publish()
                    }
                }
            }
            val timeout = launch {
                delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
                machine.timeout(SystemClock.elapsedRealtime())?.let { message ->
                    page.cancel()
                    publish()
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
            page.join()
            timeout.cancel()
        }
    }

    val connection = remember(machine) {
        object : NestedScrollConnection {
            private fun drag(delta: Float, source: NestedScrollSource): Offset {
                val input = if (source == NestedScrollSource.UserInput && pointerDown) PullSource.Finger else PullSource.Inertia
                val consumed = machine.drag(delta, input)
                if (consumed != 0f) publish()
                return Offset(0f, consumed)
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                drag(available.y.coerceAtMost(0f), source)

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                drag(available.y.coerceAtLeast(0f), source)
        }
    }

    fun cancelGesture() {
        if (pull.dragging) softReturn = floorTriggerPx != null && pull.deadlineMillis == null
        machine.cancelGesture()
        publish()
    }

    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(connection)
            // 嵌套滚动提供位移，抬手、系统取消和横向接管统一从触点序列送入状态机。
            .pointerInput(machine) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pointerDown = true
                    var cancelled = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.firstOrNull { it.pressed }
                            if (pressed == null) {
                                cancelled = event.changes.any { it.isConsumed }
                                break
                            }
                            val delta = pressed.positionChangeIgnoreConsumed()
                            if (abs(delta.x) > abs(delta.y)) {
                                // Main 已经过列表，Final 已经过外层 Pager。
                                awaitPointerEvent(PointerEventPass.Main)
                                val consumedByList = pressed.isConsumed
                                awaitPointerEvent(PointerEventPass.Final)
                                if (!consumedByList && pressed.isConsumed) cancelGesture()
                            }
                        }
                    } finally {
                        pointerDown = false
                        if (cancelled) cancelGesture()
                        release()
                    }
                }
            },
    ) {
        // 内容在下，下拉区在上 —— 顺序不能反（踩过坑）：反过来的话，内容 Box 自带
        // graphicsLayer（offset 实现），Compose 无障碍会把与它重叠的下拉区按「被上层
        // 遮挡」裁掉，uiautomator 里一言就只剩半个转圈圈、文字整个消失。
        // 放在上面也不会盖住内容：下拉区的底边永远贴着内容首条的上沿（见 basePx 推导）。
        Box(
            Modifier
                .fillMaxSize()
                .offset { IntOffset(0, quoteOffset.roundToInt()) },
            content = content,
        )

        if (quoteOffset > 0f || pull.offsetPx > 0f) Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(PullHeight)
                .offset { IntOffset(0, quoteTop.roundToInt()) }
                .alpha(opacity)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                refreshRingSpins(pull.spinning, pull.dragging || heldFrame != null, offset, triggerPx) -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), color = SvAccent, strokeWidth = 2.dp,
                )
                pull.reading -> androidx.compose.material3.Icon(
                    Icons.Rounded.Check, "刷新完成", Modifier.size(20.dp), tint = SvAccent,
                )
                else -> CircularProgressIndicator(
                    progress = { .78f * (offset / triggerPx).coerceIn(0f, 1f) },
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 360f * offset / triggerPx },
                    color = SvAccent, strokeWidth = 2.dp,
                )
            }
            Spacer(Modifier.height(9.dp))
            Column(Modifier.alpha(quoteAlpha), horizontalAlignment = Alignment.CenterHorizontally) {
                MiuixText(
                    quote?.text?.trim().orEmpty().ifBlank { idleHint },
                    color = SvInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                quote?.credit()?.let { credit ->
                    Spacer(Modifier.height(3.dp))
                    MiuixText(
                        "—— $credit",
                        color = SvMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}



internal fun refreshRingSpins(refreshing: Boolean, dragging: Boolean, offset: Float, trigger: Float): Boolean =
    refreshing || (dragging && offset >= trigger)
