package cn.tonglu.app.notify

import cn.tonglu.app.data.CourseDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ClassReminderPlanTest {
    private fun at(month: Int, day: Int, hour: Int, minute: Int, second: Int = 0) =
        Calendar.getInstance().apply {
            clear()
            set(2026, month - 1, day, hour, minute, second)
        }.timeInMillis

    private fun course(name: String, weekday: Int = 1, week: Int = 1) = CourseDto(
        id = name, name = name, teacher = "刘老师", location = "实验楼",
        weekday = weekday, startPeriod = 1, endPeriod = 2, startWeek = week, endWeek = week,
    )

    @Test
    fun `空课表没有课前通知或实时活动`() {
        // 场景：访客尚未导入课程，启动和恢复前台时都没有需要展示的上课时间。
        val now = at(11, 2, 7, 0)
        assertTrue(ClassReminder.plan(emptyList(), null, 20, now).isEmpty())
        assertTrue(ClassReminder.plan(emptyList(), "2026-11-02", 0, now, includeStartsOnly = true).isEmpty())
    }

    @Test
    fun `同刻课程按输入顺序截取前二十四条且五分钟提醒不重复`() {
        // 场景：重叠课程的提前量正好五分钟，同刻保持原顺序，先取全部提前提醒，再取能排下的开始提醒。
        val courses = (1..13).map { course("课$it") }
        val alarms = ClassReminder.plan(courses, "2026-11-02", 5, at(11, 2, 7, 0))
        assertEquals(
            listOf("课1", "课2", "课3", "课4", "课5", "课6", "课7", "课8", "课9", "课10", "课11", "课12", "课13",
                "课1", "课2", "课3", "课4", "课5", "课6", "课7", "课8", "课9", "课10", "课11"),
            alarms.map { it.courseName },
        )
        assertEquals(ClassAlarm(at(11, 2, 7, 55), "课13", "实验楼", "刘老师", "08:00", "09:40", 5), alarms[12])
        assertEquals(ClassAlarm(at(11, 2, 8, 0), "课1", "实验楼", "刘老师", "08:00", "09:40", 0), alarms[13])
    }

    @Test
    fun `三秒内的上课时刻只留给实时活动`() {
        // 场景：距离上课正好三秒，普通提醒不再补发，实时活动仍能取得上课时刻。
        val courses = listOf(course("数学"))
        val now = at(11, 2, 7, 59, 57)
        assertTrue(ClassReminder.plan(courses, "2026-11-02", 20, now).isEmpty())
        assertEquals(
            listOf(ClassAlarm(at(11, 2, 8, 0), "数学", "实验楼", "刘老师", "08:00", "09:40", 0)),
            ClassReminder.plan(courses, "2026-11-02", 0, now, includeStartsOnly = true),
        )
    }

    @Test
    fun `次日课程的跨天提醒可以排在当天课程之前`() {
        // 场景：周二课程提前一天半小时提醒，比周一第一节的五分钟提醒更早。
        val courses = listOf(course("周一"), course("周二", weekday = 2))
        assertEquals(
            listOf(
                ClassAlarm(at(11, 2, 7, 30), "周二", "实验楼", "刘老师", "08:00", "09:40", 1470),
                ClassAlarm(at(11, 2, 7, 55), "周一", "实验楼", "刘老师", "08:00", "09:40", 5),
                ClassAlarm(at(11, 2, 8, 0), "周一", "实验楼", "刘老师", "08:00", "09:40", 0),
                ClassAlarm(at(11, 3, 7, 55), "周二", "实验楼", "刘老师", "08:00", "09:40", 5),
                ClassAlarm(at(11, 3, 8, 0), "周二", "实验楼", "刘老师", "08:00", "09:40", 0),
            ),
            ClassReminder.plan(courses, "2026-11-02", 1470, at(11, 2, 7, 0)),
        )
    }

    @Test
    fun `长假结束后的第一节课不在假期内提前通知`() {
        // 场景：周四课指定第四、第五周，国庆当天跳过，节后第一天只保留当天的两条提醒。
        val course = course("实验", weekday = 4).copy(weeks = listOf(4, 5))
        assertEquals(
            listOf(
                ClassAlarm(at(10, 8, 7, 55), "实验", "实验楼", "刘老师", "08:00", "09:40", 5),
                ClassAlarm(at(10, 8, 8, 0), "实验", "实验楼", "刘老师", "08:00", "09:40", 0),
            ),
            ClassReminder.plan(listOf(course), "2026-09-07", 600, at(9, 28, 12, 0)),
        )
    }

    @Test
    fun `排期包含第三十一天且作息缺失时只回退结束节次`() {
        // 场景：十一月二日排到十二月二日，超出窗口和缺少开始节次的课不排，缺少结束节次沿用第一节。
        val courses = listOf(
            course("窗口末日", weekday = 3, week = 5).copy(endPeriod = 30),
            course("超出窗口", weekday = 4, week = 5),
            course("开始节次缺失").copy(startPeriod = 30, endPeriod = 30),
        )
        assertEquals(
            listOf(ClassAlarm(at(12, 2, 8, 0), "窗口末日", "实验楼", "刘老师", "08:00", "08:45", 0)),
            ClassReminder.plan(courses, "2026-11-02", 0, at(11, 2, 7, 0), includeStartsOnly = true),
        )
    }
}
