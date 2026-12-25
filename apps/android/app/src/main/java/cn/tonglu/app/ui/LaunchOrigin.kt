package cn.tonglu.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.Window
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * 一镜到底：记录「这一层是从哪里打开的」。
 *
 * 覆盖层（[overlayMotion]）创建时取走一次：有来源就从来源矩形展开成全屏，关闭时收回来源；
 * 没有来源（程序触发、超时）就沿用原来的进场方向。
 *
 * 普通弹窗只认明确登记过的来源（[LaunchSource]、[launchOrigin] 或 [arm]），只有裸触点时视为
 * 没有来源，交给弹窗自己居中轻微缩放并淡出。取用过来源后清掉触点，免得留给下一层。
 *
 * 元素用 [launchOrigin] 标记时记录它的整块边界；全屏层在弹窗内按下时也可使用触点。
 * 主窗口与弹窗的触点统一存主窗口坐标，取用时转成屏幕坐标。
 */
internal val LaunchOrigin = LaunchOriginTracker { SystemClock.uptimeMillis() }

internal class LaunchOriginTracker(private val now: () -> Long) {
    /** 按下到弹层创建之间允许的最长间隔，超过就当作不是这次点击打开的。 */
    private val timeoutMs = 900L

    private var enter: Rect? = null
    private var exit: Rect? = null
    private var armedAt = 0L
    private var touch: Offset? = null
    private var touchedAt = 0L
    private var container: ContainerOrigin? = null
    private var mainWindowOnScreen = Offset.Zero
    internal var touchedInDialog = false
        private set

    fun armFallback(source: ContainerOrigin) {
        if (container == null || now() - armedAt > timeoutMs) arm(source)
    }

    fun arm(source: ContainerOrigin) {
        container = source
        armedAt = now()
    }

    /** 记录元素来源。[exit] 用于「从 A 打开、关闭时回到 B」，例如弹窗卡片展开成笔记、关闭回到课表格子。 */
    fun arm(enter: Rect, exit: Rect = enter) {
        if (enter.width <= 0f || enter.height <= 0f) return
        container = null
        this.enter = enter
        this.exit = exit.takeIf { it.width > 0f && it.height > 0f } ?: enter
        armedAt = now()
    }

    fun armFromScreen(bounds: Rect) = arm(bounds.translate(-mainWindowOnScreen))

    fun touch(point: Offset, mainWindowOnScreen: Offset, inDialog: Boolean = false) {
        this.mainWindowOnScreen = mainWindowOnScreen
        touchedInDialog = inDialog
        container = null
        enter = null
        exit = null
        touch = point - mainWindowOnScreen
        touchedAt = now()
    }

    fun takeContainer(): ContainerOrigin? {
        val source = container?.takeIf { now() - armedAt <= timeoutMs }
        container = null
        if (source != null) {
            enter = null
            exit = null
            touch = null
            touchedInDialog = false
        }
        return source
    }

    /** 取走来源（进场矩形, 收回矩形）并转成屏幕坐标。 */
    fun take(touchSizePx: Float, includeTouch: Boolean = true): Pair<Rect, Rect>? {
        val time = now()
        val element = enter?.takeIf { time - armedAt <= timeoutMs }?.let {
            it.translate(mainWindowOnScreen) to (exit ?: it).translate(mainWindowOnScreen)
        }
        val finger = touch?.takeIf { includeTouch && time - touchedAt <= timeoutMs }
            ?.plus(mainWindowOnScreen)
        enter = null; exit = null; touch = null; touchedInDialog = false
        if (element != null) return element
        if (finger == null) return null
        val half = touchSizePx / 2f
        val r = Rect(finger.x - half, finger.y - half, finger.x + half, finger.y + half)
        return r to r
    }

    /** 取走弹窗来源点；只认明确登记过的按钮/容器，裸触点不算来源，取用后清空触点。 */
    fun takeDialogOrigin(screenCenter: Offset): Offset {
        val time = now()
        val fromContainer = container?.takeIf { time - armedAt <= timeoutMs }?.initial?.center
        val fromElement = enter?.takeIf { time - armedAt <= timeoutMs }
            ?.translate(mainWindowOnScreen)?.center
        container = null
        enter = null
        exit = null
        touch = null
        touchedInDialog = false
        return fromContainer ?: fromElement ?: screenCenter
    }
}

/** 一次导航的起点和实时返回目标。源与目标可能位于不同的 Dialog 窗口。 */
internal class ContainerOrigin(
    val initial: Rect,
    val cornerPx: Float,
    val target: LaunchSource,
)

internal val LocalReaderOrigin = staticCompositionLocalOf<ContainerOrigin?> { null }

internal class LaunchSource(internal val cornerPx: Float, initialSurfaceColor: Color) {
    internal var surfaceColor by mutableStateOf(initialSurfaceColor)
    internal var coordinates: LayoutCoordinates? by mutableStateOf(null)
    internal var alpha: State<Float>? by mutableStateOf(null)
    internal var layer: GraphicsLayer? by mutableStateOf(null)

    fun bounds(): Rect? {
        val layout = coordinates?.takeIf { it.isAttached } ?: return null
        return layout.launchBoundsOnScreen()?.takeIf { it.width > 0f && it.height > 0f }
    }

    fun capture(): ContainerOrigin? = bounds()?.let { ContainerOrigin(it, cornerPx, this) }

    fun snapshot(): LaunchSnapshot? {
        val recording = layer?.takeIf { it.size.width > 0 && it.size.height > 0 } ?: return null
        val layout = coordinates?.takeIf { it.isAttached } ?: return null
        val bounds = layout.launchBoundsOnScreen()?.takeIf { it.width > 0f && it.height > 0f } ?: return null
        val position = layout.localToScreen(Offset.Zero)
        return LaunchSnapshot(bounds, position, recording)
    }

    fun launch(onClick: () -> Unit) {
        capture()?.let(LaunchOrigin::arm)
        onClick()
    }
}

internal data class LaunchSnapshot(val bounds: Rect, val position: Offset, val layer: GraphicsLayer)

@Composable
internal fun rememberLaunchSource(
    key: Any?,
    corner: Dp = 0.dp,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
): LaunchSource {
    val cornerPx = with(androidx.compose.ui.platform.LocalDensity.current) { corner.toPx() }
    val source = remember(key, cornerPx) { LaunchSource(cornerPx, surfaceColor) }
    SideEffect { source.surfaceColor = surfaceColor }
    return source
}

internal fun Modifier.launchOrigin(source: LaunchSource): Modifier = composed {
    val layer = rememberGraphicsLayer()
    DisposableEffect(source, layer) {
        source.layer = layer
        onDispose {
            if (source.layer === layer) {
                source.layer = null
                source.coordinates = null
            }
        }
    }
    onGloballyPositioned { source.coordinates = it }
        .drawWithContent {
            // 先记录再决定是否显示，收回时使用下层实际绘制的按钮、图标和文字。
            layer.record { this@drawWithContent.drawContent() }
            if ((source.alpha?.value ?: 1f) > 0f) drawLayer(layer)
        }
}

/** 仅在点击成立时登记，同时支持键盘及无障碍点击。 */
internal fun Modifier.launchClickable(
    key: Any?,
    corner: Dp = 0.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val source = rememberLaunchSource(key, corner)
    launchOrigin(source).clickable(enabled = enabled) { source.launch(onClick) }
}

/** 标记一个可打开新层的元素：按下时把它的整块边界登记为来源，不消费事件。 */
internal fun Modifier.launchOrigin(): Modifier = composed {
    val source = rememberLaunchSource(Unit)
    launchOrigin(source)
        .pointerInput(source) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                source.capture()?.let(LaunchOrigin::arm)
            }
        }
}

private fun LayoutCoordinates.launchBoundsOnScreen(): Rect? {
    val screen = localToScreen(Offset.Zero)
    if (!screen.isSpecified) return null
    return boundsInWindow().translate(screen - positionInWindow())
}

internal fun recordMainWindowTouch(event: MotionEvent) {
    val screen = Offset(event.rawX, event.rawY)
    LaunchOrigin.touch(screen, screen - Offset(event.x, event.y))
}

internal fun View.dialogWindow(): Window? =
    generateSequence(this) { it.parent as? View }
        .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window

private tailrec fun Context.originActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.originActivity()
    else -> null
}

private fun View.screenPosition(): Offset {
    val location = IntArray(2)
    getLocationOnScreen(location)
    return Offset(location[0].toFloat(), location[1].toFloat())
}

/** 在窗口根部先于 Compose 手势记录 DOWN，子节点仍可用标记元素覆盖来源。 */
@Composable
internal fun RecordDialogLaunchTouches(window: Window) {
    DisposableEffect(window) {
        val callback = window.callback
        val tracker = callback as? DialogTouchCallback ?: DialogTouchCallback(callback, window)
        window.callback = tracker
        tracker.registrations++
        onDispose {
            if (--tracker.registrations == 0 && window.callback === tracker) window.callback = tracker.delegate
        }
    }
}

private class DialogTouchCallback(val delegate: Window.Callback, window: Window) : Window.Callback by delegate {
    private val mainDecor = window.context.originActivity()?.window?.decorView
    var registrations = 0

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            LaunchOrigin.touch(Offset(event.rawX, event.rawY), mainDecor?.screenPosition() ?: Offset.Zero, inDialog = true)
        }
        return delegate.dispatchTouchEvent(event)
    }
}

/** 展开过程中的裁剪框（层内坐标）。每帧新建，保证轮廓随进度更新。 */
internal class OriginClipShape(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}

/** 内容按容器宽度等比缩放，顶部对齐，多出的部分由容器裁掉。 */
internal data class OriginFrame(
    val scale: Float, val translationX: Float, val translationY: Float, val clip: Rect, val radius: Float,
)

internal fun fitOriginFrame(bounds: Rect, size: Size, radius: Float): OriginFrame {
    val scale = bounds.width / size.width
    val height = bounds.height / scale
    return OriginFrame(scale, bounds.left, bounds.top, Rect(0f, 0f, size.width, height),
        originRadius(bounds, radius) / scale)
}

internal fun originRadius(bounds: Rect, radius: Float): Float = minOf(radius, bounds.size.minDimension / 2f)

internal data class OriginSnapshotPlacement(val scale: Float, val position: Offset)

internal fun fitOriginSnapshot(source: Rect, recordingPosition: Offset, container: Rect): OriginSnapshotPlacement {
    val scale = container.width / source.width
    return OriginSnapshotPlacement(scale, container.center + (recordingPosition - source.center) * scale)
}

internal data class ContainerFrame(
    val bounds: Rect,
    val radius: Float,
    // 只有减少动画模式使用整层淡入淡出。
    val containerAlpha: Float = 1f,
    val contentAlpha: Float = 1f,
    val snapshotAlpha: Float = 0f,
    val scrim: Float = 1f,
)

internal fun interpolateBounds(from: Rect, to: Rect, progress: Float): Rect = Rect(
    lerp(from.left, to.left, progress), lerp(from.top, to.top, progress),
    lerp(from.right, to.right, progress), lerp(from.bottom, to.bottom, progress),
)

internal fun containerEnterProgress(time: Float): Float = ContainerEnterEasing.transform(time)

internal fun containerEnter(
    source: Rect?, full: Rect, sourceCorner: Float, fullCorner: Float,
    geometry: Float, time: Float, reduced: Boolean, hasSnapshot: Boolean = false,
): ContainerFrame {
    if (reduced) return ContainerFrame(full, fullCorner, containerAlpha = time, scrim = time)
    val initial = source ?: shrinkBounds(full, .49f)
    return ContainerFrame(
        interpolateBounds(initial, full, geometry),
        lerp(originRadius(initial, sourceCorner), originRadius(full, fullCorner), geometry),
        contentAlpha = if (hasSnapshot) targetAlpha(time) else 1f,
        snapshotAlpha = if (hasSnapshot) sourceBarAlpha(time) else 0f,
        scrim = geometry,
    )
}

/** 有来源时，手势预览先走同一条路径的一小段。 */
internal const val ORIGIN_PREVIEW_FRACTION = .22f

internal fun containerBackFrame(
    frame: ContainerFrame, progress: Float, fromLeft: Boolean, corner: Float,
    target: Rect? = null, targetCorner: Float = 0f,
): ContainerFrame {
    if (target != null) {
        val travel = ORIGIN_PREVIEW_FRACTION * progress
        return frame.copy(
            bounds = interpolateBounds(frame.bounds, target, travel),
            radius = lerp(frame.radius, originRadius(target, targetCorner), travel),
            scrim = frame.scrim * (1f - travel),
        )
    }
    val bounds = frame.bounds
    val shift = bounds.width * OverlayMotion.MAX_SHIFT_RATIO * progress * if (fromLeft) 1f else -1f
    return frame.copy(
        bounds = shrinkBounds(bounds, .05f * progress).translate(shift, 0f),
        radius = lerp(frame.radius, corner, progress),
        scrim = frame.scrim * (1f - progress),
    )
}

internal fun containerExit(
    start: ContainerFrame, target: Rect?, targetCorner: Float,
    geometry: Float, time: Float, reduced: Boolean, hasSnapshot: Boolean = false,
    fadeIfMissing: Boolean = false,
): ContainerFrame {
    if (target == null && fadeIfMissing) {
        return start.copy(containerAlpha = start.containerAlpha * (1f - time), scrim = start.scrim * (1f - geometry))
    }
    val bounds = when {
        reduced -> start.bounds
        target != null -> interpolateBounds(start.bounds, target, geometry)
        else -> shrinkBounds(start.bounds, .49f * geometry)
    }
    val showSnapshot = hasSnapshot && target != null && !reduced
    val remaining = targetAlpha(1f - time)
    val snapshot = lerp(start.snapshotAlpha, 1f, 1f - remaining)
    return start.copy(
        bounds = bounds,
        radius = if (target != null && !reduced) lerp(start.radius, originRadius(target, targetCorner), geometry)
            else start.radius,
        containerAlpha = when {
            reduced -> start.containerAlpha * (1f - time)
            originHandoff(time) -> 0f
            else -> 1f
        },
        contentAlpha = if (showSnapshot) start.contentAlpha * remaining else start.contentAlpha,
        snapshotAlpha = if (showSnapshot && !originHandoff(time)) snapshot else 0f,
        scrim = start.scrim * (1f - geometry),
    )
}

internal fun originHandoff(exitTime: Float): Boolean = exitTime >= 1f

internal fun originSourceOpacity(reduced: Boolean, closing: Boolean, exitTime: Float): Float =
    if (reduced || (closing && originHandoff(exitTime))) 1f else 0f

private fun shrinkBounds(bounds: Rect, insetFraction: Float): Rect {
    val dx = bounds.width * insetFraction
    val dy = bounds.height * insetFraction
    return Rect(bounds.left + dx, bounds.top + dy, bounds.right - dx, bounds.bottom - dy)
}
