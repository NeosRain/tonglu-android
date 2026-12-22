package cn.tonglu.app.ui.profile

import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class ProfileActivityIdleTest {
    @get:Rule val compose = createComposeRule()
    private var active by mutableStateOf(false)
    private var sessionId by mutableStateOf("session")
    private var page = CompletableDeferred<List<ProfileActivityPost>>()
    private val spinner = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)

    private fun historyCard() {
        compose.setContent {
            val history = rememberProfileActivity(sessionId, active, ProfileActivityKind.History, 0) { cursor ->
                val posts = if (cursor == null) page.await() else emptyList()
                posts to "next".takeIf { posts.isNotEmpty() }
            }
            ProfileHistoryCard(history, {}, {})
        }
    }

    private fun post(title: String) = ProfileActivityPost(title, title, "正文", "同学", null, null, null)

    @Test fun 我的页没激活时不显示加载圈() {
        // 场景：我的页只在屏幕外预组合，浏览历史卡片不显示加载圈（issue #090）
        historyCard()
        compose.onNodeWithText("浏览历史").assertExists()
        compose.onNode(spinner).assertDoesNotExist()
    }

    @Test fun 我的页没激活时画面能静止() {
        // 场景：我的页没激活，手动推进几帧后不再有动画等待下一帧（issue #090）
        compose.mainClock.autoAdvance = false
        historyCard()
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        compose.runOnIdle {
            assertFalse(Recomposer.runningRecomposers.value.any { it.hasPendingWork })
            active = true
        }
        // 用真实加载圈作对照，避免时钟看不到动画时误判为静止。
        repeat(5) { compose.mainClock.advanceTimeByFrame() }
        compose.runOnIdle { assertTrue(Recomposer.runningRecomposers.value.any { it.hasPendingWork }) }
    }

    @Test fun 首次进入我的页先显示加载圈再显示历史() {
        // 场景：从首页首次切到我的页，请求期间显示加载圈，返回后显示历史（issue #090）
        historyCard()
        compose.runOnIdle { active = true }
        compose.onNode(spinner).assertIsDisplayed()
        compose.runOnIdle { page.complete(listOf(post("图书馆开放时间"))) }
        compose.onNodeWithText("图书馆开放时间").assertIsDisplayed()
        compose.onNode(spinner).assertDoesNotExist()
    }

    @Test fun 离开再回来时旧历史仍在且不回到加载圈() {
        // 场景：历史还有下一页，离开再回来，保留旧内容直到最新的第一页替换它（issue #090）
        active = true
        page.complete(listOf(post("旧记录")))
        historyCard()
        compose.onNodeWithText("旧记录").assertIsDisplayed()
        compose.runOnIdle { active = false }
        compose.onNodeWithText("旧记录").assertExists()
        compose.runOnIdle {
            page = CompletableDeferred()
            active = true
        }
        compose.onNodeWithText("旧记录").assertIsDisplayed()
        compose.onNode(spinner).assertDoesNotExist()
        compose.runOnIdle { page.complete(listOf(post("新记录"))) }
        compose.onNodeWithText("新记录").assertIsDisplayed()
        compose.onNodeWithText("旧记录").assertDoesNotExist()
    }

    @Test fun 从没加载过时不显示空历史文案() {
        // 场景：预组合时没有历史数据，直到首次请求成功返回空列表才显示空态（issue #090）
        historyCard()
        compose.onNodeWithText("还没有浏览记录").assertDoesNotExist()
        compose.runOnIdle { active = true }
        compose.onNodeWithText("还没有浏览记录").assertDoesNotExist()
        compose.runOnIdle { page.complete(emptyList()) }
        compose.onNodeWithText("还没有浏览记录").assertIsDisplayed()
    }

    @Test fun 首次加载中离开我的页会停止转圈() {
        // 场景：加载浏览历史的请求还没返回，切走我的页后加载圈消失（issue #090）
        active = true
        historyCard()
        compose.onNode(spinner).assertIsDisplayed()
        compose.runOnIdle { active = false }
        compose.onNode(spinner).assertDoesNotExist()
        compose.onNodeWithText("还没有浏览记录").assertDoesNotExist()
    }

    @Test fun 首次加载失败时能重试且不显示空历史() {
        // 场景：首次请求失败，卡片提示重试，重试成功后显示历史（issue #090）
        active = true
        page.completeExceptionally(java.io.IOException())
        historyCard()
        compose.onNodeWithText("还没有浏览记录").assertDoesNotExist()
        compose.runOnIdle { page = CompletableDeferred() }
        compose.onNodeWithText("重试").performClick()
        compose.onNode(spinner).assertIsDisplayed()
        compose.runOnIdle { page.complete(listOf(post("重试后的记录"))) }
        compose.onNodeWithText("重试后的记录").assertIsDisplayed()
    }

    @Test fun 切换会话后不保留上一账号的历史() {
        // 场景：旧会话已有历史，切换到新会话，请求期间不能看到上一账号的记录（issue #090）
        active = true
        page.complete(listOf(post("上一账号的记录")))
        historyCard()
        compose.onNodeWithText("上一账号的记录").assertIsDisplayed()
        compose.runOnIdle {
            page = CompletableDeferred()
            sessionId = "other"
        }
        compose.onNodeWithText("上一账号的记录").assertDoesNotExist()
        compose.onNode(spinner).assertIsDisplayed()
    }
}
