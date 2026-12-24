package cn.tonglu.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.PeriodTable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class AddCourseDraftTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() {
        OverlayDismissGuard.reset()
    }

    private fun field(index: Int) = compose.onAllNodes(hasSetTextAction())[index]

    private fun screen(onBack: () -> Unit = {}) {
        compose.setContent {
            AddCourseScreen(
                slots = PeriodTable.DEFAULT,
                saving = false,
                saveError = null,
                onBack = onBack,
                onEditPeriods = {},
                onSave = { _, _ -> },
            )
        }
    }

    @Test fun `重建后恢复已填内容`() {
        // 场景：添加课程填了名称、教室、老师和节次周次后进程被回收，重建后内容都恢复（issue #148）
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            AddCourseScreen(
                slots = PeriodTable.DEFAULT,
                saving = false,
                saveError = null,
                onBack = {},
                onEditPeriods = {},
                onSave = { _, _ -> },
            )
        }
        field(0).performTextInput("高等数学")
        field(1).performTextInput("文萃楼 402")
        field(2).performTextInput("张老师")
        compose.onNodeWithContentDescription("周三第3节").performClick()
        compose.onNodeWithText("单周").performClick()

        restoration.emulateSavedInstanceStateRestore()

        field(0).assertTextContains("高等数学")
        field(1).assertTextContains("文萃楼 402")
        field(2).assertTextContains("张老师")
        compose.onNodeWithContentDescription("周三第3节").assertIsSelected()
        compose.onNodeWithText("单周").assertIsSelected()
    }

    @Test fun `有内容时返回先确认`() {
        // 场景：添加课程填了内容后点返回或系统返回，先问是否放弃，选继续填写留页，选放弃才退出（issue #148）
        var backed = 0
        screen { backed++ }
        field(0).performTextInput("高等数学")

        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("放弃这门课？").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, backed) }
        compose.onNodeWithText("继续填写").performClick()
        compose.onNodeWithText("放弃这门课？").assertDoesNotExist()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("放弃这门课？").assertIsDisplayed()
        compose.onNodeWithText("放弃").performClick()
        compose.runOnIdle { assertEquals(1, backed) }
    }

    @Test fun `没改动时直接返回`() {
        // 场景：打开添加课程没改任何内容直接返回，不弹确认直接退出（issue #148）
        var backed = 0
        screen { backed++ }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("放弃这门课？").assertDoesNotExist()
        compose.runOnIdle { assertTrue(backed == 1) }
    }

    @Test fun `保存成功后直接关闭不再询问`() {
        // 场景：填好课程点保存，保存成功后页面自己关掉，不问是否放弃（issue #148）
        var saving by mutableStateOf(false)
        var closed = false
        var finish = {}
        compose.setContent {
            CourseDialog(
                onDismiss = { closed = true },
                onSave = { _, onSaved -> saving = true; finish = { saving = false; onSaved() } },
                onEditPeriods = {},
                initial = null,
                saving = saving,
            )
        }
        field(0).performTextInput("高等数学")
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("保存中…").assertIsDisplayed()
        compose.runOnIdle { finish() }
        compose.waitUntil(3000) { closed }
        compose.onNodeWithText("放弃这门课？").assertDoesNotExist()
    }
}
