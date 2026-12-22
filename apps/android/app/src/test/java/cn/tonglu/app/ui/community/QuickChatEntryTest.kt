package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.QuickChatItem
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.school.CommunityScope
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h640dp", application = android.app.Application::class)
class QuickChatEntryTest {
    @get:Rule val compose = createComposeRule()
    private val account = LocalSession("", "lin", "小林", "lin")
    private val session = mutableStateOf<LocalSession?>(account)
    private val school = mutableStateOf<String?>("a")
    private val range = mutableStateOf(CommunityScope.SCHOOL)
    private val restriction = mutableStateOf<String?>(null)
    private val search = mutableStateOf("")
    private val opened = mutableStateOf<CommunityDestination?>(null)
    private val sample = QuickChatFeed("a", 3, listOf(QuickChatItem("小张", "早上好", System.currentTimeMillis() + 86_399_000)))

    private fun show() {
        compose.setContent {
            val page = opened.value
            if (page is CommunityDestination.QuickChat) {
                QuickChatPage(account, page.schoolId, true, { opened.value = null }, { sample }) { error("不应发送") }
            } else {
                val entry = rememberQuickChatEntry(
                    session.value, school.value, restriction.value, range.value.query, visible = true, refresh = 0,
                    load = { sample }, navigate = { opened.value = it },
                )
                Column { CircleHeader(0, false, {}, search.value, entry) }
            }
        }
    }

    @Test fun `圈子页顶部显示入口，点按打开快聊页`() {
        // 场景：已登录本校用户，在我加入的上方看到摘要与新消息，点按进入校园快聊页（issue #099）
        show()
        val entry = compose.onNodeWithText("校园快聊")
        val joined = compose.onNodeWithText("我加入的")
        assertTrue(entry.fetchSemanticsNode().boundsInRoot.bottom <= joined.fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithText("小张：早上好").assertIsDisplayed()
        compose.onNodeWithText("1 条新").assertIsDisplayed()
        entry.performClick()
        compose.onNodeWithText("# 校园快聊").assertIsDisplayed()
        compose.onNodeWithText("早上好").assertIsDisplayed()
    }

    @Test fun 上次打开时间按账号隔离() {
        // 场景：打开快聊后返回，本人不再看见旧提醒，换账号后仍能看到该条新消息（issue #099）
        show()
        compose.onNodeWithText("校园快聊").performClick()
        compose.onNodeWithText("# 校园快聊").assertIsDisplayed()
        compose.runOnIdle { opened.value = null }
        compose.onNodeWithText("小张：早上好").assertIsDisplayed()
        compose.onNodeWithText("1 条新").assertDoesNotExist()
        compose.runOnIdle { session.value = LocalSession("", "wang", "小王", "wang") }
        compose.onNodeWithText("1 条新").assertIsDisplayed()
    }

    @Test fun `没有登录、没有学校或范围是辽宁时不显示入口`() {
        // 场景：缺少任一本校发布条件或正在搜索时，入口不可见（issue #099）
        session.value = null
        show()
        val entry = compose.onNodeWithText("校园快聊")
        entry.assertDoesNotExist()
        compose.runOnIdle { session.value = account; school.value = null }
        entry.assertDoesNotExist()
        compose.runOnIdle { school.value = "a"; range.value = CommunityScope.PROVINCE }
        entry.assertDoesNotExist()
        compose.runOnIdle { range.value = CommunityScope.SCHOOL; restriction.value = "逛别校" }
        entry.assertDoesNotExist()
        compose.runOnIdle { restriction.value = null; search.value = "学习" }
        entry.assertDoesNotExist()
        compose.runOnIdle { search.value = "" }
        entry.assertIsDisplayed()
    }
}
