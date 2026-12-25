package cn.tonglu.app.ui.timetable

import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable

internal data class TimetableBreak(val afterPeriod: Int, val label: String)

/** 只压缩长休息，短课间仍沿用原来的等高节次。 */
internal fun timetableBreaks(slots: List<PeriodSlot>): List<TimetableBreak> =
    slots.sortedBy { it.period }.zipWithNext().mapNotNull { (left, right) ->
        val end = PeriodTable.parseMinutes(left.end)
        if (PeriodTable.parseMinutes(right.start) - end >= 50) {
            TimetableBreak(left.period, if (end < 15 * 60) "午休" else "晚休")
        } else null
    }

internal fun timetableRowHeight(cellHeight: Int, expanded: Boolean): Int =
    if (expanded) cellHeight + 20 else cellHeight

internal fun periodTop(period: Int, rowHeight: Float, breaks: List<TimetableBreak>, breakHeight: Float): Float =
    (period - 1) * rowHeight + breaks.count { it.afterPeriod < period } * breakHeight

/** 跨休息的课程包含休息高度，尾端的休息留给独立胶囊。 */
internal fun courseGridHeight(start: Int, end: Int, rowHeight: Float, breaks: List<TimetableBreak>, breakHeight: Float): Float =
    (end - start + 1) * rowHeight + breaks.count { it.afterPeriod in start until end } * breakHeight

internal fun timetableTodayColumn(displayedWeek: Int, currentWeek: Int?, weekday: Int): Int? =
    weekday.takeIf { displayedWeek > 0 && displayedWeek == currentWeek }

/** 只在节次的 `[开始, 结束)` 内插值；此前的休息条仍计入行顶坐标。 */
internal fun timetableTimeOffset(slots: List<PeriodSlot>, rowHeight: Float, breaks: List<TimetableBreak>,
    breakHeight: Float, now: Int): Float? {
    for (slot in slots) {
        val start = PeriodTable.parseMinutes(slot.start)
        val end = PeriodTable.parseMinutes(slot.end)
        if (now in start until end) {
            val top = periodTop(slot.period, rowHeight, breaks, breakHeight)
            return top + rowHeight * (now - start) / (end - start)
        }
    }
    return null
}

internal enum class TodayCourseState(val label: String) {
    Upcoming("未开始"), Ongoing("进行中"), Finished("已结束"), Unknown("时间待定")
}
internal enum class TodayCourseGroup(val label: String) { Morning("上午"), Afternoon("下午"), Evening("晚上"), Unknown("时间待定") }
internal data class TodayCourseTiming(val state: TodayCourseState, val remainingMinutes: Int?, val group: TodayCourseGroup) {
    val countdown: String get() = when (state) {
        TodayCourseState.Upcoming -> remainingMinutes!!.let { if (it >= 60) "${it / 60} 小时 ${it % 60} 分钟后" else "$it 分钟后" }
        TodayCourseState.Ongoing -> "还剩 $remainingMinutes 分钟下课"
        else -> state.label
    }
}

/** 结束边界采用半开区间，铃响时立刻进入已结束状态。 */
internal fun todayCourseTiming(start: Int?, end: Int?, now: Int): TodayCourseTiming {
    val group = when {
        start == null -> TodayCourseGroup.Unknown
        start < 12 * 60 -> TodayCourseGroup.Morning
        start < 18 * 60 -> TodayCourseGroup.Afternoon
        else -> TodayCourseGroup.Evening
    }
    return when {
        start == null || end == null || end <= start -> TodayCourseTiming(TodayCourseState.Unknown, null, group)
        now < start -> TodayCourseTiming(TodayCourseState.Upcoming, start - now, group)
        now < end -> TodayCourseTiming(TodayCourseState.Ongoing, end - now, group)
        else -> TodayCourseTiming(TodayCourseState.Finished, 0, group)
    }
}

/** 反向压平休息条；条内两侧边缘映射到同一个节次边界，避免拖动多算一节。 */
internal fun timetableDragY(y: Float, rowHeight: Float, breaks: List<TimetableBreak>, breakHeight: Float): Float {
    var removed = 0f
    breaks.sortedBy { it.afterPeriod }.forEach { rest ->
        val top = rest.afterPeriod * rowHeight + removed
        if (y < top) return y - removed
        if (y <= top + breakHeight) return rest.afterPeriod * rowHeight
        removed += breakHeight
    }
    return y - removed
}
