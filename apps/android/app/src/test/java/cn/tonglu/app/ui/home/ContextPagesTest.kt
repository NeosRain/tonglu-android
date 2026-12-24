package cn.tonglu.app.ui.home

import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.exam.ExamEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ContextPagesTest {
    private val math = CourseDto("math", "高等数学", "刘老师", "3 教 201", 5, 1, 2, 1, 20)
    private val exam = ExamEvent("exam", "马原", date = "2026-12-20", pinned = true)
    private val periods = listOf(
        PeriodSlot(1, "08:00", "08:45"), PeriodSlot(2, "08:55", "09:35"), PeriodSlot(3, "19:00", "19:45"),
    )

    private fun friday(hour: Int, minute: Int) = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, 18, hour, minute)
    }.timeInMillis

    @Test fun `没有情境页时首页不显示情境卡`() {
        // 场景：晚八点后未导入课表且无其他情境，首页隐藏情境卡，编辑时保留占位（issue #058）
        val pages = contextPages(friday(21, 30), emptyList(), null, emptyList(), null)
        assertTrue(pages.isEmpty())
        assertEquals(ContextDisplay.Hidden, contextDisplay(pages, editing = false))
        assertEquals(ContextDisplay.Placeholder, contextDisplay(pages, editing = true))
    }

    @Test fun `未导入课表时仍显示空教室页`() {
        // 场景：晚间没有课程但有空教室数据，保留空教室且不生成明日导入提示（issue #058）
        val pages = contextPages(friday(21, 30), emptyList(), null, emptyList(), 0)
        assertEquals(listOf("空教室"), pages.map { it.kind.label })
        assertEquals(ContextDisplay.Pages, contextDisplay(pages, editing = false))
    }

    @Test fun `上课前30分钟显示下节课`() {
        // 场景：周五 7:48 打开首页，看到 12 分钟后的高数、地点、时间和老师。
        val page = contextPages(friday(7, 48), listOf(math), null, emptyList(), 42, periods).first()
        assertEquals("上课前", page.kind.label)
        assertEquals("高等数学 · 3 教 201", page.title)
        assertEquals("12 分钟后", page.hint)
        assertEquals("08:00–09:35 · 刘老师", page.detail)
    }

    @Test fun `课前半小时才进入提醒窗口`() {
        // 场景：8 点上课，7:29 仍显示空教室，7:30 开始提醒。
        fun first(minute: Int) = contextPages(friday(7, minute), listOf(math), null, emptyList(), 42).first().kind
        assertEquals(ContextKind.Classroom, first(29))
        assertEquals(ContextKind.Before, first(30))
    }

    @Test fun `上课中显示下课时间`() {
        // 场景：8:20 打开首页，按自定义作息显示高数的下课时间。
        val page = contextPages(friday(8, 20), listOf(math), null, emptyList(), 42, periods).first()
        assertEquals("上课中", page.kind.label)
        assertEquals("高等数学 · 3 教 201", page.title)
        assertEquals("09:35 下课", page.hint)
    }

    @Test fun `上课中也能滑到即将开始的下一节`() {
        // 场景：第一节仍在上，第二节还有 25 分钟，按优先级同时保留两节和空教室。
        val courses = listOf(math.copy(endPeriod = 1), math.copy(id = "english", name = "英语", startPeriod = 2))
        val pages = contextPages(friday(8, 30), courses, null, emptyList(), 42, periods)
        assertEquals(listOf("上课中", "上课前", "空教室"), pages.map { it.kind.label })
        assertEquals("英语 · 3 教 201", pages[1].title)
    }

    @Test fun `考试周晚上显示刷题`() {
        // 场景：21:30 有两天后正在备考的马原考试，展示刷题提醒。
        val page = contextPages(friday(21, 30), emptyList(), null, listOf(exam), null).first()
        assertEquals(ContextKind.Exam, page.kind)
        assertEquals("今晚刷 20 道马原", page.title)
        assertEquals("马原 还有 2 天", page.hint)
    }

    @Test fun `同时命中考试优先`() {
        // 场景：18:40 有即将开始的线代和两天后的考试，先刷题再看课。
        val algebra = math.copy(name = "线代", startPeriod = 3, endPeriod = 3)
        val pages = contextPages(friday(18, 40), listOf(algebra), null, listOf(exam), 0, periods)
        assertEquals(listOf("考试", "上课前", "空教室"), pages.map { it.kind.label })
    }

    @Test fun `超过7天不出考试页`() {
        // 场景：晚上仅有九天后、已归档或已过去的考试，不提示刷题。
        val exams = listOf(exam.copy(date = "2026-12-27"), exam.copy(archivedAt = 1L), exam.copy(date = "2026-12-17"))
        assertTrue(contextPages(friday(21, 30), emptyList(), null, exams, 42).none { it.kind == ContextKind.Exam })
    }

    @Test fun `傍晚六点开始提醒七天后的考试`() {
        // 场景：距考试刚好七天，18 点前无提醒，到点后展示。
        val exams = listOf(exam.copy(date = "2026-12-25"))
        fun first(hour: Int, minute: Int) = contextPages(friday(hour, minute), emptyList(), null, exams, 42).first().kind
        assertEquals(ContextKind.Classroom, first(17, 59))
        assertEquals(ContextKind.Exam, first(18, 0))
    }

    @Test fun `今天课已上完显示明日首节`() {
        // 场景：今天最后一节刚下课，明日首节排在空教室之前。
        val courses = listOf(math, math.copy(id = "art", name = "美术", weekday = 6))
        val page = contextPages(friday(9, 35), courses, null, emptyList(), 42, periods).first()
        assertEquals("明日首节", page.kind.label)
        assertEquals("美术 · 3 教 201", page.title)
    }

    @Test fun `明日放假不提示上课`() {
        // 场景：中秋前一天的课已上完，明天即使排课也显示放假。
        val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.SEPTEMBER, 24, 15, 0) }.timeInMillis
        val courses = listOf(math.copy(id = "thu", weekday = 4), math)
        assertEquals("明天放假", contextPages(now, courses, null, emptyList(), 42).first().title)
    }

    @Test fun `空闲时段显示空教室`() {
        // 场景：周六下午没有课，展示空闲数量，本校无数据时不出现空教室页。
        val now = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, 19, 14, 0) }.timeInMillis
        fun pages(count: Int?) = contextPages(now, emptyList(), null, emptyList(), count)
        assertEquals("空教室", pages(42).first().kind.label)
        assertEquals("42 间", pages(42).first().title)
        assertTrue(pages(null).none { it.kind == ContextKind.Classroom })
    }
}
