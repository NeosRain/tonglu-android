package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.coursebank.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class MyBanksPageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 我的题库只列自己的题库() {
        // 场景：已有本机题库，打开我的题库，只列个人题库且没有课程搜索（issue #110）
        val info = CourseBankInfo("local:b", "遥感概论", "期末练习", null, 1, 1, mapOf("judge" to 1),
            "", 0, 0, null, mine = true, starred = false)
        val saved = SavedBank(info, CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true))))
        compose.setContent { MyBanksPage(listOf(saved), {}, {}, {}, {}) }
        compose.onNodeWithText("期末练习 · 1 题  ›").assertIsDisplayed()
        compose.onNodeWithText("搜索课程名").assertDoesNotExist()
        compose.onNodeWithText("从全校分享导入").assertDoesNotExist()
    }

    @Test fun 没有题库时能去导入页() {
        // 场景：我的题库为空，点击导入题库，触发导入导航（issue #110）
        var importing = false
        compose.setContent { MyBanksPage(emptyList(), {}, {}, {}, { importing = true }) }
        compose.onNodeWithText("导入题库").performClick()
        compose.runOnIdle { org.junit.Assert.assertTrue(importing) }
    }
}
