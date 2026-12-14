package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.nav.MainTab

internal val PageGutter = 16.dp

internal fun nowLineSpans(
    left: Float, right: Float, covered: List<ClosedFloatingPointRange<Float>>,
): List<ClosedFloatingPointRange<Float>> = buildList {
    var cursor = left
    for (span in covered.sortedBy { it.start }) {
        if (span.start >= right) break
        if (cursor < span.start) add(cursor..span.start)
        cursor = maxOf(cursor, span.endInclusive)
    }
    if (cursor < right) add(cursor..right)
}

internal val NavigationFadeHeight = 24.dp

// 渐变只占胶囊上方的过渡带，胶囊两侧和系统手势区均为实色。
internal fun navigationScrimHeight(clearance: Dp) = clearance + NavigationFadeHeight

internal fun mainStatusFill(tab: MainTab, wallpaper: Boolean, surface: Color): Color =
    if (wallpaper && tab != MainTab.Books && tab != MainTab.Community) Color.Transparent else surface

internal fun bottomBarScrim(wallpaperActive: Boolean, canvas: Color): List<Color> =
    if (wallpaperActive) emptyList() else listOf(Color.Transparent, canvas)

internal fun fabVisible(previousOffset: Int, offset: Int, current: Boolean): Boolean = when {
    offset > previousOffset -> false
    offset < previousOffset -> true
    else -> current
}

// 用展开程度表示同一条时间轴：返回时从 1 走回 0。
internal fun targetAlpha(progress: Float): Float = (progress / .3f).coerceIn(0f, 1f)

internal fun sourceBarAlpha(progress: Float): Float = 1f - targetAlpha(progress)

internal data class CoursePopupStyle(val fill: Color, val showSnapshot: Boolean)

internal fun coursePopupStyle(header: Color?, surface: Color) =
    CoursePopupStyle(header ?: surface, showSnapshot = header == null)
