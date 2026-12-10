package cn.tonglu.app.ui.home

import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.ui.timetable.TodayCourseState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TodayScheduleTest {
    private val mondayFirst = course("monday-first", 1, 1)
    private val mondayLater = course("monday-later", 1, 3)
    private val tuesdayFirst = course("tuesday-first", 2, 2)
    private val schedule = listOf(mondayLater, tuesdayFirst, mondayFirst)

    @Test
    fun countdownUsesWholeHoursStartingAtSixtyMinutes() {
        val countdown = todayCourseCountdown(95, ongoing = false)!!
        assertEquals(1, countdown.value)
        assertEquals("小时后上课", countdown.unit.label)
        assertEquals(countdown, todayCourseCountdown(60, ongoing = false))
    }

    @Test
    fun upcomingCountdownUsesMinutesBelowOneHour() {
        val countdown = todayCourseCountdown(59, ongoing = false)!!
        assertEquals(59, countdown.value)
        assertEquals("分钟后上课", countdown.unit.label)
    }

    @Test
    fun ongoingCountdownUsesMinutesEvenWhenOverOneHour() {
        val countdown = todayCourseCountdown(75, ongoing = true)!!
        assertEquals(75, countdown.value)
        assertEquals("分钟后下课", countdown.unit.label)
    }

    @Test
    fun tomorrowCountdownUsesConfiguredStartTimeAcrossMidnight() {
        val result = at(
            hour = 20, minute = 45, courses = listOf(tuesdayFirst),
            periods = listOf(PeriodSlot(2, "07:10", "07:55")),
        )
        val focus = result.focus as TodayScheduleFocus.Tomorrow
        assertEquals(625, focus.remainingMinutes)
        val countdown = todayCourseCountdown(focus.remainingMinutes, ongoing = false)!!
        assertEquals(10, countdown.value)
        assertEquals("小时后上课", countdown.unit.label)
    }

    @Test
    fun unknownTimeOmitsTomorrowCountdown() {
        val untimed = tuesdayFirst.copy(endPeriod = 12)
        val focus = at(hour = 20, courses = listOf(untimed)).focus as TodayScheduleFocus.Tomorrow
        assertEquals(untimed, focus.firstCourse)
        assertNull(todayCourseCountdown(focus.remainingMinutes, ongoing = false))
    }

    @Test
    fun courseProgressUsesElapsedMinutesAsFractionOfDuration() {
        assertEquals(0.07f, todayCourseProgress(480, 580, 487))
    }

    @Test
    fun courseProgressIsZeroAtAndBeforeTheStart() {
        assertEquals(0f, todayCourseProgress(480, 580, 480))
        assertEquals(0f, todayCourseProgress(480, 580, 479))
    }

    @Test
    fun courseProgressIsOneAtAndAfterTheEnd() {
        assertEquals(1f, todayCourseProgress(480, 580, 580))
        assertEquals(1f, todayCourseProgress(480, 580, 581))
    }

    @Test
    fun courseProgressRequiresBothEndpoints() {
        assertNull(todayCourseProgress(null, 580, 487))
        assertNull(todayCourseProgress(480, null, 487))
    }

    @Test
    fun courseProgressRequiresPositiveDuration() {
        assertNull(todayCourseProgress(480, 480, 487))
        assertNull(todayCourseProgress(580, 480, 487))
    }

    @Test
    fun beforeClassShowsEarliestCourseAndCountdown() {
        val result = at(hour = 7, minute = 50)
        val focus = result.focus as TodayScheduleFocus.Today
        assertEquals(mondayFirst, focus.course)
        assertEquals(TodayCourseState.Upcoming, focus.timing.state)
        assertEquals(10, focus.timing.remainingMinutes)
        assertTrue(result.finished.isEmpty())
        assertEquals(listOf(mondayLater), result.laterToday)
    }

    @Test
    fun betweenClassesShowsNextAndCompletedCourses() {
        val result = at(hour = 8, minute = 45)
        val focus = result.focus as TodayScheduleFocus.Today
        assertEquals(mondayLater, focus.course)
        assertEquals(85, focus.timing.remainingMinutes)
        assertEquals(listOf(mondayFirst), result.finished)
    }

    @Test
    fun startingBellMakesCourseCurrentAndCountsDownToItsEnd() {
        val focus = at(hour = 8).focus as TodayScheduleFocus.Today
        assertEquals(mondayFirst, focus.course)
        assertEquals(TodayCourseState.Ongoing, focus.timing.state)
        assertEquals(45, focus.timing.remainingMinutes)
    }

    @Test
    fun afterLastClassShowsTomorrowWithoutWaitingUntilEvening() {
        val result = at(hour = 10, minute = 55)
        assertEquals(tuesdayFirst, (result.focus as TodayScheduleFocus.Tomorrow).firstCourse)
        assertEquals(listOf(mondayFirst, mondayLater), result.finished)
    }

    @Test
    fun classlessDaySwitchesToTomorrowAtEightInTheEvening() {
        val onlyTomorrow = listOf(tuesdayFirst)
        assertEquals(TodayScheduleFocus.NoCourseToday, at(hour = 19, minute = 59, courses = onlyTomorrow).focus)
        assertEquals(tuesdayFirst, (at(hour = 20, courses = onlyTomorrow).focus as TodayScheduleFocus.Tomorrow).firstCourse)
    }

    @Test
    fun eveningCourseStillTakesPriorityAfterEight() {
        val late = course("late", 1, 11)
        val result = at(hour = 20, minute = 10, courses = listOf(late, tuesdayFirst),
            periods = PeriodTable.DEFAULT + PeriodSlot(11, "20:00", "20:45"))
        val focus = result.focus as TodayScheduleFocus.Today
        assertEquals(late, focus.course)
        assertEquals(35, focus.timing.remainingMinutes)
    }

    @Test
    fun sundayUsesNextTeachingWeekForMonday() {
        val firstWeekOnly = mondayFirst.copy(weeks = listOf(1))
        val secondWeekOnly = mondayLater.copy(weeks = listOf(2))
        val result = at(day = 13, hour = 20, courses = listOf(firstWeekOnly, secondWeekOnly))
        assertEquals(secondWeekOnly, (result.focus as TodayScheduleFocus.Tomorrow).firstCourse)
    }

    @Test
    fun classlessDayBeforeEveningShowsNoCourseToday() {
        val result = at(day = 9, hour = 12, courses = listOf(course("thursday", 4, 1)))
        assertEquals(TodayScheduleFocus.NoCourseToday, result.focus)
        assertTrue(result.finished.isEmpty())
    }

    @Test
    fun tomorrowWithoutClassesDoesNotSkipAhead() {
        val wednesday = course("wednesday", 3, 1)
        val result = at(hour = 12, courses = listOf(mondayFirst, wednesday))
        assertEquals(TodayScheduleFocus.Tomorrow(null, null), result.focus)
    }

    @Test
    fun holidayCoursesStayOutOfTheCurrentAndTomorrowHighlights() {
        val scheduledToday = course("holiday-today", 4, 1)
        val scheduledTomorrow = course("holiday-tomorrow", 5, 1)
        val result = todaySchedule(listOf(scheduledToday, scheduledTomorrow), PeriodTable.DEFAULT, "2026-09-28",
            time(1, 20, 0, Calendar.OCTOBER))
        assertEquals(TodayScheduleFocus.Tomorrow(null, null), result.focus)
        assertEquals(listOf(scheduledToday), result.holidayCourses)
        assertTrue(result.finished.isEmpty())
    }

    @Test
    fun courseWithoutAPeriodTimeIsNotCountedAsFinished() {
        val untimed = course("untimed", 1, 12)
        val result = at(hour = 17, courses = listOf(mondayFirst, untimed))
        assertEquals(listOf(mondayFirst), result.finished)
        assertEquals(listOf(untimed), result.untimed)
    }

    @Test
    fun finishedTimedCoursesShowTomorrowEvenWhenAnUntimedCourseRemains() {
        val untimed = course("untimed", 1, 12)
        val result = at(hour = 8, minute = 45, courses = listOf(mondayFirst, untimed, tuesdayFirst))
        assertEquals(tuesdayFirst, (result.focus as TodayScheduleFocus.Tomorrow).firstCourse)
        assertEquals(listOf(mondayFirst), result.finished)
        assertEquals(listOf(untimed), result.untimed)
    }

    private fun at(day: Int = 7, hour: Int, minute: Int = 0, courses: List<CourseDto> = schedule,
        periods: List<PeriodSlot> = PeriodTable.DEFAULT): TodaySchedule =
        todaySchedule(courses, periods, "2026-12-07", time(day, hour, minute))

    private fun time(day: Int, hour: Int, minute: Int, month: Int = Calendar.DECEMBER): Long =
        Calendar.getInstance().apply { clear(); set(2026, month, day, hour, minute) }.timeInMillis

    private fun course(id: String, day: Int, period: Int) = CourseDto(
        id = id, name = id, weekday = day, startPeriod = period, endPeriod = period, startWeek = 1, endWeek = 16,
    )
}
