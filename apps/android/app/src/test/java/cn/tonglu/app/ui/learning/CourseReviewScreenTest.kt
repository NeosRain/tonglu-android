package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.data.coursebank.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CourseReviewScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun open() {
        val questions = (1..20).map { CourseQuestion("s$it", "judge", "判断题干$it", judge = true) } +
            (1..20).map { CourseQuestion("e$it", "short", "简答题干$it", reference = "答案") }
        val info = CourseBankInfo("b1", "遥感概论", "遥感概论", null, 1, 40, mapOf("judge" to 20, "short" to 20),
            "", 0, 0, null, mine = true, starred = false)
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "review")
        compose.setContent { CourseUpload(store, "遥感概论", SavedBank(info, CourseBank(emptyList(), questions)), {}) {} }
    }

    @Test fun 点简答只看简答题() {
        // 场景：校对页 20 道判断后接 20 道简答，点「简答 20」后首题就是第 21 题（issue #097）
        open()
        compose.onNodeWithText("判断题干1").assertIsDisplayed()
        compose.onNodeWithText("简答 20").performClick()
        compose.onNodeWithText("简答题干1").assertIsDisplayed()
        compose.onNodeWithText("第 21 题 · 简答").assertIsDisplayed()
        compose.onNodeWithText("判断题干1").assertDoesNotExist()
    }

    @Test fun 从题目列表选题跳到那一题() {
        // 场景：打开题目列表点「判断题干9」，弹层关闭，校对页滚到第 9 题（issue #097）
        open()
        compose.onNodeWithText("题目列表 ›").performClick()
        compose.onNodeWithText("判断题干9").performClick()
        compose.onNodeWithText("选一题查看").assertDoesNotExist()
        compose.onNodeWithText("第 9 题 · 判断").assertIsDisplayed()
    }

    @Test fun 点没识别出来的提示跳到那道待补题() {
        // 场景：第 15 题没识别出来，点顶上的红字，校对页滚到这道只有题头的待补题；补好前提示一直在（issue #107）
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "review-lost")
        val questions = (1..20).map {
            if (it == 15) CourseQuestion("q15", "", "辐射校正的主要目的") else CourseQuestion("q$it", "judge", "判断题干$it", judge = true)
        }
        store.saveLocal("遥感概论", CourseBank(emptyList(), questions), listOf("第 15 题「辐射校正的主要目的」没识别出来（AI 没给出这道题，请手动补）"))
        compose.setContent { CourseDraftPage(store, "遥感概论", null, {}) {} }
        compose.onNodeWithText("全部 20").performClick()
        compose.onNodeWithText("判断题干1").assertIsDisplayed()
        compose.onNodeWithText("没识别出来", substring = true).performClick()
        compose.onNodeWithText("辐射校正的主要目的").assertIsDisplayed()
        compose.onNodeWithText("请选择题型").assertIsDisplayed()
    }

    private fun openDoubts(owner: String): CourseBankStore {
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), owner)
        val questions = (1..3).map { CourseQuestion("q$it", "short", "简答题干$it", reference = "改写答案$it") }
        store.saveLocal("遥感概论", CourseBank(emptyList(), questions), doubts = mapOf(
            "q1" to Doubt("答案和原文对不上", "前后文", "原文答案1"), "q2" to Doubt("答案和原文对不上", "前后文", "原文答案2"),
            "q3" to Doubt("答案和原文对不上", "前后文")))
        compose.setContent { CourseDraftPage(store, "遥感概论", null, {}) {} }
        return store
    }

    @Test fun 点用原文后这题算已确认() {
        // 场景：第 1 题答案对不上，点「用原文」后答案换成原文，待确认少一题；第 3 题找不到相似原文，没有这个按钮（issue #185）
        val store = openDoubts("review-source")
        compose.onNodeWithText("待确认 3").assertExists()
        compose.onAllNodesWithText("用原文").onFirst().performClick()
        compose.onNodeWithText("待确认 2").assertExists()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitUntil(5000) { store.readDraft(store.draftKey("遥感概论", null))!!.doubts.keys == setOf("q2", "q3") }
        org.junit.Assert.assertEquals("原文答案1",
            store.readDraft(store.draftKey("遥感概论", null))!!.bank.questions.first().reference)
    }

    @Test fun 一次把能用原文的都换掉并能撤销() {
        // 场景：3 题待确认里 2 题能用原文，点一次全换掉只剩 1 题；撤销后 3 题和改写的答案都回来（issue #185）
        openDoubts("review-source-all")
        compose.onNodeWithText("2 题全部用原文").performClick()
        compose.onNodeWithText("待确认 1").assertExists()
        compose.onNodeWithText("已换成原文 2 题 · 撤销").performClick()
        compose.onNodeWithText("待确认 3").assertExists()
        compose.onNodeWithText("答案  改写答案1").assertExists()
    }

    @Test fun 从刷题页改题直接停在那一题() {
        // 场景：刷到第 15 题发现答案错了，点「改这道题」，编辑页直接展开第 15 题（issue #185）
        val questions = (1..20).map { CourseQuestion("s$it", "judge", "判断题干$it", judge = true) }
        val info = CourseBankInfo("b9", "遥感概论", "遥感概论", null, 1, 20, mapOf("judge" to 20), "", 0, 0, null, mine = true, starred = false)
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "review-focus")
        compose.setContent {
            CourseDraftPage(store, "遥感概论", SavedBank(info, CourseBank(emptyList(), questions)), {}, focus = "s15") {}
        }
        compose.onNodeWithText("第 15 题 · 判断").assertIsDisplayed()
        compose.onNodeWithText("完成").assertIsDisplayed()
    }
}
