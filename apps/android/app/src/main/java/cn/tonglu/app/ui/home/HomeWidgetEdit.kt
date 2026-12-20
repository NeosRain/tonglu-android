package cn.tonglu.app.ui.home

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LaunchSource
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.AppSurfaceShape
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableCollectionItemScope
import kotlin.math.abs
import kotlin.math.hypot

private const val WidgetHoldMillis = 400L

@Composable
internal fun HomeWidgetEditBar(onDone: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("拖动调整顺序", Modifier.weight(1f).padding(start = 8.dp), color = AppColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
            Text("完成")
        }
    }
}

@Composable
internal fun ReorderableCollectionItemScope.HomeWidgetFrame(
    key: String,
    title: String,
    editing: Boolean,
    ready: Boolean,
    dragging: Boolean,
    motion: Boolean,
    onEdit: () -> Unit,
    onGrab: () -> Unit,
    onRelease: () -> Unit,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
    onHide: (() -> Unit)?,
    content: @Composable (LaunchSource) -> Unit,
) {
    val source = rememberLaunchSource(key, AppSurfaceCorner, AppColors.Surface)
    // 普通模式沿用课表自己的长按课程、拖动展开等手势。
    if (key == HomeTimetableKey && !editing) {
        content(source)
        return
    }
    var pressed by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(0f) }
    var position by remember { mutableStateOf(Offset.Zero) }
    var frameCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var handleCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val ripple = remember { WidgetRipple() }
    val frame = WidgetFrameInsets(editing)
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var rippleJob by remember { mutableStateOf<Job?>(null) }
    var settling by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val accent = AppColors.AccentInk
    val shade = AppColors.TextPrimary
    val currentEditing by rememberUpdatedState(editing)
    val currentReady by rememberUpdatedState(ready)
    val enterEdit by rememberUpdatedState(onEdit)
    val playMotion by rememberUpdatedState(motion)
    val targetScale = when {
        lifted || dragging -> 1.04f
        pressed -> 0.96f
        editing -> 0.97f
        else -> 1f
    }
    val tilt by animateFloatAsState(
        if (motion && dragging) speed else 0f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "widget tilt",
    )
    val elevation by animateDpAsState(
        if (lifted || dragging) 12.dp else if (pressed || !editing) 0.dp else 2.dp,
        label = "widget elevation",
    )
    val scaleSpring = spring<Float>(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)
    LaunchedEffect(targetScale, settling, motion) {
        when {
            !motion -> {
                scale.snapTo(1f)
                settling = false
            }
            settling && !lifted && !dragging && !pressed -> {
                scale.animateTo(0.98f, tween(80))
                scale.animateTo(1f, scaleSpring)
                settling = false
            }
            else -> scale.animateTo(targetScale, scaleSpring)
        }
    }

    fun feedback(point: Offset, isRelease: Boolean) {
        haptic.performHapticFeedback(if (isRelease) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
        if (playMotion) {
            rippleJob?.cancel()
            rippleJob = scope.launch { ripple.play(point) }
            settling = isRelease
        }
    }

    Box(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { frameCoordinates = it }
            .semantics {
                if (editing) {
                    contentDescription = title
                    customActions = buildList {
                        if (onUp != null) add(CustomAccessibilityAction("上移") { onUp(); true })
                        if (onDown != null) add(CustomAccessibilityAction("下移") { onDown(); true })
                        if (onHide != null) add(CustomAccessibilityAction("隐藏") { onHide(); true })
                    }
                } else if (ready) {
                    onLongClick(label = "编辑首页小组件") { onEdit(); true }
                }
            }
            .pointerInput(key) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (currentEditing || !currentReady) {
                        return@awaitEachGesture
                    }
                    pressed = true
                    val releasedBeforeHold = withTimeoutOrNull(WidgetHoldMillis) {
                        var holding: Boolean
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.first { it.id == down.id }
                            holding = change.pressed && !change.isConsumed &&
                                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop &&
                                event.changes.count { it.pressed } == 1
                        } while (holding)
                    }
                    pressed = false
                    if (releasedBeforeHold == null) {
                        lifted = true
                        enterEdit()
                        feedback(down.position, isRelease = false)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        lifted = false
                        feedback(down.position, isRelease = true)
                    }
                }
            }
            .graphicsLayer {
                if (motion) {
                    scaleX = scale.value
                    scaleY = scale.value
                    rotationZ = tilt
                    shadowElevation = elevation.toPx()
                    shape = AppSurfaceShape
                }
            }
            .drawWithContent {
                drawContent()
                if (editing && !dragging) widgetOutline(accent.copy(alpha = 0.62f))
                if (motion && pressed && !dragging) {
                    drawRoundRect(shade.copy(alpha = 0.06f), cornerRadius = CornerRadius(16.dp.toPx()))
                }
                if (motion) ripple.draw(this, accent)
            },
    ) {
        Box(Modifier.fillMaxWidth()
            .padding(start = frame.side.dp, end = frame.side.dp, top = frame.contentTop.dp, bottom = frame.bottom.dp)
            .then(if (editing) Modifier.clearAndSetSemantics {} else Modifier.launchOrigin(source))) {
            content(source)
        }
        if (editing) {
            // The edit layer owns gestures while the live card remains visible underneath.
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            })
            Box(Modifier.fillMaxWidth().height(frame.control.dp).padding(horizontal = frame.control.dp),
                contentAlignment = Alignment.Center) {
                Text(title, color = AppColors.TextSecondary, style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            }
            if (onHide != null) IconButton(onClick = onHide, enabled = ready && !dragging,
                modifier = Modifier.align(Alignment.TopStart).size(frame.control.dp)) {
                Box(Modifier.size(24.dp).background(AppColors.Danger, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Remove, "隐藏$title", tint = AppColors.SurfaceOpaque, modifier = Modifier.size(18.dp))
                }
            }
            val viewConfiguration = LocalViewConfiguration.current
            val handleConfiguration = remember(viewConfiguration) {
                object : ViewConfiguration by viewConfiguration {
                    override val longPressTimeoutMillis = WidgetHoldMillis
                }
            }
            CompositionLocalProvider(LocalViewConfiguration provides handleConfiguration) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(frame.control.dp)
                        .onGloballyPositioned { handleCoordinates = it }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                pressed = true
                                do {
                                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.first { it.id == down.id }
                                    val elapsed = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1L)
                                    speed = ((change.position.y - change.previousPosition.y) / elapsed * 3f)
                                        .coerceIn(-3f, 3f)
                                    position = change.position
                                } while (change.pressed)
                                pressed = false
                                speed = 0f
                            }
                        }
                        .longPressDraggableHandle(
                            enabled = ready,
                            onDragStarted = { point ->
                                position = point
                                pressed = false
                                lifted = true
                                onGrab()
                                feedback(widgetPoint(frameCoordinates, handleCoordinates, point), isRelease = false)
                            },
                            onDragStopped = {
                                lifted = false
                                speed = 0f
                                onRelease()
                                feedback(widgetPoint(frameCoordinates, handleCoordinates, position), isRelease = true)
                            },
                        )
                        .semantics { contentDescription = "拖动$title" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DragHandle, null, tint = AppColors.TextPrimary)
                }
            }
        }
    }
}

private fun widgetPoint(frame: LayoutCoordinates?, handle: LayoutCoordinates?, point: Offset): Offset {
    return if (frame?.isAttached == true && handle?.isAttached == true) frame.localPositionOf(handle, point) else point
}

internal class WidgetRipple {
    private val radius = Animatable(0f)
    private val alpha = Animatable(0f)
    private var origin by mutableStateOf(Offset.Zero)

    suspend fun play(center: Offset) = coroutineScope {
        origin = center
        radius.snapTo(0f)
        alpha.snapTo(0.48f)
        launch { radius.animateTo(1f, tween(420, easing = LinearOutSlowInEasing)) }
        alpha.animateTo(0f, tween(420))
    }

    fun draw(scope: DrawScope, color: Color) = with(scope) {
        if (alpha.value == 0f) return@with
        val reach = hypot(maxOf(abs(origin.x), abs(size.width - origin.x)),
            maxOf(abs(origin.y), abs(size.height - origin.y)))
        drawCircle(color.copy(alpha = alpha.value), radius.value * reach, origin, style = Stroke(2.dp.toPx()))
    }
}

internal fun DrawScope.widgetOutline(
    color: Color,
    topLeft: Offset = Offset.Zero,
    bounds: Size = size,
) {
    val inset = 1.dp.toPx()
    if (bounds.width <= inset * 2f || bounds.height <= inset * 2f) return
    drawRoundRect(
        color, topLeft + Offset(inset, inset), Size(bounds.width - 2f * inset, bounds.height - 2f * inset),
        CornerRadius(minOf(16.dp.toPx(), bounds.height / 2f)),
        style = Stroke(1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
