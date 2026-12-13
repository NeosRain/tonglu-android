package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.LaunchOriginTracker
import cn.tonglu.app.ui.tools.ToolDestination

internal fun homeClipTop(safeTop: Float, barBottom: Float, hidden: Float): Float =
    maxOf(safeTop, barBottom * (1f - hidden))

// 底栏使用不随翻页移动的视口，社区侧栏保留包含页头的独立合成层。
internal fun <T> mainBarSource(viewport: T, community: T, communityRail: Boolean): T =
    if (communityRail) community else viewport

internal class WidgetFrameInsets(editing: Boolean) {
    val control = 48
    val contentTop = if (editing) control else 0
    val side = if (editing) 8 else 0
    val bottom = side
}

internal fun backToWeek(selected: Int, current: Int?, select: ((Int) -> Unit)?): (() -> Unit)? {
    if (current == null || selected == current || select == null) return null
    return { select(current) }
}

internal val HomeWidgetId.tool: ToolDestination.Page?
    get() = when (this) {
        HomeWidgetId.Exams -> ToolDestination.Page.Exams
        HomeWidgetId.Classroom -> ToolDestination.Page.EmptyClassroom
        else -> null
    }

internal fun examSheetOffset(height: Float, progress: Float) = height * (1f - progress)

internal fun openHomeShortcut(
    destination: ToolDestination,
    tracker: LaunchOriginTracker,
    widget: ContainerOrigin?,
    open: () -> Unit,
) {
    // ToolTile 已登记图标，考试日历保留该来源，其他入口沿用整张快捷工具卡片。
    if (destination != ToolDestination.Page.Exams) widget?.let(tracker::arm)
    open()
}
