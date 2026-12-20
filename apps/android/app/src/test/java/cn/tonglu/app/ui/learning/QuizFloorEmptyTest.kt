package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class QuizFloorEmptyTest {
    @Test
    fun `没登录或没题库时给出下一步`() {
        // 场景：未登录先登录，登录后无题库给找题库入口，已有下载不显示空卡（issue #061）
        assertEquals("去登录", floorEmptyAction(signedIn = false, hasBanks = false)?.title)
        assertEquals("按课程找题库", floorEmptyAction(signedIn = true, hasBanks = false)?.title)
        assertNull(floorEmptyAction(signedIn = true, hasBanks = true))
    }
}
