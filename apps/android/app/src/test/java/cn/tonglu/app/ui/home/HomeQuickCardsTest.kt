package cn.tonglu.app.ui.home

import cn.tonglu.app.data.ClassroomBuildingResults
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.ClassroomRoom
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.ScheduleText
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeQuickCardsTest {
    private fun millis(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, 10, 0) }.timeInMillis

    private fun weekdayOf(millis: Long): Int =
        (Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

    private fun course(id: String, weekday: Int, startPeriod: Int) = CourseDto(
        id = id, name = id, weekday = weekday, startPeriod = startPeriod, endPeriod = startPeriod,
        startWeek = 1, endWeek = 20,
    )

    @Test fun picksTheEarliestCourseForTomorrow() {
        val now = millis(2026, 12, 15)
        val tomorrowWeekday = weekdayOf(ScheduleText.plusDays(now, 1))
        val result = tomorrowFirstLesson(
            listOf(course("晚课", tomorrowWeekday, 5), course("早课", tomorrowWeekday, 1), course("后天课", tomorrowWeekday % 7 + 1, 1)),
            termStart = null,
            now = now,
        )
        assertEquals("早课", result.course?.name)
        assertTrue(!result.holiday)
    }

    @Test fun holidayTomorrowHasNoFirstCourse() {
        val result = tomorrowFirstLesson(emptyList(), termStart = null, now = millis(2026, 9, 24))
        assertTrue(result.holiday)
        assertNull(result.course)
    }

    @Test fun countsDirectlyFreeAndLikelyFreeRooms() {
        val rooms = listOf(
            room("FREE"), room("LIKELY_FREE"), room("NO_SCHEDULE"), room("FREE", tags = listOf("LOCKED")),
        )
        assertEquals(2, classroomFreeCount(results(rooms, dayOver = false)))
    }

    @Test fun returnsNoCountWhenTheClassroomQueryHasNoCurrentPeriod() {
        assertNull(classroomFreeCount(results(emptyList(), dayOver = true)))
    }

    private fun results(rooms: List<ClassroomRoom>, dayOver: Boolean) = ClassroomResults(
        termCode = "2026-2027-1", week = 15, weekday = 3, from = 3, to = 3,
        outOfTerm = false, dayOver = dayOver,
        buildings = listOf(ClassroomBuildingResults("1", "一号楼", rooms)),
    )

    private fun room(status: String, tags: List<String>? = null) = ClassroomRoom(
        id = status, room = status, floor = 1, kind = null, roomType = null, tags = tags,
        note = null, status = status, freeUntil = null, warn = null,
    )
}
