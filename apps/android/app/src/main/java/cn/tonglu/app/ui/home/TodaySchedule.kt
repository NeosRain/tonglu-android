package cn.tonglu.app.ui.home

import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.Holidays
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.ScheduleBoard
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.ui.timetable.TodayCourseState
import cn.tonglu.app.ui.timetable.TodayCourseTiming
import cn.tonglu.app.ui.timetable.todayCourseTiming
import java.util.Calendar

internal sealed interface TodayScheduleFocus {
    data class Today(val course: CourseDto, val timing: TodayCourseTiming, val overlapping: List<CourseDto>) : TodayScheduleFocus
    data object NoCourseToday : TodayScheduleFocus
    data class Tomorrow(val firstCourse: CourseDto?, val remainingMinutes: Int?) : TodayScheduleFocus
}

internal data class TodaySchedule(
    val focus: TodayScheduleFocus,
    val finished: List<CourseDto>,
    val laterToday: List<CourseDto>,
    val untimed: List<CourseDto>,
    val holidayCourses: List<CourseDto>,
    val holiday: Holidays.HolidaySpan?,
)

internal data class TodayEmptyState(
    val status: String?,
    val finishedLabel: String?,
    val nextCourse: CourseDto?,
    val description: String,
)

internal fun todayEmptyState(
    schedule: TodaySchedule,
    courses: List<CourseDto>,
    periods: List<PeriodSlot>,
    termStart: String?,
    now: Long,
    semesterFinished: Boolean,
): TodayEmptyState? {
    if (schedule.focus is TodayScheduleFocus.Today || courses.isEmpty()) return null
    val status = when {
        semesterFinished -> "本学期已上完"
        schedule.holiday != null -> "${schedule.holiday.name}放假中"
        schedule.untimed.isNotEmpty() -> null
        schedule.finished.isNotEmpty() -> "今天的课都上完了"
        else -> "今天没有课"
    }
    val finishedLabel = if (schedule.finished.isEmpty() || status == null) null else "已上 ${schedule.finished.size} 节"
    for (offset in 1..14) {
        val day = ScheduleText.plusDays(now, offset)
        if (Holidays.isHoliday(day)) continue
        val course = ScheduleBoard.ofDay(courses, ScheduleText.weekdayOf(day), ScheduleText.weekOf(termStart, day))
            .firstOrNull() ?: continue
        val description = if (offset == 1) {
            val slot = periods.firstOrNull { it.period == course.startPeriod }
            if (slot == null) "明天" else {
                val start = ScheduleText.atMinuteOfDay(day, PeriodTable.parseMinutes(slot.start))
                val minutes = ((start - now + 59_999L) / 60_000L).toInt()
                val gap = if (minutes < 60) ScheduleBoard.gapText(minutes) else "${minutes / 60} 小时后"
                "明天 ${slot.start} · $gap"
            }
        } else "${ScheduleText.shortWeekday(course.weekday)} · $offset 天后"
        return TodayEmptyState(status, finishedLabel, course, description)
    }
    return TodayEmptyState(status, finishedLabel, null, "近两周没有课")
}

internal fun todayCourseProgress(start: Int?, end: Int?, now: Int): Float? {
    if (start == null || end == null || end <= start) return null
    return (now.coerceIn(start, end) - start).toFloat() / (end - start)
}

internal enum class TodayCountdownUnit(val label: String, val minutes: Int) {
    HoursToStart("小时后上课", 60),
    MinutesToStart("分钟后上课", 1),
    MinutesToEnd("分钟后下课", 1),
}

internal data class TodayCourseCountdown(val value: Int, val unit: TodayCountdownUnit)

internal fun todayCourseCountdown(remainingMinutes: Int?, ongoing: Boolean): TodayCourseCountdown? {
    if (remainingMinutes == null) return null
    val unit = when {
        ongoing -> TodayCountdownUnit.MinutesToEnd
        remainingMinutes >= 60 -> TodayCountdownUnit.HoursToStart
        else -> TodayCountdownUnit.MinutesToStart
    }
    return TodayCourseCountdown(remainingMinutes / unit.minutes, unit)
}

internal fun todaySchedule(
    courses: List<CourseDto>,
    periods: List<PeriodSlot>,
    termStart: String?,
    now: Long,
): TodaySchedule {
    val clock = Calendar.getInstance().apply { timeInMillis = now }
    val weekday = (clock.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
    val minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE)
    val holiday = Holidays.holidayAt(now)
    val today = ScheduleBoard.ofDay(courses, weekday, ScheduleText.weekOf(termStart, now))
    val slots = periods.associateBy { it.period }
    val timings = if (holiday == null) today.associateWith { course ->
        todayCourseTiming(
            slots[course.startPeriod]?.let { PeriodTable.parseMinutes(it.start) },
            slots[course.endPeriod]?.let { PeriodTable.parseMinutes(it.end) },
            minute,
        )
    } else emptyMap()
    val finished = timings.filterValues { it.state == TodayCourseState.Finished }.keys.toList()
    val untimed = timings.filterValues { it.state == TodayCourseState.Unknown }.keys.toList()
    val current = timings.entries.firstOrNull { it.value.state == TodayCourseState.Ongoing }
    val next = timings.entries.firstOrNull { it.value.state == TodayCourseState.Upcoming }
    val main = current ?: next
    val focus = when {
        main != null -> {
            val sameTime = timings.filter { (course, timing) ->
                timing.state == main.value.state && (current != null || course.startPeriod == main.key.startPeriod)
            }.keys.toList()
            TodayScheduleFocus.Today(main.key, main.value, sameTime)
        }
        finished.isNotEmpty() ||
            ((today.isEmpty() || holiday != null) && minute >= 20 * 60) -> {
            val tomorrow = ScheduleText.plusDays(now, 1)
            val first = if (Holidays.isHoliday(tomorrow)) null else ScheduleBoard.ofDay(
                courses, weekday % 7 + 1, ScheduleText.weekOf(termStart, tomorrow),
            ).firstOrNull()
            val remainingMinutes = first?.let { course ->
                val start = slots[course.startPeriod]?.start?.let(PeriodTable::parseMinutes)
                val end = slots[course.endPeriod]?.end?.let(PeriodTable::parseMinutes)
                if (start == null || end == null || end <= start) null else {
                    val startTime = ScheduleText.atMinuteOfDay(tomorrow, start)
                    ((startTime - now + 59_999L) / 60_000L).toInt()
                }
            }
            TodayScheduleFocus.Tomorrow(first, remainingMinutes)
        }
        else -> TodayScheduleFocus.NoCourseToday
    }
    val laterToday = timings.filter { (course, timing) ->
        timing.state == TodayCourseState.Upcoming &&
            (current != null || course.startPeriod != next?.key?.startPeriod)
    }.keys.toList()
    return TodaySchedule(focus, finished, laterToday, untimed, if (holiday != null) today else emptyList(), holiday)
}
