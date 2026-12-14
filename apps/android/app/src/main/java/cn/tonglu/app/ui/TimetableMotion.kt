package cn.tonglu.app.ui

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.ui.glass.blurredScrim
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch

/**
 * 从首页卡片的实际位置展开，所有关闭入口都先缩回卡片，再移除窗口。
 * 课表只按全屏尺寸布局一次；逐帧变化留在绘制层，避免重排网格和周次 Pager。
 */
@Composable
internal fun AnimatedTimetableWindow(
    originBounds: Rect,
    returnBounds: Rect = originBounds,
    onDismiss: () -> Unit,
    foreground: (@Composable () -> Unit)? = null,
    content: @Composable (close: () -> Unit, dragHandle: Modifier) -> Unit,
) {
    val motion = remember { Animatable(0f) }
    val windowMotion = remember { TimetableWindowMotion() }
    val exit = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestReturnBounds by rememberUpdatedState(returnBounds)
    val density = LocalDensity.current
    val closeThreshold = with(density) { 72.dp.toPx() }
    var exitStart by remember { mutableStateOf<TimetableFrame?>(null) }
    var exitTarget by remember { mutableStateOf(Rect.Zero) }
    var opened by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var dragPixels by remember { mutableFloatStateOf(0f) }
    var windowHeight by remember { mutableFloatStateOf(1f) }

    fun displayedProgress() = (motion.value - dragFraction).coerceIn(0f, 1f)

    BindMainHeaderFade(windowMotion) {
        val start = exitStart
        if (start == null) sourceBarAlpha(displayedProgress())
        else 1f - start.alpha * targetAlpha(1f - exit.value)
    }

    val close: () -> Unit = {
        if (exitStart == null) {
            // 以图层最后应用的几何为准。提交手势时 raw 可能已经变了。
            exitStart = windowMotion.lastFrame
            exitTarget = latestReturnBounds
            // 满屏课表是「课表」tab 最常用的二级界面：BACK、下拉收起、关闭按钮全走这里。
            // 收起动画结束窗口移除后，紧跟着的快速点击会命中刚露出来的顶栏 → 先开冷却。
            OverlayDismissGuard.arm()
            scope.launch {
                if (exitStart != null) {
                    motion.stop()
                    exit.animateTo(1f, tween(OverlayMotion.CONTAINER_EXIT_MS, easing = FastOutSlowInEasing))
                }
                latestDismiss()
            }
        }
    }
    val latestClose by rememberUpdatedState(close)

    // 2026-10-06 补左滑跟手返回：满屏课表是 Dialog（独立 Window），系统预测性返回进不来，
    // 之前只有「下拖收起 / 点把手 / 返回键」三条路，左边缘横滑没有任何反馈。
    // 这里叠一层自识别拖动（与阅读器/书架同一套 OverlayMotion），提交后走上面同一条 close。
    val edgeBack = rememberEdgeBackState()
    val predictiveBack = OverlayMotion.enabledState
    val backProgress = rememberEdgeBackProgressState(edgeBack, holdOnCommit = true)
    LaunchedEffect(Unit) { edgeBack.onCommit = { latestClose() } }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        LaunchedEffect(windowMotion) {
            windowMotion.enter { duration ->
                motion.animateTo(1f, tween(duration, easing = FastOutSlowInEasing))
                opened = true
            }
        }
        SideEffect {
            // 系统的窗口淡入/淡出不能叠加在卡片动画上，也不能在收起前恢复默认遮罩。
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setWindowAnimations(0)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !AppTheme.darkState
            }
        }

        val dragHandle = Modifier.pointerInput(closeThreshold) {
            var accepted = false
            detectVerticalDragGestures(
                onDragStart = {
                    accepted = exitStart == null && motion.value >= 0.999f && !motion.isRunning
                    dragPixels = 0f
                },
                onDragEnd = {
                    if (accepted) {
                        if (dragPixels >= closeThreshold) latestClose()
                        else scope.launch {
                            val start = displayedProgress()
                            dragFraction = 0f
                            motion.snapTo(start)
                            motion.animateTo(1f, tween(OverlayMotion.SETTLE_MS, easing = FastOutSlowInEasing))
                        }
                    }
                    accepted = false
                },
                onDragCancel = {
                    if (accepted) scope.launch {
                        val start = displayedProgress()
                        dragFraction = 0f
                        motion.snapTo(start)
                        motion.animateTo(1f, tween(OverlayMotion.SETTLE_MS, easing = FastOutSlowInEasing))
                    }
                    accepted = false
                },
            ) { change, amount ->
                if (accepted) {
                    change.consume()
                    dragPixels = (dragPixels + amount).coerceAtLeast(0f)
                    dragFraction = (dragPixels / windowHeight.coerceAtLeast(closeThreshold * 4)).coerceAtMost(0.45f)
                }
            }
        }

        Box(
            Modifier.fillMaxSize()
                .onSizeChanged { windowHeight = it.height.toFloat() }
                .drawWithContent {
                    drawContent()
                    windowMotion.onDrawn()
                }
                .blurredScrim(.10f, view.dialogWindow()) {
                    exitStart?.let { it.scrim * (1f - exit.value) } ?: displayedProgress()
                },
        ) {
            Box(
                Modifier.fillMaxSize()
                    .edgeSwipeBack(edgeBack, enabled = predictiveBack && foreground == null)
                    .graphicsLayer {
                        val frame = exitStart?.returnTo(exitTarget, exit.value) ?: timetableFrame(
                            displayedProgress(), if (opened) latestReturnBounds else originBounds,
                            size, backProgress.value, edgeBack.fromLeft,
                        ).also { windowMotion.lastFrame = it }
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = frame.bounds.width / size.width
                        scaleY = frame.bounds.height / size.height
                        translationX = frame.bounds.left
                        translationY = frame.bounds.top
                        shape = RoundedCornerShape(frame.corner)
                        clip = true
                        alpha = frame.alpha
                    },
            ) {
                content(close, dragHandle)
            }
            if (foreground != null) {
                TimetableAppearanceInDialogWindow(foreground)
            }
        }
    }
}

/** 从已有独立窗口进入设置页时，共用窗口并在退出后交还系统栏。 */
@Suppress("DEPRECATION")
@Composable
internal fun TimetableAppearanceInDialogWindow(content: @Composable () -> Unit) {
    val view = LocalView.current
    val window = remember(view) { checkNotNull(view.dialogWindow()) }
    DisposableEffect(window, view) {
        val statusColor = window.statusBarColor
        val navigationColor = window.navigationBarColor
        val navigationContrast = Build.VERSION.SDK_INT >= 29 && window.isNavigationBarContrastEnforced
        val statusContrast = Build.VERSION.SDK_INT >= 29 && window.isStatusBarContrastEnforced
        val controller = WindowCompat.getInsetsController(window, view)
        val lightNavigation = controller.isAppearanceLightNavigationBars
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        onDispose {
            window.statusBarColor = statusColor
            window.navigationBarColor = navigationColor
            if (Build.VERSION.SDK_INT >= 29) {
                window.isNavigationBarContrastEnforced = navigationContrast
                window.isStatusBarContrastEnforced = statusContrast
            }
            controller.isAppearanceLightNavigationBars = lightNavigation
        }
    }
    ThemeSystemBars()
    val backOwner = remember(view) { checkNotNull(view.findViewTreeOnBackPressedDispatcherOwner()) }
    CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides backOwner, content = content)
}
