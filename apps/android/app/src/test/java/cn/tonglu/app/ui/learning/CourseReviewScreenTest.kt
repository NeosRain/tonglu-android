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
}
