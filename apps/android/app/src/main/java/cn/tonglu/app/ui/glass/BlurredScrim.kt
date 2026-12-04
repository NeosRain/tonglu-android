package cn.tonglu.app.ui.glass

import android.os.Build
import android.view.Window
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.EmphasizedAccelerate
import cn.tonglu.app.ui.EmphasizedDecelerate
import cn.tonglu.app.ui.OverlayMotion
import java.util.function.Consumer
import kotlin.math.roundToInt

// 同一个外观设置。模糊从 API 31 可用，导航栏的折射仍需要 API 33 的着色器。
internal val LocalGlassScrimEnabled = staticCompositionLocalOf { false }
internal val LocalScrimUnderlay = staticCompositionLocalOf<ScrimUnderlay?> { null }
internal val LocalPopupScrimUnderlay = staticCompositionLocalOf<ScrimUnderlay?> { null }

internal fun canBlurScrim(enabled: Boolean, sdk: Int): Boolean = enabled && sdk >= 31

internal fun scrimDimAmount(blurred: Boolean, dark: Boolean, fallback: Float): Float =
    if (blurred) if (dark) .50f else .35f else fallback

internal class ScrimUnderlay {
    private val effects = mutableStateListOf<State<() -> Float>>()

    fun progress(): Float = effects.maxOfOrNull { it.value() } ?: 0f
    fun add(effect: State<() -> Float>) { effects.add(effect) }
    fun remove(effect: State<() -> Float>) { effects.remove(effect) }
}

@ChecksSdkIntAtLeast(api = 31)
@Composable
private fun scrimBlurEnabled(): Boolean =
    canBlurScrim(LocalGlassScrimEnabled.current, Build.VERSION.SDK_INT)

@Composable
private fun AttachScrim(underlay: ScrimUnderlay, progress: () -> Float) {
    val latestProgress = rememberUpdatedState(progress)
    DisposableEffect(underlay) {
        underlay.add(latestProgress)
        onDispose { underlay.remove(latestProgress) }
    }
}

/** 用在同窗口的底层兄弟节点。零半径直接清除效果。 */
@Composable
internal fun Modifier.blurScrimUnderlay(progress: () -> Float, tintProgress: (() -> Float)? = null): Modifier {
    if (!scrimBlurEnabled()) return this
    val dim = scrimDimAmount(true, AppTheme.darkState, 0f)
    val tint = if (tintProgress != null) Modifier.drawWithContent {
        drawContent()
        val opacity = tintProgress()
        if (opacity > 0f) drawRect(Color.Black, alpha = dim * opacity)
    } else Modifier
    return then(tint).graphicsLayer {
        val radius = 24.dp.toPx() * progress()
        renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

@Composable
internal fun PopupScrim(expanded: Boolean) {
    val underlay = LocalPopupScrimUnderlay.current ?: return
    if (!scrimBlurEnabled()) return
    val progress = animateFloatAsState(
        if (expanded) 1f else 0f,
        tween(if (expanded) OverlayMotion.ENTER_MS else OverlayMotion.EXIT_MS,
            easing = if (expanded) EmphasizedDecelerate else EmphasizedAccelerate),
        label = "popup scrim",
    )
    AttachScrim(underlay) { progress.value }
}

@Composable
internal fun Modifier.blurredScrim(
    dimAmount: Float,
    window: Window? = null,
    underlay: ScrimUnderlay? = null,
    progress: () -> Float,
): Modifier {
    val enabled = scrimBlurEnabled()
    val blurred = when {
        !enabled -> false
        window != null -> WindowBackdropBlur(window, progress)
        underlay != null -> {
            AttachScrim(underlay, progress)
            true
        }
        else -> false
    }
    val dim = scrimDimAmount(blurred, AppTheme.darkState, dimAmount)
    return drawBehind { drawRect(Color.Black, alpha = dim * progress()) }
}

@RequiresApi(31)
@Composable
private fun rememberWindowBlurAvailable(manager: WindowManager): Boolean {
    var available by remember(manager) { mutableStateOf(manager.isCrossWindowBlurEnabled) }
    DisposableEffect(manager) {
        val listener = Consumer<Boolean> { available = it }
        manager.addCrossWindowBlurEnabledListener(listener)
        onDispose { manager.removeCrossWindowBlurEnabledListener(listener) }
    }
    return available
}

@Composable
internal fun rememberWindowScrimBlur(): Boolean {
    if (!scrimBlurEnabled()) return false
    val manager = LocalContext.current.getSystemService(WindowManager::class.java)
    return rememberWindowBlurAvailable(manager)
}

@RequiresApi(31)
@Composable
internal fun WindowBackdropBlur(window: Window, progress: () -> Float): Boolean {
    val available = rememberWindowBlurAvailable(window.windowManager)
    val latestProgress by rememberUpdatedState(progress)
    DisposableEffect(window) {
        onDispose { window.setScrimBlurRadius(0) }
    }
    val radiusPx = with(LocalDensity.current) { 24.dp.toPx() }
    LaunchedEffect(window, radiusPx, available) {
        // 由系统合成下层窗口，避免复制屏幕或重录 WebView 图层。
        snapshotFlow { if (available) (radiusPx * latestProgress()).roundToInt() else 0 }
            .collect { window.setScrimBlurRadius(it) }
    }
    return available
}

@RequiresApi(31)
private fun Window.setScrimBlurRadius(radius: Int) {
    val params = attributes
    val flags = if (radius > 0) params.flags or FLAG_BLUR_BEHIND else params.flags and FLAG_BLUR_BEHIND.inv()
    if (params.blurBehindRadius != radius || params.flags != flags) {
        params.blurBehindRadius = radius
        params.flags = flags
        attributes = params
    }
}
