package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddCourseGridTest {
    @Test fun 同一天拖选连续节次() {
        // 场景：周三从第 3 节拖到第 4 节，选中周三 3-4 节（12-12 条目 11）
        assertEquals(PeriodSelection(3, 3..4), CourseCell(3, 3).dragTo(CourseCell(3, 4)))
    }

    @Test fun 反向拖动也得到升序区间() {
        // 场景：周三从第 4 节往上拖到第 3 节，节次仍按升序保存（12-12 条目 11）
        assertEquals(PeriodSelection(3, 3..4), CourseCell(3, 4).dragTo(CourseCell(3, 3)))
    }

    @Test fun 拖选不跨天() {
        // 场景：周三第 3 节拖至周五第 6 节，只选周三的连续节次（12-12 条目 11）
        assertEquals(PeriodSelection(3, 3..6), CourseCell(3, 3).dragTo(CourseCell(5, 6)))
    }
}

class WeekPickerTest {
    @Test fun 快捷项生成周次() {
        // 场景：点击快捷项，替换为对应的学期周次（12-12 条目 11）
        assertEquals(listOf(1,3,5,7,9,11,13,15,17,19), WeekPreset.ODD.weeks)
        assertEquals(listOf(2,4,6,8,10,12,14,16,18,20), WeekPreset.EVEN.weeks)
        assertEquals(listOf(1,2,3,4,5,6,7,8,9,10), WeekPreset.FIRST.weeks)
        assertEquals(listOf(11,12,13,14,15,16,17,18,19,20), WeekPreset.SECOND.weeks)
        assertEquals((1..20).toList(), WeekPreset.ALL.weeks)
    }

    @Test fun 周次摘要文案() {
        // 场景：连续周次压缩成区间，零散周次用顿号隔开（12-12 条目 11）
        assertEquals("1–16 周", weekSummary((1..16).toList()))
        assertEquals("1、3、5 周", weekSummary(listOf(1,3,5)))
    }
}

class AddCourseFormTest {
    @Test fun 连续周用起止周保存() {
        // 场景：选择连续周次，沿用起止周和空明细的表示（12-12 条目 11）
        val request = PeriodSelection(3, 3..4).request("高数", "", "", listOf(3,4,5))
        assertEquals(3, request.startWeek)
        assertEquals(5, request.endWeek)
        assertEquals(emptyList<Int>(), request.weeks)
    }

    @Test fun 跳周保留明细() {
        // 场景：点选不连续周次，保存时不能补上中间停课周（12-12 条目 11）
        val request = PeriodSelection(3, 3..4).request("高数", "", "", listOf(1,3,5))
        assertEquals(listOf(1,3,5), request.weeks)
    }

    @Test fun 课程名为空不能保存() {
        // 场景：未填课程名或只输入空白，保存不可用（12-12 条目 11）
        assertFalse(canSaveCourse("", listOf(1)))
        assertFalse(canSaveCourse("  ", listOf(1)))
        assertTrue(canSaveCourse("高数", listOf(1)))
    }

    @Test fun 取消最后一周不能保存() {
        // 场景：取消最后一周，不能把空选择保存成每周上课（12-12 条目 11）
        assertFalse(canSaveCourse("高数", emptyList()))
    }
}
