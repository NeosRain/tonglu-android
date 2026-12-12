package cn.tonglu.app.data.school

import org.junit.Assert.*
import org.junit.Test

class VisitorModeTest {
    @Test fun `浏览本校不是访客`() {
        // 场景：浏览学校与账号归属一致，用户能正常发帖。
        assertFalse(isSchoolVisitor("mine", "mine"))
    }

    @Test fun `浏览别校是访客且不能发帖`() {
        // 场景：切换浏览其他学校，显示访客状态且阻止发帖。
        assertTrue(isSchoolVisitor("mine", "other"))
        assertEquals("只能在本校发帖", schoolPostRestriction("mine", "other"))
    }

    @Test fun `最近逛过最多保留5个且去重`() {
        // 场景：先后逛六所学校并再次访问其中一所，最近访问顺序正确且没有重复。
        val visits = "abcdefc".fold(emptyList<String>()) { history, id -> rememberSchoolVisit(history, id.toString()) }
        assertEquals(listOf("c", "f", "e", "d", "b"), visits)
    }
}
