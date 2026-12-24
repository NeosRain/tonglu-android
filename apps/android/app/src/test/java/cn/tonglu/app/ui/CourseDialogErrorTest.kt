package cn.tonglu.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.CourseDto
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CourseDialogErrorTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() {
        OverlayDismissGuard.reset()
    }

    private val course = CourseDto(
        id = "c1", name = "高数", weekday = 1,
        startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16,
    )

    private fun openDialog() {
        compose.setContent {
            CourseDialog(
                onDismiss = {},
                onSave = { _, _ -> },
                onEditPeriods = {},
                initial = course,
            )
        }
        compose.onNodeWithText("编辑课程").assertIsDisplayed()
    }

    @Test fun `开始节大于结束节时输入框下方说明原因`() {
        // 场景：开始节填 5 结束节填 2，输入框下方立即说明原因，上课时间不显示颠倒区间（issue #161）
        openDialog()
        compose.onAllNodes(hasSetTextAction())[3].performTextReplacement("5")
        compose.onNodeWithText("结束节不能早于开始节").assertIsDisplayed()
        compose.onNodeWithText("上课时间 —（跟你的作息表走）").assertIsDisplayed()
    }

    @Test fun `改对后说明消失`() {
        // 场景：开始节改回不大于结束节，错误说明立即消失，上课时间恢复（issue #161）
        openDialog()
        val start = compose.onAllNodes(hasSetTextAction())[3]
        start.performTextReplacement("5")
        compose.onNodeWithText("结束节不能早于开始节").assertIsDisplayed()
        start.performTextReplacement("1")
        compose.onNodeWithText("结束节不能早于开始节").assertDoesNotExist()
        compose.onNodeWithText("上课时间 08:00-09:40（跟你的作息表走）").assertIsDisplayed()
    }
}
