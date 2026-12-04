package cn.tonglu.app.ui.timetable

import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.ui.courseFallbackColor
import cn.tonglu.app.ui.coursePalette
import cn.tonglu.app.ui.whiteContrastOf
import org.junit.Assert.*
import org.junit.Test

class TimetableGlassTest {
    @Test fun `拖拽压平休息上方内部和下方坐标`() {
        val breaks = listOf(TimetableBreak(4, "午休"), TimetableBreak(8, "晚休"))
        assertEquals(300f, timetableDragY(300f, 76f, breaks, 22f), .001f)
        assertEquals(304f, timetableDragY(304f, 76f, breaks, 22f), .001f)
        assertEquals(304f, timetableDragY(310f, 76f, breaks, 22f), .001f)
        assertEquals(304f, timetableDragY(324f, 76f, breaks, 22f), .001f)
        assertEquals(304f, timetableDragY(326f, 76f, breaks, 22f), .001f)
        assertEquals(380f, timetableDragY(402f, 76f, breaks, 22f), .001f)
        assertEquals(608f, timetableDragY(641f, 76f, breaks, 22f), .001f)
        assertEquals(684f, timetableDragY(728f, 76f, breaks, 22f), .001f)
        // 自动滚动和指针移动合成后再映射，正反方向都不能多出休息高度。
        assertEquals(152f, timetableDragY(402f, 76f, breaks, 22f) - timetableDragY(228f, 76f, breaks, 22f), .001f)
        assertEquals(-152f, timetableDragY(228f, 76f, breaks, 22f) - timetableDragY(402f, 76f, breaks, 22f), .001f)
        assertEquals(-10f, timetableDragY(-10f, 76f, breaks, 22f), .001f)
        assertEquals(400f, timetableDragY(400f, 76f, emptyList(), 22f), .001f)
    }

    @Test fun `默认只有午休而非猜测第八节后晚休`() {
        assertEquals(listOf(TimetableBreak(4, "午休")), timetableBreaks(PeriodTable.DEFAULT))
        assertEquals(listOf(TimetableBreak(8, "晚休")), timetableBreaks(listOf(
            PeriodSlot(8, "16:15", "17:00"), PeriodSlot(9, "17:50", "18:35"))))
        assertTrue(timetableBreaks(listOf(PeriodSlot(1, "08:00", "08:45"), PeriodSlot(2, "09:34", "10:19"))).isEmpty())
    }

    @Test fun `跨休息块与后续行共用同一坐标`() {
        val breaks = timetableBreaks(PeriodTable.DEFAULT)
        assertEquals(326f, periodTop(5, 76f, breaks, 22f), 0.001f)
        assertEquals(174f, courseGridHeight(4, 5, 76f, breaks, 22f), 0.001f)
        assertEquals(76f, courseGridHeight(4, 4, 76f, breaks, 22f), 0.001f)
    }

    private fun timeOffset(now: Int): Float? {
        val slots = PeriodTable.DEFAULT
        return timetableTimeOffset(slots, 76f, timetableBreaks(slots), 22f, now)
    }

    @Test fun `节内插值从行顶开始并计入此前的午休高度`() {
        assertEquals(0f, timeOffset(480)!!, .001f)
        assertEquals(50.667f, timeOffset(510)!!, .001f)
        assertEquals(326f, timeOffset(800)!!, .001f)
        assertEquals(376.667f, timeOffset(830)!!, .001f)
    }

    @Test fun `课间与午休隐藏时间线`() {
        assertNull(timeOffset(525))
        assertNull(timeOffset(530))
        assertNull(timeOffset(755))
    }

    @Test fun `首节前隐藏时间线`() {
        assertNull(timeOffset(479))
    }

    @Test fun `末节下课时起隐藏时间线`() {
        assertNull(timeOffset(1150))
        assertNull(timeOffset(1151))
    }

    @Test fun `仅当周视图返回今天列`() {
        assertEquals(4, timetableTodayColumn(8, 8, 4))
        assertNull(timetableTodayColumn(7, 8, 4))
        assertNull(timetableTodayColumn(0, 8, 4))
        assertNull(timetableTodayColumn(0, null, 4))
    }

    @Test fun `不透明的课程序列色与兜底色均满足白字对比度`() {
        val colors = coursePalette + (0..720).map { courseFallbackColor(it) }
        colors.forEach { color ->
            assertEquals(1f, color.alpha, 0f)
            assertTrue("color=$color", whiteContrastOf(color) >= 4.5f)
        }
    }

    @Test fun `倒计时跨整点与开始结束边界`() {
        assertEquals("1 小时 5 分钟后", todayCourseTiming(605, 695, 540).countdown)
        assertEquals("5 分钟后", todayCourseTiming(605, 695, 600).countdown)
        assertEquals(TodayCourseState.Ongoing, todayCourseTiming(605, 695, 605).state)
        assertEquals("还剩 1 分钟下课", todayCourseTiming(605, 695, 694).countdown)
        assertEquals(TodayCourseState.Finished, todayCourseTiming(605, 695, 695).state)
        assertEquals(0, todayCourseTiming(605, 695, 800).remainingMinutes)
        assertTrue(listOf(480 to 525, 605 to 695).all { todayCourseTiming(it.first, it.second, 800).state == TodayCourseState.Finished })
    }

    @Test fun `分组取课程开始时间并保留未知作息`() {
        assertEquals(TodayCourseGroup.Morning, todayCourseTiming(719, 760, 600).group)
        assertEquals(TodayCourseGroup.Afternoon, todayCourseTiming(720, 800, 600).group)
        assertEquals(TodayCourseGroup.Evening, todayCourseTiming(1080, 1125, 600).group)
        assertEquals(TodayCourseState.Unknown, todayCourseTiming(null, null, 600).state)
    }
}
