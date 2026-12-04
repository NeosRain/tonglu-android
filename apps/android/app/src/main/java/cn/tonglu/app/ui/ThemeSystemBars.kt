package cn.tonglu.app.ui

import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** 系统栏跟随应用主题；弹层使用自己的窗口，不能只改 Activity 的窗口。 */
@Composable
internal fun ThemeSystemBars(dark: Boolean = AppTheme.darkState, lightStatusIcons: Boolean = dark) {
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val dialogWindow = generateSequence(view.parent) { it.parent }
        .filterIsInstance<DialogWindowProvider>().firstOrNull()?.window
    var context = view.context
    while (context is ContextWrapper && context !is Activity) context = context.baseContext
    val window = dialogWindow ?: (context as? Activity)?.window ?: return
    val applyAppearance = {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !lightStatusIcons
            isAppearanceLightNavigationBars = !dark
        }
    }
    SideEffect { applyAppearance() }
    // 从系统安装页、设置页回来时重新应用，防止窗口恢复默认浅色标志。
    DisposableEffect(window, lifecycle, dark, lightStatusIcons) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) applyAppearance()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

/**
 * 没有顶栏的一级页面（「我的」等）向上滚动时的状态栏遮罩。
 *
 * 液态玻璃导航下页面铺到状态栏下面，列表内容会直接滑到时间和信号图标底下
 * （截图 09-me2）。这里把内容绘制裁到状态栏以下，状态栏区域自然露出页面
 * 底色 —— 不再额外铺一层色块，壁纸模式下也不会叠出比页面更深的色带。
 * 只影响绘制，不占位、不吃触摸。
 *
 * 非玻璃模式外层已经用 `safeDrawingPadding` 让出了状态栏；此时内容坐标本来
 * 就在状态栏下面，再裁一次会切掉页面标题，所以调用方要先判断页面是否真的
 * 铺到了状态栏下。高度传页面自己的安全区上边距（含刘海），不要只取 statusBars。
 */
@Composable
internal fun Modifier.statusBarScrim(height: Dp): Modifier {
    val heightPx = with(LocalDensity.current) { height.toPx() }
    if (heightPx <= 0f) return this
    return drawWithContent {
        clipRect(top = heightPx) { this@drawWithContent.drawContent() }
    }
}

/** 一级页顶栏首行统一高度。 */
internal val MainHeaderRowHeight = 52.dp

internal data class HeaderSearchColors(val fill: Color, val ink: Color)

internal fun headerSearchColors(header: Color, dark: Boolean): HeaderSearchColors {
    val fill = (if (dark) Color.Black else Color.White).copy(alpha = .14f)
    return HeaderSearchColors(fill, headerForeground(fill.compositeOver(header)))
}
