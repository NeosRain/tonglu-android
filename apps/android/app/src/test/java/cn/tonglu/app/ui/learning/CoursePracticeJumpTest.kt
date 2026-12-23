package cn.tonglu.app.ui.learning

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.data.coursebank.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CoursePracticeJumpTest {
    @get:Rule val compose = createComposeRule()
    private val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "practice-jump")

    @Before fun openPractice() {
        val questions = (1..409).map { CourseQuestion("q$it", "judge", "题干$it", judge = true) }
        val info = CourseBankInfo("local:rs", "遥感概论", "遥感概论", null, 0, 409,
            mapOf("judge" to 409), "", 0, 0, null, mine = true, starred = false)
        val saved = SavedBank(info, CourseBank(emptyList(), questions))
        compose.setContent { CoursePractice(store, saved, false, emptyList(), {}, resumeIndex = 17) {} }
        compose.onNodeWithText("第 18 / 409 题", substring = true).assertIsDisplayed()
    }

    private fun answerWrong() {
        compose.onNodeWithText("错").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("回答错误").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun 判断题对排在错上面且判分不变() {
        // 场景：issue #124，「对」应在「错」上方；本题答案是对，点「对」判为正确
        val right = compose.onNodeWithText("对").fetchSemanticsNode().positionInRoot.y
        val wrong = compose.onNodeWithText("错").fetchSemanticsNode().positionInRoot.y
        assertTrue(right < wrong)
        compose.onNodeWithText("对").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("回答正确").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, store.practice.attempts().first().chosen)
    }

    @Test fun 题目列表点第二十五题后翻到第二十五题且弹层关闭() {
        // 场景：顺序练习停在第 18 题，点列表第 25 行，弹层关闭并显示第 25 题（issue #086）
        compose.onNodeWithText("18/409").performClick()
        compose.onNodeWithText("25").assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText("题目列表").assertDoesNotExist()
        compose.onNodeWithText("第 25 / 409 题", substring = true).assertIsDisplayed()
        compose.onNodeWithText("题干25").assertIsDisplayed()
    }

    @Test fun 在做错筛选里点题跳到该题在本轮的位置() {
        // 场景：第 18 题做错后翻到第 19 题，点做错列表首行，应回到第 18 题（issue #086）
        answerWrong()
        compose.onNodeWithText("下一题").performClick()
        compose.onNodeWithText("19/409").performClick()
        compose.onNodeWithText("做错 1").performClick()
        compose.onNodeWithText("18").performTouchInput { click() }
        compose.onNodeWithText("题目列表").assertDoesNotExist()
        compose.onNodeWithText("第 18 / 409 题", substring = true).assertIsDisplayed()
    }

    @Test fun 跳转后上次练习记录为新题号() {
        // 场景：第 18 题已答，在未做列表点第 25 题，上次练习应记原题号 25（issue #086）
        answerWrong()
        assertEquals(18, store.lastPractice?.number)
        compose.onNodeWithText("18/409").performClick()
        compose.onNodeWithText("未做 408").performClick()
        compose.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasContentDescription("未做")))
            .performScrollToNode(hasText("25"))
        compose.onNodeWithText("25").performTouchInput { click() }
        compose.onNodeWithText("第 25 / 409 题", substring = true).assertIsDisplayed()
        compose.runOnIdle { assertEquals(25, store.lastPractice?.number) }
    }

    @Test fun 翻页手势未结束时选题仍跳到指定页() {
        // 场景：第 18 题横拖未松手，打开列表点第 25 题，原手势结束后应停在第 25 题（issue #086）
        val pager = compose.onNode(hasScrollToIndexAction())
        pager.performTouchInput {
            down(center)
            moveBy(Offset(-60f, 0f))
        }
        compose.onNodeWithText("18/409").performTouchInput {
            down(1, center)
            up(1)
        }
        compose.onNodeWithText("25").performTouchInput { click() }
        compose.onNodeWithText("题目列表").assertDoesNotExist()
        pager.performTouchInput { up() }
        compose.onNodeWithText("第 25 / 409 题", substring = true).assertIsDisplayed()
    }
}
