package cn.tonglu.app.ui

import cn.tonglu.app.data.CreateCourseRequest
import cn.tonglu.app.data.WeekSpec

internal data class PeriodSelection(val weekday: Int, val periods: IntRange)

internal fun PeriodSelection.request(name: String, location: String, teacher: String, weeks: List<Int>) =
    CreateCourseRequest(
        name = name.trim(),
        location = location.trim().ifBlank { null },
        teacher = teacher.trim().ifBlank { null },
        weekday = weekday,
        startPeriod = periods.first,
        endPeriod = periods.last,
        startWeek = weeks.first(),
        endWeek = weeks.last(),
        weeks = if (weeks.size == weeks.last() - weeks.first() + 1) emptyList() else weeks,
    )

internal data class CourseCell(val weekday: Int, val period: Int) {
    fun dragTo(end: CourseCell) = PeriodSelection(
        weekday, minOf(period, end.period)..maxOf(period, end.period),
    )
}

internal enum class WeekPreset(val label: String, val weeks: List<Int>) {
    ALL("全选", (1..20).toList()),
    ODD("单周", WeekSpec.build(WeekSpec.ODD, 1, 20)),
    EVEN("双周", WeekSpec.build(WeekSpec.EVEN, 1, 20)),
    FIRST("前半学期", (1..10).toList()),
    SECOND("后半学期", (11..20).toList()),
}

internal fun weekSummary(weeks: List<Int>): String =
    WeekSpec.describe(weeks).replace('-', '–').replace(',', '、')

internal fun canSaveCourse(name: String, weeks: List<Int>) =
    name.isNotBlank() && weeks.isNotEmpty()
