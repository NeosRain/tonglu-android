package cn.tonglu.app.ui.community

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.QuickChatItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp", application = android.app.Application::class)
class QuickChatPageTest {
    @get:Rule val compose = createComposeRule()
    private val feed = mutableStateOf(QuickChatFeed("a", 3, emptyList()))
    private val now = mutableStateOf(100L)

    private fun show(vararg items: QuickChatItem) {
        feed.value = feed.value.copy(items = items.toList())
        compose.setContent {
            QuickChatContent(feed.value, null, now.value, onBack = {}, onRefresh = {}) {
                throw java.io.IOException()
            }
        }
    }

    @Test fun `旧消息在上新消息在下，自己的在右边`() {
        // 场景：接口按新到旧返回，自己的气泡在右下，旧版缺少编号也能展示（issue #099）
        show(QuickChatItem("小王", "我到了", 300, mine = true), QuickChatItem("小林", "等你", 200))
        val old = compose.onNodeWithText("等你").fetchSemanticsNode().boundsInRoot
        val mine = compose.onNodeWithText("我到了").fetchSemanticsNode().boundsInRoot
        assertTrue(old.bottom <= mine.top && old.right < mine.left)
    }

    @Test fun `五十一个字不能发送，发送失败保留草稿`() {
        // 场景：超长时禁发，缩到五十个 Unicode 字符后发送失败仍保留原文（issue #099）
        show()
        val field = compose.onNode(hasSetTextAction())
        val draft = "🙂".repeat(50)
        field.performTextInput(draft + "字")
        compose.onNodeWithText("发送").assertIsNotEnabled()
        field.performTextReplacement(draft)
        compose.onNodeWithText("发送").assertIsEnabled().performClick()
        compose.onNodeWithText("快聊发送失败").assertIsDisplayed()
        field.assertTextEquals(draft)
    }

    @Test fun 到期的消息从页面消失() {
        // 场景：没有新响应，时钟刚好到期时气泡消失（issue #099）
        show(QuickChatItem("小林", "明天见", 101))
        compose.onNodeWithText("明天见").assertIsDisplayed()
        compose.runOnIdle { now.value = 101 }
        compose.onNodeWithText("明天见").assertDoesNotExist()
    }

    private fun message(i: Int) = QuickChatItem("同学", "消息$i", 1000L + i, id = i.toString())

    @Test fun `往上翻看时来了新消息，位置不跳`() {
        // 场景：翻到历史中间，新消息挤掉最旧一条时，阅读锚点不动（issue #099）
        show(*(50 downTo 1).map(::message).toTypedArray())
        compose.onNodeWithText("消息50").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        val anchor = compose.onNodeWithText("消息28")
        val before = anchor.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { feed.value = feed.value.copy(items = (51 downTo 2).map(::message)) }
        assertEquals(before, anchor.fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test fun 停在底部时跟随新消息() {
        // 场景：打开停在最新，收到新消息后仍能看到最新一条（issue #099）
        show(*(20 downTo 1).map(::message).toTypedArray())
        compose.onNodeWithText("消息20").assertIsDisplayed()
        compose.runOnIdle { feed.value = feed.value.copy(items = listOf(message(21)) + feed.value.items) }
        compose.onNodeWithText("消息21").assertIsDisplayed()
    }

    @Test fun 没有消息时显示空态() {
        // 场景：加载成功但无人发言，提示可以说第一句（issue #099）
        show()
        compose.onNodeWithText("还没有人说话，来说第一句吧").assertIsDisplayed()
    }

    @Test fun 加载失败后可以重试() {
        // 场景：首次加载失败，恢复连接后点重试，显示返回的消息（issue #099）
        val session = LocalSession("", "lin", "小林", "lin")
        var online = false
        compose.setContent {
            QuickChatPage(session, "a", true, {}, load = {
                if (!online) throw java.io.IOException()
                QuickChatFeed("a", 2, listOf(QuickChatItem("小张", "收到", System.currentTimeMillis() + 60_000)))
            }) { error("不应发送") }
        }
        compose.onNodeWithText("快聊刷新失败").assertIsDisplayed()
        compose.runOnIdle { online = true }
        compose.onNodeWithText("重试").performClick()
        compose.onNodeWithText("收到").assertIsDisplayed()
        compose.onNodeWithText("快聊刷新失败").assertDoesNotExist()
    }

    @Test fun 停留期间收到的消息退出后不算新消息() {
        // 场景：打开快聊页后同学又发来一条，页面刷新显示出来，离开后入口不应再提示新消息（issue #099）
        val session = LocalSession("", "lin", "小林", "lin")
        var items = emptyList<QuickChatItem>()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        compose.setContent { QuickChatPage(session, "a", true, {}, load = { QuickChatFeed("a", 1, items) }) { error("不应发送") } }
        compose.waitForIdle()
        Thread.sleep(20)
        val sentAt = System.currentTimeMillis()
        items = listOf(QuickChatItem("小张", "刚发的", sentAt + 86_400_000L))
        Thread.sleep(20)
        compose.mainClock.advanceTimeBy(5_100)
        compose.onNodeWithText("刚发的").assertIsDisplayed()
        val visited = context.quickChatVisits().getLong(session.quickChatOwner, 0L)
        assertEquals(0, quickChatUnread(items, visited, System.currentTimeMillis()))
    }
}
