package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class QuizFloorHintTest {
    @Test
    fun `提示条文案优先级`() {
        // 场景：今日错题优先于考试，均无时提示下拉。
        val exam = FloorExam("马原", 2)
        assertEquals("3 道错题待复习", quizFloorHint(3, exam))
        assertEquals("马原 还有 2 天", quizFloorHint(0, exam))
        assertEquals("下拉进入刷题室", quizFloorHint(0, null))
    }

    @Test
    fun `首次引导只演示一次`() {
        // 场景：第一次打开首页领取演示，重进读取本机标记不再演示。
        var shown = false
        fun open() = claimFloorGuide(shown) { shown = true }
        assertTrue(open())
        assertFalse(open())
    }
}
