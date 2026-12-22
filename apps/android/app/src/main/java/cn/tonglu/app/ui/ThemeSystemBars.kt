package cn.tonglu.app.ui

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.WeakHashMap

private class SystemBarsOwner(var apply: () -> Unit = {})

// 同一窗口里后打开的页面排在后面，只有最后一个能改系统栏；它离开后由前一个恢复。
private val systemBarsOwners = WeakHashMap<Window, MutableList<SystemBarsOwner>>()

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
    val owner = remember { SystemBarsOwner() }
    val applyAppearance = {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !lightStatusIcons
            isAppearanceLightNavigationBars = !dark
        }
        Unit
    }
    DisposableEffect(window) {
        val owners = systemBarsOwners.getOrPut(window) { mutableListOf() }
        owners += owner
        onDispose {
            val wasTop = owners.lastOrNull() === owner
            owners -= owner
            if (wasTop) owners.lastOrNull()?.apply?.invoke()
        }
    }
    SideEffect {
        owner.apply = applyAppearance
        if (systemBarsOwners[window]?.lastOrNull() === owner) applyAppearance()
    }
    // 从系统安装页、设置页回来时重新应用，防止窗口恢复默认浅色标志。
    DisposableEffect(window, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && systemBarsOwners[window]?.lastOrNull() === owner) owner.apply()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
}

/** 一级页顶栏首行统一高度。 */
internal val MainHeaderRowHeight = 52.dp

internal data class HeaderSearchColors(val fill: Color, val ink: Color)

internal fun headerSearchColors(header: Color, dark: Boolean): HeaderSearchColors {
    val fill = (if (dark) Color.Black else Color.White).copy(alpha = .14f)
    return HeaderSearchColors(fill, headerForeground(fill.compositeOver(header)))
}
