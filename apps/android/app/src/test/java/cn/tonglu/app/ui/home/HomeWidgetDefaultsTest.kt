package cn.tonglu.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWidgetDefaultsTest {
    @Test
    fun `新用户首页只有情境卡一张空教室`() {
        // 场景：新用户打开首页，情境卡已含空教室，独立空教室卡默认隐藏（issue #131）
        val layout = HomeWidgetLayout.Default
        assertEquals(listOf(HomeTimetableKey, "context", "community_highlights", "tools"), layout.visibleKeys)
        assertTrue("empty_classroom" in layout.hidden)
    }

    @Test
    fun `用户自己加回的空教室卡保留`() {
        // 场景：用户手动把空教室卡加回首页，重读布局仍保留该卡（issue #131）
        val added = HomeWidgetLayout.Default.add(HomeWidgetId.Classroom)
        assertTrue("empty_classroom" in added.visibleKeys)
        assertEquals(added.visibleKeys, HomeWidgetLayout.restore(added.order, added.hidden).visibleKeys)
    }

    @Test
    fun `已排好的旧布局不变`() {
        // 场景：旧版已经排好且显示空教室卡的用户升级后布局保持不变（issue #131）
        val order = listOf(
            HomeTimetableKey, "context", "empty_classroom", "community_highlights", "tools",
            "exam_countdown", "tomorrow_first", "hitokoto", "diary",
        )
        val hidden = setOf("exam_countdown", "tomorrow_first", "hitokoto", "diary")
        val restored = HomeWidgetLayout.restore(order, hidden)
        assertEquals(listOf(HomeTimetableKey, "context", "empty_classroom", "community_highlights", "tools"),
            restored.visibleKeys)
    }
}
