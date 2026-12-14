package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
