package cn.tonglu.app.data

import cn.tonglu.app.notify.ClassReminder
import cn.tonglu.app.ui.home.TodayScheduleFocus
import cn.tonglu.app.ui.home.todaySchedule
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeachingWeekTest {
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(year, month - 1, day, hour, minute, 0) }.timeInMillis

    private fun course(id: String, weekday: Int) = CourseDto(
        id = id,
        name = id,
        weekday = weekday,
        startPeriod = 1,
        endPeriod = 2,
        startWeek = 1,
        endWeek = 20,
    )

    @Test fun `没设开学日期时不限周次`() {
        // 场景：没有设置或无法解析开学日期，teachingWeek 返回 null，按不限周次表示（issue #158）
        val now = at(2026, 12, 24)
        assertNull(ScheduleText.teachingWeek(null, now))
        assertNull(ScheduleText.teachingWeek("", now))
        assertNull(ScheduleText.teachingWeek("不是日期", now))
    }

    @Test fun `开学前是第零周`() {
        // 场景：开学日期设在未来，还没开学时是第 0 周（issue #158）
        assertEquals(0, ScheduleText.teachingWeek("2027-03-01", at(2026, 12, 24)))
    }

    @Test fun `开学当周是第一周`() {
        // 场景：开学日期所在周就是第 1 周，下一周是第 2 周（issue #158）
        assertEquals(1, ScheduleText.teachingWeek("2026-09-01", at(2026, 8, 31)))
        assertEquals(1, ScheduleText.teachingWeek("2026-09-01", at(2026, 9, 6)))
        assertEquals(2, ScheduleText.teachingWeek("2026-09-01", at(2026, 9, 7)))
    }

    @Test fun `开学前不排课前提醒也不排实时活动`() {
        // 场景：开学日期是 2027-03-01，2026-12-24 周四开学前不排课前提醒也不排实时活动（issue #158）
        val thursday = course("高数", weekday = 4)
        val now = at(2026, 12, 24)
        assertTrue(ClassReminder.plan(listOf(thursday), "2027-03-01", 20, now).isEmpty())
        assertTrue(ClassReminder.plan(listOf(thursday), "2027-03-01", 20, now, includeStartsOnly = true).isEmpty())
    }

    @Test fun `开学前首页今日没有课`() {
        // 场景：开学日期在未来，首页今日卡片不显示课程（issue #158）
        val thursday = course("高数", weekday = 4)
        val result = todaySchedule(listOf(thursday), PeriodTable.DEFAULT, "2027-03-01", at(2026, 12, 24))
        assertEquals(TodayScheduleFocus.NoCourseToday, result.focus)
        assertTrue(result.finished.isEmpty())
        assertTrue(result.laterToday.isEmpty())
    }

    @Test fun `开学后课程照常`() {
        // 场景：开学后当天有课，首页今日卡片照常显示课程（issue #158）
        val monday = course("高数", weekday = 1)
        val result = todaySchedule(
            listOf(monday), PeriodTable.DEFAULT, "2027-03-01", at(2027, 3, 1, hour = 8, minute = 10),
        )
        val focus = result.focus as TodayScheduleFocus.Today
        assertEquals(monday, focus.course)
    }
}
