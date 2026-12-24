package cn.tonglu.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class PeriodTableStateTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() {
        PeriodTable.setCustom(null)
        OverlayDismissGuard.reset()
    }

    @Test fun `改作息后课表左侧时间立即更新`() {
        // 场景：课表已在屏幕上，修改作息后左侧节次时间立即跟着变，不需要重进页面（issue #160）
        PeriodTable.setCustom(null)
        compose.setContent {
            TimetableGrid(
                courses = emptyList(),
                today = null,
                expanded = false,
                nowMinutes = 0,
                weekStartMillis = null,
            )
        }
        compose.onNodeWithText("08:00").assertIsDisplayed()
        compose.runOnIdle {
            PeriodTable.setCustom(listOf(PeriodSlot(1, "09:00", "09:45")))
        }
        compose.onNodeWithText("09:00").assertIsDisplayed()
        compose.onNodeWithText("08:00").assertDoesNotExist()
    }

    @Test fun `删掉中间一节且有课时要确认`() {
        // 场景：删掉第 3 节且已有课程用到第 3 节之后，保存前先确认有几门课时间会变（issue #160）
        val courses = listOf(
            CourseDto(
                id = "c1", name = "高数", weekday = 1,
                startPeriod = 3, endPeriod = 4, startWeek = 1, endWeek = 16,
            ),
        )
        var saved: List<PeriodSlot>? = null
        compose.setContent {
            PeriodEditorDialog(
                onDismiss = {},
                onSave = { saved = it },
                courses = courses,
            )
        }
        compose.onNodeWithContentDescription("删除第 3 节").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("后面的节次会前移，1 门课的上课时间会跟着变").assertIsDisplayed()
        compose.runOnIdle { assertFalse(saved != null) }

        compose.onNodeWithText("继续保存").performClick()
        compose.waitUntil(3000) { saved != null }
        compose.runOnIdle {
            assertNotNull(saved)
            assertEquals(9, saved!!.size)
        }
    }

    @Test fun `没有课受影响时直接保存`() {
        // 场景：删掉中间一节但课程只用到前面的节次，不弹确认直接保存（issue #160）
        val courses = listOf(
            CourseDto(
                id = "c1", name = "高数", weekday = 1,
                startPeriod = 1, endPeriod = 1, startWeek = 1, endWeek = 16,
            ),
        )
        var saved: List<PeriodSlot>? = null
        compose.setContent {
            PeriodEditorDialog(
                onDismiss = {},
                onSave = { saved = it },
                courses = courses,
            )
        }
        compose.onNodeWithContentDescription("删除第 3 节").performClick()
        compose.onNodeWithText("保存").performClick()
        compose.onNodeWithText("后面的节次会前移", substring = true).assertDoesNotExist()
        compose.waitUntil(3000) { saved != null }
        compose.runOnIdle {
            assertNotNull(saved)
            assertEquals(9, saved!!.size)
        }
    }
}
