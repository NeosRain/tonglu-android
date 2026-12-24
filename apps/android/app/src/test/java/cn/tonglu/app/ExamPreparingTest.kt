package cn.tonglu.app

import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.notify.IslandContent
import cn.tonglu.app.ui.home.ContextKind
import cn.tonglu.app.ui.home.contextPages
import cn.tonglu.app.ui.learning.FloorExam
import cn.tonglu.app.ui.learning.floorExams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExamPreparingTest {
    private val now = 1796954400000L // 2026-12-11 10:00 北京时间
    private val zone = TimeZone.getTimeZone("GMT+08:00")
    private val exam = ExamEvent(
        id = "exam",
        title = "英语四级",
        date = "2026-12-11",
        timeText = "10:00-12:00",
        category = ExamCategory.NATIONAL,
        pinned = true,
    )

    private fun evening(day: Int) = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, day, 21, 30)
    }.timeInMillis

    @Test fun `取消备考后不再有考试通知`() {
        // 场景：考试处于开考前 3 小时通知窗口内，取消备考后不再生成考试实时通知（issue #152）
        val active = exam
        assertNotNull(IslandContent.exam(active, now - 3_600_000L, zone))
        val cancelled = active.copy(pinned = false)
        assertNull(IslandContent.examWindow(cancelled, zone))
        assertNull(IslandContent.exam(cancelled, now - 3_600_000L, zone))
    }

    @Test fun `取消备考后情境卡没有考试页`() {
        // 场景：晚上有两天后的考试，取消备考后首页情境卡不再出现考试页（issue #152）
        val cancelled = exam.copy(date = "2026-12-20", pinned = false)
        val pages = contextPages(evening(18), emptyList(), null, listOf(cancelled), null)
        assertTrue(pages.none { it.kind == ContextKind.Exam })
    }

    @Test fun `取消备考后刷题室不列这门考试`() {
        // 场景：刷题室统计 14 天内的考试，取消备考后不再列出这门考试（issue #152）
        val today = ExamCountdown.dateToEpochDay("2026-12-18")!!
        val cancelled = exam.copy(date = "2026-12-20", pinned = false)
        assertTrue(floorExams(listOf(cancelled), today).isEmpty())
    }

    @Test fun `备考中的考试照常显示`() {
        // 场景：考试仍在备考中，首页倒计时卡片、情境卡、刷题室与实时通知都照常显示（issue #152）
        val upcoming = exam.copy(date = "2026-12-20")
        assertTrue(upcoming.preparing)
        assertEquals(listOf(upcoming), ExamCountdown.homeList(listOf(upcoming), now))
        val pages = contextPages(evening(18), emptyList(), null, listOf(upcoming), null)
        assertTrue(pages.any { it.kind == ContextKind.Exam })
        val today = ExamCountdown.dateToEpochDay("2026-12-18")!!
        assertEquals(listOf(FloorExam("英语四级", 2, "10:00-12:00")), floorExams(listOf(upcoming), today))
        assertNotNull(IslandContent.exam(upcoming.copy(date = "2026-12-11"), now - 3_600_000L, zone))
    }
}
