package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.QuickChatItem
import cn.tonglu.app.data.school.CommunityScope
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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

    private fun header(
        schoolSelected: Boolean,
        range: CommunityScope = CommunityScope.PROVINCE,
        onHot: () -> Unit = {},
        onScope: (CommunityScope) -> Unit = {},
        onChangeSchool: () -> Unit = {},
    ) {
        compose.setContent {
            Column {
                CommunityChannelHeader(
                    search = "", onSearchChange = {}, onClear = {},
                    tab = CommunityHomeTab.Recommended, onSelect = {},
                    openSearch = {},
                    range = range, schoolSelected = schoolSelected, onScope = onScope,
                    onChangeSchool = onChangeSchool,
                    onHot = onHot, banner = null,
                    showAvatar = true, showNotifications = true,
                )
            }
        }
    }

    @Test fun 社区第二行是关注头条圈子和热榜() {
        // 场景：社区首页第二行左侧是关注头条圈子，右侧是火苗加热榜文字（issue #098）
        header(true)
        val following = compose.onNodeWithText("关注").fetchSemanticsNode().boundsInRoot
        val headlines = compose.onNodeWithText("头条").fetchSemanticsNode().boundsInRoot
        val circles = compose.onNodeWithText("圈子").fetchSemanticsNode().boundsInRoot
        val hot = compose.onNodeWithText("热榜").fetchSemanticsNode().boundsInRoot
        assertEquals(following.center.y, headlines.center.y, 1f)
        assertEquals(headlines.center.y, circles.center.y, 1f)
        assertEquals(circles.center.y, hot.center.y, 1f)
        assertTrue(following.right <= headlines.left && headlines.right <= circles.left)
        assertTrue(circles.right <= hot.left)
        compose.onNodeWithContentDescription("热榜").assertIsDisplayed()
        compose.onNodeWithContentDescription("搜索").assertDoesNotExist()
        compose.onNodeWithTag("CommunityScopeRow").assertDoesNotExist()
    }

    @Test fun 点击火焰图标触发热榜入口() {
        // 场景：第二行点击火苗热榜，触发独立页入口（issue #091）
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
        header(true, onScope = { selected = it })
        compose.onNodeWithTag("CommunityScopePicker").performClick()
        compose.onNodeWithText("本校").performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        assertEquals(CommunityScope.SCHOOL, selected)
    }

    @Test fun 从范围菜单切到辽宁后只看辽宁帖子范围() {
        // 场景：已选学校，从范围菜单切到辽宁，页面范围变为只看辽宁帖子（issue #098）
        var range by mutableStateOf(CommunityScope.SCHOOL)
        var selected: CommunityScope? = null
        compose.setContent {
            Column {
                CommunityChannelHeader(
                    search = "", onSearchChange = {}, onClear = {},
                    tab = CommunityHomeTab.Recommended, onSelect = {},
                    openSearch = {},
                    range = range, schoolSelected = true,
                    onScope = { selected = it; range = it },
                    onHot = {}, banner = null,
                    showAvatar = true, showNotifications = true,
                )
            }
        }
        compose.onNodeWithTag("CommunityScopePicker").performClick()
        compose.onNode(hasText("辽宁") and hasAnyAncestor(isPopup())).performClick()
        assertEquals(CommunityScope.PROVINCE, selected)
        assertEquals(CommunityScope.PROVINCE, range)
        assertEquals("province", range.query)
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNodeWithText("辽宁").assertIsDisplayed()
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
        val feed = QuickChatFeed("a", 3, emptyList())
        assertEquals("今日活跃 3 人", quickChatSummary(feed, 10))
    }

    @Test fun 到期瞬间隐藏旧消息() {
        // 场景：刷新尚未返回，消息恰好到期，摘要不再展示正文（issue #056）
        val feed = QuickChatFeed("a", 1, listOf(QuickChatItem("小林", "你好", 10)))
        assertEquals("今日活跃 1 人", quickChatSummary(feed, 10))
    }
}
