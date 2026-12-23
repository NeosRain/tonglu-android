package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.listening.QuestionAttempt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** issue #121 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class ReviewBookPageTest {
    @get:Rule val compose = createComposeRule()
    private val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "review-book")
    private fun bank(id: String, course: String) = SavedBank(
        CourseBankInfo(id, course, course, null, 1, 2, emptyMap(), "", 0, 0, null, mine = true, starred = false),
        CourseBank(emptyList(), listOf("q1", "q2").map { CourseQuestion(it, "judge", "$course$it", judge = true) }))
    private val banks = listOf(bank("jl", "计量"), bank("rs", "遥感"))
    private val rows = listOf("jl", "rs").mapIndexed { i, id ->
        QuestionAttempt("a$id", "q1", "$id:q1", id, id, "course", 0, false, 1_000L + i)
    }
    private fun book() = ReviewBook.of(banks, rows, { if (it == "rs") setOf("q2") else emptySet() }, { emptySet() })

    @Test fun 默认重练全部错题也能只练一门课的收藏() {
        // 场景：打开就能重练全部错题；点遥感只剩一题；换到收藏再点遥感，只练这门课的收藏
        val started = mutableListOf<ReviewSet>()
        compose.setContent { ReviewBookPage(book(), ReviewTab.Wrong, {}, {}) { started += it } }
        compose.onNodeWithText("重练全部 2 道错题").performClick()
        compose.onNodeWithText("遥感 1").performClick()
        compose.onNodeWithText("练「遥感」1 道错题").performClick()
        compose.onNodeWithContentDescription("收藏 1").performClick()
        compose.onNodeWithText("练「遥感」1 道收藏").performClick()
        compose.runOnIdle {
            assertEquals(listOf(listOf("rs:q1", "jl:q1"), listOf("rs:q1"), listOf("rs:q2")),
                started.map { set -> set.saved.bank.questions.map { it.id } })
        }
    }

    @Test fun 没有题的分类说明怎么加入且不能开始() {
        // 场景：已掌握是空的，给出说明，按钮不可点
        compose.setContent { ReviewBookPage(book(), ReviewTab.Mastered, {}, {}, {}) }
        compose.onNodeWithText("错题重练答对后，会移到这里。").assertIsDisplayed()
        compose.onNodeWithText("再练全部 0 道已掌握").assertIsNotEnabled()
    }

    @Test fun 重练作答记回原题库且蒙对可加入可取消() {
        // 场景：跨题库重练第一题（遥感 q1）答对，记录写回遥感；点「蒙的」加入，再点取消；不改「继续上次」
        store.lastPractice = null
        val set = ReviewSet("重练错题", book().pick(ReviewTab.Wrong))
        compose.setContent { CoursePractice(store, set.saved, false, rows, {}, review = set) {} }
        compose.onNodeWithText("重练错题 · 第 1 / 2 题", substring = true).assertIsDisplayed()
        compose.onNodeWithText("对").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("回答正确").fetchSemanticsNodes().isNotEmpty() }
        val saved = store.practice.attempts().first()
        assertEquals("rs:q1", saved.questionKey)
        assertEquals("rs", saved.materialId)
        compose.onNodeWithText("蒙的，加入错题").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(setOf(saved.id), store.guessed("rs")) }
        compose.onNodeWithText("已加入错题").assertExists()
        compose.onNodeWithText("取消加入").performClick()
        compose.runOnIdle { assertEquals(emptySet<String>(), store.guessed("rs")); assertNull(store.lastPractice) }
    }

    @Test fun 答错提示已自动加入错题() {
        // 场景：普通刷题答错，结果卡写明已自动加入错题
        compose.setContent { CoursePractice(store, banks[0], false, emptyList(), {}, resumeIndex = 0) {} }
        compose.onNodeWithText("错").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("回答错误").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("已自动加入错题").assertExists()
    }
}
