package cn.tonglu.app.ui

import android.os.Build
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.glass.appSurface

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
import android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.ui.focus.updatePomodoroDialogContentSize
import cn.tonglu.app.ui.glass.blurredScrim
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive

internal val LocalOriginDialogWindow = staticCompositionLocalOf<Window?> { null }

/** 内容可自行决定何时关闭，例如表单校验或保存成功后再调用 [closeWith]。 */
internal class OriginDialogScope internal constructor(
    private val onDismissRequest: State<() -> Unit>,
    private val dismissEnabled: State<Boolean>,
    private val scope: CoroutineScope,
    private val dismissal: OriginDialogDismissal,
    internal val motion: OverlayMotionState,
) {
    internal val isClosing: Boolean get() = dismissal.isClosing

    fun dismiss() {
        if (dismissEnabled.value) closeWith(onDismissRequest.value)
    }

    fun closeWith(action: () -> Unit) {
        dismissal.request(action) { finish ->
            if (scope.isActive && !motion.reducedMotion) motion.requestCloseWith(finish) else finish()
        }
    }

    internal fun finishClose() = dismissal.finish()
}

internal class OriginDialogDismissal {
    private var pending: (() -> Unit)? = null
    var isClosing by mutableStateOf(false)
        private set

    fun request(action: () -> Unit, animateThen: (() -> Unit) -> Unit) {
        if (isClosing) return
        isClosing = true
        pending = action
        animateThen(::finish)
    }

    fun finish() {
        val action = pending ?: return
        pending = null
        action()
    }
}

internal fun dialogBoundsAtOrigin(source: Offset, full: Rect): Rect =
    Rect(source + (full.topLeft - source) * .12f, full.size * .12f)

internal data class CenteredDialogFrame(val scale: Float, val alpha: Float) {
    fun bounds(size: Size): Rect {
        val scaled = size * scale
        return Rect(Offset((size.width - scaled.width) / 2f, (size.height - scaled.height) / 2f), scaled)
    }
}

internal fun centeredDialogFrame(progress: Float, reducedMotion: Boolean): CenteredDialogFrame {
    val visible = if (reducedMotion) 1f else progress
    return CenteredDialogFrame(.9f + .1f * visible, visible)
}

@Composable
private fun rememberOriginDialogScope(
    onDismissRequest: () -> Unit,
    dismissEnabled: Boolean,
    useLaunchOrigin: Boolean = true,
): OriginDialogScope {
    val dismiss = rememberUpdatedState(onDismissRequest)
    val enabled = rememberUpdatedState(dismissEnabled)
    val scope = rememberCoroutineScope()
    val source = remember { if (useLaunchOrigin) LaunchOrigin.takeContainer() else null }
    val point = remember {
        if (useLaunchOrigin && source == null) LaunchOrigin.takeDialogOrigin(Offset.Unspecified) else Offset.Unspecified
    }
    val dismissal = remember { OriginDialogDismissal() }
    val motion = rememberOverlayMotionImpl(
        onClose = dismissal::finish, predictive = OverlayMotion.enabledState, selfDrag = true,
        origin = source, takePending = false, dialogOrigin = point, guardDismissal = false,
    )
    val actions = remember(motion) { OriginDialogScope(dismiss, enabled, scope, dismissal, motion) }
    // 窗口在退场中被宿主销毁时，仍交付已经确认的操作。
    DisposableEffect(actions) { onDispose { actions.finishClose() } }
    return actions
}

@Composable
internal fun OriginDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    dismissEnabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    containerCorner: CornerSize = CornerSize(0.dp),
    alignment: Alignment = Alignment.Center,
    panelModifier: Modifier = Modifier,
    content: @Composable OriginDialogScope.() -> Unit,
) {
    val actions = rememberOriginDialogScope(onDismissRequest, dismissEnabled)
    OriginDialogWindow(actions, properties, dismissEnabled, containerColor, containerCorner, alignment, panelModifier, content = content)
}

@Composable
internal fun OriginAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable OriginDialogScope.() -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (OriginDialogScope.() -> Unit)? = null,
    icon: @Composable (OriginDialogScope.() -> Unit)? = null,
    title: @Composable (OriginDialogScope.() -> Unit)? = null,
    text: @Composable (OriginDialogScope.() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    dismissEnabled: Boolean = true,
    useLaunchOrigin: Boolean = true,
    appGlass: Boolean = false,
) {
    val actions = rememberOriginDialogScope(onDismissRequest, dismissEnabled, useLaunchOrigin)
    val panelShape = if (appGlass) AppSurfaceShape else shape
    OriginDialogWindow(actions, properties, dismissEnabled, containerColor,
        containerCorner = (panelShape as? RoundedCornerShape)?.topStart ?: CornerSize(0.dp),
        boundedAlert = true) {
        val paneLabel = stringResource(androidx.compose.material3.R.string.m3c_dialog)
        Surface(
            modifier.widthIn(min = 280.dp, max = 560.dp).semantics { paneTitle = paneLabel }
                .then(if (appGlass) Modifier.appSurface(backdrop = null) else Modifier),
            shape = panelShape, color = if (appGlass) Color.Transparent else containerColor, tonalElevation = tonalElevation,
        ) {
            val typography = MaterialTheme.typography
            Column(Modifier.padding(24.dp)) {
                if (icon != null) {
                    Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) {
                        CompositionLocalProvider(LocalContentColor provides iconContentColor) { icon() }
                    }
                }
                if (title != null) {
                    Box(Modifier.align(if (icon == null) Alignment.Start else Alignment.CenterHorizontally)
                        .padding(bottom = 16.dp)) {
                        CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                            ProvideTextStyle(typography.headlineSmall) { title() }
                        }
                    }
                }
                if (text != null) {
                    Box(Modifier.weight(1f, fill = false).padding(bottom = 24.dp)) {
                        CompositionLocalProvider(LocalContentColor provides textContentColor) {
                            ProvideTextStyle(typography.bodyMedium) { text() }
                        }
                    }
                }
                Box(Modifier.align(Alignment.End)) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                        ProvideTextStyle(typography.labelLarge) {
                            OriginAlertButtons {
                                dismissButton?.invoke(actions)
                                confirmButton()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OriginAlertButtons(content: @Composable () -> Unit) {
    Layout(content = content) { measurables, constraints ->
        val gap = 8.dp.roundToPx()
        val rowGap = 12.dp.roundToPx()
        val rows = mutableListOf<MutableList<Placeable>>()
        var rowWidth = 0
        for (measurable in measurables) {
            val button = measurable.measure(constraints)
            if (rows.isEmpty() || rowWidth + gap + button.width > constraints.maxWidth) {
                rows.add(mutableListOf(button))
                rowWidth = button.width
            } else {
                rows.last().add(button)
                rowWidth += gap + button.width
            }
        }
        val rowWidths = rows.map { row -> row.sumOf { it.width } + (row.size - 1) * gap }
        val height = rows.sumOf { row -> row.maxOf { it.height } } + (rows.size - 1).coerceAtLeast(0) * rowGap
        val width = constraints.constrainWidth(rowWidths.maxOrNull() ?: 0)
        layout(width, constraints.constrainHeight(height)) {
            // 横排时主按钮靠尾端，换行时仍排在次按钮上方。
            var y = 0
            for (index in rows.indices.reversed()) {
                val row = rows[index]
                var x = width - rowWidths[index]
                for (button in row) {
                    button.placeRelative(x, y)
                    x += button.width + gap
                }
                y += row.maxOf { it.height } + rowGap
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun Window.clearSystemBarColors() {
    // 缺这个标志时透明色不生效，系统会把状态栏画成黑色（issue #149）。
    addFlags(FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
    statusBarColor = android.graphics.Color.TRANSPARENT
    navigationBarColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= 29) {
        isStatusBarContrastEnforced = false
        isNavigationBarContrastEnforced = false
    }
}

@Composable
private fun OriginDialogWindow(
    actions: OriginDialogScope,
    properties: DialogProperties,
    dismissEnabled: Boolean,
    containerColor: Color,
    containerCorner: CornerSize,
    alignment: Alignment = Alignment.Center,
    panelModifier: Modifier = Modifier,
    boundedAlert: Boolean = false,
    content: @Composable OriginDialogScope.() -> Unit,
) {
    val motion = actions.motion
    Dialog(onDismissRequest = actions::dismiss, properties = properties) {
        val view = LocalView.current
        val window = remember(view) { checkNotNull(view.dialogWindow()) }
        var dimAmount by remember(window) { mutableFloatStateOf(0f) }
        DisposableEffect(window) {
            val attributes = window.attributes
            dimAmount = if (attributes.flags and FLAG_DIM_BEHIND != 0) attributes.dimAmount else 0f
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            window.clearFlags(FLAG_DIM_BEHIND)
            // 铺满全屏的弹窗自己画遮罩；系统栏不透明会在上下各留一条黑边（issue #149）。
            if (!properties.decorFitsSystemWindows) window.clearSystemBarColors()
            onDispose { }
        }
        DisposableEffect(window, properties.usePlatformDefaultWidth, properties.decorFitsSystemWindows) {
            // 给卡片留出可画到来源点的范围。内容仍按自身尺寸居中测量。
            window.setLayout(MATCH_PARENT, MATCH_PARENT)
            window.setWindowAnimations(0)
            updatePomodoroDialogContentSize(window.decorView, IntSize.Zero)
            onDispose { updatePomodoroDialogContentSize(window.decorView, null) }
        }
        if (!properties.decorFitsSystemWindows) ThemeSystemBars()
        RecordDialogLaunchTouches(window)
        val backOwner = remember(view) { checkNotNull(view.findViewTreeOnBackPressedDispatcherOwner()) }
        // 绑定 Dialog 自己的 dispatcher，让输入法先处理它的返回。
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides backOwner) {
            SystemBackProgress(motion.edge, properties.dismissOnBackPress && dismissEnabled,
                preview = motion.predictive && !motion.reducedMotion && !actions.isClosing,
                onCommit = actions::dismiss)
        }

        var rootPosition by remember { mutableStateOf(Offset.Unspecified) }
        var contentPosition by remember { mutableStateOf(Offset.Unspecified) }
        var contentSize by remember { mutableStateOf(Size.Zero) }
        val corner = with(LocalDensity.current) { containerCorner.toPx(contentSize, this).toDp() }
        val hasSource = motion.containerOrigin != null || motion.dialogOrigin.isSpecified
        fun usesCenteredFrame() = !hasSource || motion.reducedMotion
        // 无来源时，沿用遮罩的开合进度，让卡片以自身中心缩放。
        fun dialogProgress() = if (motion.reducedMotion) 1f else motion.shadeOpacity()
        fun centeredFrame() = centeredDialogFrame(dialogProgress(), motion.reducedMotion)
        fun visibleBounds(density: Density): Rect {
            if (!rootPosition.isSpecified || !contentPosition.isSpecified) return Rect.Zero
            val bounds = if (usesCenteredFrame()) centeredFrame().bounds(contentSize) else {
                val cornerPx = containerCorner.toPx(contentSize, density)
                val gestureCorner = with(density) { maxOf(cornerPx, 24.dp.toPx()) }
                motion.containerFrame(contentSize, contentPosition, cornerPx, gestureCorner).bounds
            }
            return bounds.translate(contentPosition - rootPosition)
        }
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .onGloballyPositioned {
                    rootPosition = it.localToScreen(Offset.Zero)
                }
                .blurredScrim(dimAmount, window, progress = ::dialogProgress)
                .onPreviewKeyEvent { actions.isClosing }
                .pointerInput(actions, properties.dismissOnClickOutside) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (actions.isClosing) {
                            down.consume()
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } else if (properties.dismissOnClickOutside && down.position !in visibleBounds(this)) {
                            down.consume()
                            val up = waitForUpOrCancellation(PointerEventPass.Initial)
                            if (up != null && up.position !in visibleBounds(this)) actions.dismiss()
                        }
                    }
                },
        ) {
            val safeArea = if (boundedAlert && !properties.decorFitsSystemWindows) {
                Modifier.safeDrawingPadding()
            } else Modifier
            val cardArea = if (boundedAlert) {
                Modifier.padding(24.dp).heightIn(max = maxHeight * .8f)
            } else Modifier
            Box(Modifier.fillMaxSize().then(safeArea), contentAlignment = alignment) {
                val transition = if (usesCenteredFrame()) {
                    Modifier.graphicsLayer {
                        val frame = centeredFrame()
                        scaleX = frame.scale
                        scaleY = frame.scale
                        alpha = frame.alpha
                    }
                } else Modifier.originContainer(motion, { contentPosition }, containerColor, corner)
                // 外边距在转场层外，点击判定和动效都只用实测卡片尺寸。
                Box(cardArea) {
                    Box(panelModifier.onGloballyPositioned {
                        contentPosition = it.localToScreen(Offset.Zero)
                        contentSize = it.size.toSize()
                        motion.containerReady = contentPosition.isSpecified && contentSize != Size.Zero
                        updatePomodoroDialogContentSize(window.decorView, it.size)
                    }.then(transition)) {
                        CompositionLocalProvider(LocalOriginDialogWindow provides window) { actions.content() }
                    }
                }
            }
        }
    }
}
