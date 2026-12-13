package cn.tonglu.app.ui.home

import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.PeriodTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class TodayEmptyStateTest {
    private val monday = CourseDto(
        id = "math", name = "数学", weekday = 1, startPeriod = 1, endPeriod = 1, startWeek = 1, endWeek = 1,
    )

    @Test
    fun 今天课都上完() {
        // 场景：周一三节课都结束，查看今日，应同时显示完成状态和节数（#012）
        val state = at(listOf(monday, monday.copy(id = "b", startPeriod = 2, endPeriod = 2),
            monday.copy(id = "c", startPeriod = 3, endPeriod = 3)))!!
        assertEquals("今天的课都上完了", state.status)
        assertEquals("已上 3 节", state.finishedLabel)
    }

    @Test
    fun 今天没课明天有课() {
        // 场景：周一傍晚没有课，查看今日，应显示周二首课及距上课时间（#012）
        val first = monday.copy(weekday = 2)
        val state = at(listOf(first.copy(id = "later", startPeriod = 3, endPeriod = 3), first))!!
        assertEquals("今天没有课", state.status)
        assertEquals(first, state.nextCourse)
        assertEquals("明天 08:00 · 14 小时后", state.description)
    }

    @Test
    fun 跳过没课的明天() {
        // 场景：周六课上完且周日没课，查看今日，应跨教学周找到周一的课（#012）
        val next = monday.copy(startWeek = 2, endWeek = 2)
        val state = at(listOf(monday.copy(weekday = 6, id = "sat"), next), day = 12)!!
        assertEquals(next, state.nextCourse)
        assertEquals("周一 · 2 天后", state.description)
    }

    @Test
    fun 两周内没课() {
        // 场景：最近的课在第十五天，查看今日，应只提示近两周没有课（#012）
        val state = at(listOf(monday.copy(weekday = 2, startWeek = 3, endWeek = 3)))!!
        assertNull(state.nextCourse)
        assertEquals("近两周没有课", state.description)
    }

    @Test
    fun 第十四天仍显示下次课() {
        // 场景：第十四天才开课，查看今日，应包含查询末日（#012）
        val state = at(listOf(monday.copy(startWeek = 3, endWeek = 3)))!!
        assertEquals("周一 · 14 天后", state.description)
    }

    @Test
    fun 不再说明天没有课() {
        // 场景：晚八点后明天无课，分别查看有无已上课程的今日，均不应说明天没有课（#012）
        for (courses in listOf(listOf(monday), listOf(monday.copy(weekday = 3)))) {
            val state = at(courses, hour = 21)!!
            assertFalse(listOfNotNull(state.status, state.finishedLabel, state.description).any { "明天没有课" in it })
        }
    }

    @Test
    fun 有课时不显示空状态() {
        // 场景：今天还有待上课程，查看今日，应保留原高亮（#012）
        assertNull(at(listOf(monday), hour = 7))
    }

    @Test
    fun 假期跳过停课日() {
        // 场景：国庆节期间查看今日，应显示假期名并跳过假期内的课程（#012）
        val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.OCTOBER, 1, 18, 0) }.timeInMillis
        val courses = listOf(monday.copy(weekday = 5, endWeek = 2))
        val schedule = todaySchedule(courses, PeriodTable.DEFAULT, "2026-09-28", now)
        val state = todayEmptyState(schedule, courses, PeriodTable.DEFAULT, "2026-09-28", now, false)!!
        assertEquals("国庆节放假中", state.status)
        assertEquals("周五 · 8 天后", state.description)
    }

    @Test
    fun 学期结束保留提示() {
        // 场景：课程所属学期已结束，查看今日，应保留学期结束提示（#012）
        assertEquals("本学期已上完", at(listOf(monday), day = 14, semesterFinished = true)!!.status)
    }

    private fun at(courses: List<CourseDto>, day: Int = 7, hour: Int = 18, semesterFinished: Boolean = false): TodayEmptyState? {
        val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, 0) }.timeInMillis
        val schedule = todaySchedule(courses, PeriodTable.DEFAULT, "2026-12-07", now)
        return todayEmptyState(schedule, courses, PeriodTable.DEFAULT, "2026-12-07", now, semesterFinished)
    }
}
