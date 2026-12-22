package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.Column
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.notifications.NotificationBell
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.QuickChatItem
import cn.tonglu.app.data.school.CommunityScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class CommunityHeaderCompactTest {
    @get:Rule val compose = createComposeRule()

    private fun header(schoolSelected: Boolean, onHot: () -> Unit = {}, onScope: (CommunityScope) -> Unit = {}) {
        compose.setContent {
            Column {
                CommunityChannelHeader(
                    search = "", onSearchChange = {}, onClear = {},
                    tab = CommunityHomeTab.Recommended, onSelect = {},
                    notifications = { NotificationBell(0, true, AppColors.TextPrimary) {} }, openSearch = {},
                    range = CommunityScope.PROVINCE, schoolSelected = schoolSelected, onScope = onScope,
                    onHot = onHot, banner = null,
                )
            }
        }
    }

    @Test fun 头条和范围及铃铛从左到右同排居中() {
        // 场景：打开社区首页，频道和范围及铃铛共用一行（issue #056）
        header(true)
        val tab = compose.onNodeWithText("头条").fetchSemanticsNode().boundsInRoot
        val picker = compose.onNodeWithTag("CommunityScopePicker").assertHeightIsEqualTo(32.dp)
            .fetchSemanticsNode().boundsInRoot
        val bell = compose.onNodeWithContentDescription("消息中心").assertWidthIsEqualTo(32.dp)
            .assertHeightIsEqualTo(32.dp).fetchSemanticsNode().boundsInRoot
        assertEquals(tab.center.y, picker.center.y, 1f)
        assertEquals(tab.center.y, bell.center.y, 1f)
        assertTrue(tab.right <= picker.left && picker.right <= bell.left)
        compose.onNodeWithTag("CommunityScopeRow").assertDoesNotExist()
    }

    @Test fun 点击火焰图标触发热榜入口() {
        // 场景：头条频道点击火焰图标，触发独立页入口（issue #091）
        var opened = false
        header(true, onHot = { opened = true })
        compose.onNodeWithContentDescription("热榜").performClick()
        assertTrue(opened)
    }

    @Test fun 未选学校时菜单列出两项但只有辽宁可选() {
        // 场景：未选学校，展开范围菜单，本校禁用且辽宁可选（issue #056）
        header(false)
        compose.onNodeWithTag("CommunityScopePicker").performClick()
        compose.onNodeWithText("本校").assertIsNotEnabled()
        compose.onNode(hasText("辽宁") and hasAnyAncestor(isPopup())).assertIsEnabled()
    }

    @Test fun 选过学校可切回本校并关闭菜单() {
        // 场景：已选学校，点击本校，回传范围并收起菜单（issue #056）
        var selected: CommunityScope? = null
        header(true) { selected = it }
        compose.onNodeWithTag("CommunityScopePicker").performClick()
        compose.onNodeWithText("本校").performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        assertEquals(CommunityScope.SCHOOL, selected)
    }

    @Test fun 状态恢复后快聊仍然展开() {
        // 场景：展开快聊后重建界面，输入框仍可见（issue #056）
        val restoration = StateRestorationTester(compose)
        restoration.setContent { QuickChatContent(null, null, 0L) { error("不应发送") } }
        compose.onNodeWithTag("QuickChatCollapsed").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    @Test fun 快聊默认收起且展开输入后可收起再继续() {
        // 场景：默认无输入框，点开写草稿再收起，重新展开保留草稿（issue #056）
        compose.setContent { QuickChatContent(null, null, 0L) { error("不应发送") } }
        val bar = compose.onNodeWithTag("QuickChatCollapsed")
        val field = compose.onNode(hasSetTextAction())
        bar.assertIsDisplayed()
        field.assertDoesNotExist()
        bar.performClick()
        field.performTextInput("你好")
        compose.onNodeWithContentDescription("收起快聊").performClick()
        bar.assertIsDisplayed()
        field.assertDoesNotExist()
        bar.performClick()
        field.assertTextEquals("你好")
    }
}

class QuickChatSummaryTest {
    @Test fun 取最新一条消息() {
        // 场景：快聊有多条未过期消息，摘要显示最新昵称和正文（issue #056）
        val feed = QuickChatFeed("a", 2, listOf(QuickChatItem("小林", "你好", 30), QuickChatItem("小张", "早", 20)))
        assertEquals("小林：你好", quickChatSummary(feed, 10))
    }

    @Test fun 空列表显示活跃人数() {
        // 场景：快聊还没有消息，摘要显示当日活跃人数（issue #056）
        assertEquals("今日活跃 3 人", quickChatSummary(QuickChatFeed("a", 3, emptyList()), 10))
    }

    @Test fun 到期瞬间隐藏旧消息() {
        // 场景：刷新尚未返回，消息恰好到期，摘要不再展示正文（issue #056）
        val feed = QuickChatFeed("a", 1, listOf(QuickChatItem("小林", "你好", 10)))
        assertEquals("今日活跃 1 人", quickChatSummary(feed, 10))
    }
}
