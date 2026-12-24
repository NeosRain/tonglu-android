package cn.tonglu.app.ui.home

import androidx.compose.ui.geometry.Rect
import cn.tonglu.app.ui.containerEnter
import cn.tonglu.app.ui.containerExit
import cn.tonglu.app.ui.tools.ToolDestination
import org.junit.Assert.*
import org.junit.Test

class HomeIssuesTest {
    @Test fun `空教室和明天首节是两个组件`() {
        // 场景：空教室和明日首节默认都隐藏，分别加回后各占一张卡（issue #021、#131）
        val layout = HomeWidgetLayout.Default.add(HomeWidgetId.Classroom, "community_highlights")
            .add(HomeWidgetId.Tomorrow, "community_highlights")
        assertEquals(listOf("empty_classroom", "tomorrow_first"), layout.visibleKeys.drop(2).take(2))
    }

    @Test fun `旧排序迁移后两个组件都在`() {
        // 场景：旧组合在工具和课表之间时，恢复排序，两张卡都留在原位置（issue #021）
        val layout = HomeWidgetLayout.restore(listOf("tools", "home_quick_cards", "home_timetable"), emptySet())
        assertEquals(listOf("tools", "empty_classroom", "tomorrow_first", "home_timetable"), layout.order.take(4))
    }

    @Test fun `补入缺失的课表时不拆散旧组合`() {
        // 场景：旧顺序没有课表且组合排第二，恢复时在组合后补入课表（issue #021）
        val layout = HomeWidgetLayout.restore(listOf("tools", "home_quick_cards"), emptySet())
        assertEquals(listOf("tools", "empty_classroom", "tomorrow_first", "home_timetable"), layout.order.take(4))
    }

    @Test fun `隐藏过的组合不会重新出现`() {
        // 场景：旧组合已隐藏时，恢复后只添加空教室，首节仍隐藏（issue #021）
        val layout = HomeWidgetLayout.restore(listOf("home_quick_cards"), setOf("home_quick_cards"))
        assertTrue(layout.hidden.containsAll(listOf("empty_classroom", "tomorrow_first")))
        val added = layout.add(HomeWidgetId.fromKey("empty_classroom")!!)
        assertTrue("empty_classroom" in added.visibleKeys)
        assertFalse("tomorrow_first" in added.visibleKeys)
    }

    @Test fun `上滑时课表不进入状态栏区域`() {
        // 场景：上滑收完顶栏时，列表可见上沿仍在系统安全区以下（issue #018）
        assertEquals(72f, homeClipTop(72f, 216f, 1f), 0f)
    }

    @Test fun `首页顶栏半收起时文字不叠在搜索框下`() {
        // 场景：顶栏正在收起时，裁掉仍被顶栏覆盖的列表内容（issue #023）
        assertEquals(108f, homeClipTop(72f, 216f, .5f), 0f)
        assertEquals(216f, homeClipTop(72f, 216f, 0f), 0f)
    }

    @Test fun `翻页后底栏仍取固定视口`() {
        // 场景：翻页中的页面偏移半屏时，底栏采样仍以视口为准（issue #003）
        val viewport = Rect(0f, 0f, 1080f, 2400f)
        val page = Rect(540f, 0f, 1620f, 2400f)
        assertEquals(viewport, mainBarSource(viewport, page, communityRail = false))
        assertEquals(page, mainBarSource(viewport, page, communityRail = true))
    }

    @Test fun `编辑框给两个控件留出同一行和边距`() {
        // 场景：进入编辑时，两侧按钮在同一行，正文与虚线四边留空（issue #020）
        val frame = WidgetFrameInsets(editing = true)
        assertEquals(48, frame.contentTop)
        assertEquals(8, frame.side)
        assertEquals(8, frame.bottom)
        assertEquals(0, WidgetFrameInsets(editing = false).contentTop)
    }

    @Test fun `不在本周时显示回到本周`() {
        // 场景：本周、未设置学期和切换到别周时，仅别周有返回动作（issue #013）
        assertNull(backToWeek(15, 15) {})
        assertNull(backToWeek(19, null) {})
        assertNotNull(backToWeek(19, 15) {})
    }

    @Test fun `点回到本周后选中当前周`() {
        // 场景：在第十九周点回到本周，选中第十五周（issue #013）
        var selected = 19
        backToWeek(selected, 15) { selected = it }!!.invoke()
        assertEquals(15, selected)
    }

    @Test fun `点考试卡片进入考试日历`() {
        // 场景：点倒计时卡片，目标为完整考试日历（issue #019）
        assertEquals(ToolDestination.Page.Exams, HomeWidgetId.Exams.tool)
    }

    @Test fun `小组件返回时回到卡片原位`() {
        // 场景：从卡片展开后返回，收回整张卡片边界（issue #022）
        val card = Rect(24f, 400f, 1056f, 620f)
        val full = Rect(0f, 0f, 1080f, 2400f)
        val open = containerEnter(card, full, 32f, 0f, 1f, 1f, false)
        assertEquals(Rect(12f, 200f, 1068f, 1510f), containerExit(open, card, 32f, .5f, .5f, false).bounds)
        assertEquals(card, containerExit(open, card, 32f, 1f, 1f, false).bounds)
    }

    @Test fun `考试弹层从底部进出`() {
        // 场景：详情从底部打开，中途返回沿原路收到底部（issue #014）
        assertEquals(listOf(360f, 180f, 0f, 90f, 360f),
            listOf(0f, .5f, 1f, .75f, 0f).map { examSheetOffset(360f, it) })
    }
}
