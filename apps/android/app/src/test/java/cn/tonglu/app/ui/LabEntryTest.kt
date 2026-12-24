package cn.tonglu.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.ui.home.ContextCard
import cn.tonglu.app.ui.home.ContextKind
import cn.tonglu.app.ui.home.ContextPage
import cn.tonglu.app.ui.tools.ToolDestination.Page
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class LabEntryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val course = CourseDto(
        id = "c1", name = "高数", weekday = 1,
        startPeriod = 1, endPeriod = 2, startWeek = 1, endWeek = 16,
    )

    @After fun reset() {
        OverlayDismissGuard.reset()
        prefs().edit().clear().commit()
    }

    private fun prefs() = compose.activity.getSharedPreferences("campus_entries", Context.MODE_PRIVATE)

    private fun setLabEnabled(enabled: Boolean) {
        val set = if (enabled) setOf(Page.CourseNotes.id) else emptySet()
        prefs().edit().putStringSet("lab_enabled", set).commit()
    }

    @Test fun `关闭课堂笔记后课程弹窗没有入口`() {
        // 场景：实验室里课堂笔记关闭时，课程详情弹窗不显示课堂笔记入口（issue #159）
        setLabEnabled(false)
        compose.setContent {
            CourseDetailDialog(CourseSelection(course), listOf(course), null, null) {}
        }
        compose.onNodeWithText("上课地点").assertIsDisplayed()
        compose.onNodeWithText("课堂笔记").assertDoesNotExist()
    }

    @Test fun `关闭课堂笔记后情境卡没有入口`() {
        // 场景：实验室里课堂笔记关闭时，情境卡不显示课堂笔记入口（issue #159）
        setLabEnabled(false)
        compose.setContent {
            ContextCard(
                pages = listOf(ContextPage(ContextKind.Ongoing, "高数 · 文萃楼")),
                mapAvailable = false,
                onOpen = {},
            )
        }
        compose.onNodeWithText("高数 · 文萃楼").assertIsDisplayed()
        compose.onNodeWithText("课堂笔记").assertDoesNotExist()
    }

    @Test fun `打开后入口都在`() {
        // 场景：实验室里打开课堂笔记后，课程详情弹窗和情境卡都保留入口（issue #159）
        setLabEnabled(true)
        compose.setContent {
            ContextCard(
                pages = listOf(ContextPage(ContextKind.Ongoing, "高数 · 文萃楼")),
                mapAvailable = false,
                onOpen = {},
            )
            CourseDetailDialog(CourseSelection(course), listOf(course), null, null) {}
        }
        compose.onAllNodesWithText("课堂笔记").assertCountEquals(2)
    }
}
