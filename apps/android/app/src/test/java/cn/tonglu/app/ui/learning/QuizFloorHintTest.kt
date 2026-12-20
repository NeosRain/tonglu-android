package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class QuizFloorHintTest {
    @Test
    fun `提示条文案优先级`() {
        // 场景：错题与考试同时存在时优先显示错题，否则显示 14 天内的考试（issue #061）
        val exam = FloorExam("马原", 2)
        assertEquals("3 道错题待复习", quizFloorHint(3, exam))
        assertEquals("马原 还有 2 天", quizFloorHint(0, exam))
        assertEquals("马原 还有 14 天", quizFloorHint(0, FloorExam("马原", 14)))
    }

    @Test
    fun `没有错题和考试时右侧留空`() {
        // 场景：没有错题也没有 14 天内的考试，右侧不再重复下拉提示（issue #061）
        assertNull(quizFloorHint(0, null))
        assertNull(quizFloorHint(0, FloorExam("马原", 15)))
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
