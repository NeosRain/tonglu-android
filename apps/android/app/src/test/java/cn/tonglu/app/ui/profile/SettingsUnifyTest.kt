package cn.tonglu.app.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.components.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class SettingsUnifyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun clearGuard() = OverlayDismissGuard.reset()

    @Test fun 看过课表外观后点应用更新不会再打开课表外观() {
        // 场景：外观页里打开课表外观，直接关掉整页，再点应用更新，应打开应用更新（issue #126）
        val nav = SettingsNavigation()
        nav.open("外观与动画")
        nav.openTimetableAppearance()
        assertTrue(nav.timetableAppearance)
        nav.close()
        nav.open("应用更新")
        assertEquals("应用更新", nav.page)
        assertFalse(nav.timetableAppearance)
    }

    @Test fun 只关课表外观时回到外观页() {
        // 场景：在课表外观点返回，应回到外观与动画，而不是退回设置首页（issue #126）
        val nav = SettingsNavigation()
        nav.open("外观与动画")
        nav.openTimetableAppearance()
        nav.closeTimetableAppearance()
        assertEquals("外观与动画", nav.page)
        nav.close()
        assertNull(nav.page)
    }

    @Test fun 整行可点且停用的行点不动() {
        // 场景：点行上的任何位置都能进入；没有课表时清空课表点了没反应（issue #126）
        val clicked = mutableListOf<String>()
        compose.setContent {
            SettingsGroup("课表") {
                SettingsRow("作息时间表", "共 10 节") { clicked += "作息" }
                SettingsRow("清空课表", "本机没有课表", enabled = false) { clicked += "清空" }
            }
        }
        compose.onNodeWithText("共 10 节").performClick()
        compose.onNodeWithText("清空课表").assertIsNotEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("作息"), clicked) }
    }

    @Test fun 开关行点文字也能切换() {
        // 场景：点开关左边的文字，开关跟着变（issue #126）
        var on = false
        compose.setContent { SettingsGroup { SettingsSwitchRow("课前提醒", checked = false) { on = it } } }
        compose.onNodeWithText("课前提醒").assertIsOff().performClick()
        compose.runOnIdle { assertTrue(on) }
    }

    @Test fun 分类页标题在顶栏与返回键同一行() {
        // 场景：打开任何分类页，标题只出现一次，和返回键并排（issue #126）
        compose.setContent { ProfileCategoryPage("通知", onClose = {}) { item { SettingsGroup("状态栏") { SettingsRow("一行") } } } }
        val title = compose.onNodeWithText("通知").assertIsDisplayed().getUnclippedBoundsInRoot()
        val back = compose.onNodeWithContentDescription("返回").getUnclippedBoundsInRoot()
        assertTrue(title.left >= back.right - androidx.compose.ui.unit.Dp(13f))
        assertTrue(title.top < back.bottom && title.bottom > back.top)
    }

    @Test fun 反馈页返回键在标题左边() {
        // 场景：打开反馈与建议，返回键和别的设置页一样在左边（issue #126）
        compose.setContent { FeedbackDialog(onClose = {}) }
        val title = compose.onNodeWithText("反馈与建议").getUnclippedBoundsInRoot()
        val back = compose.onNodeWithContentDescription("返回").getUnclippedBoundsInRoot()
        assertTrue(back.left < title.left)
    }
    @Test fun 恢复应用更新页时丢弃不属于它的课表外观() {
        // 场景：恢复分类和子页状态，应用更新页不能被课表外观遮挡（issue #126）
        val nav = SettingsNavigation("应用更新", true)
        assertEquals("应用更新", nav.page)
        assertFalse(nav.timetableAppearance)
        nav.openTimetableAppearance()
        assertFalse(nav.timetableAppearance)
    }

    @Test fun 共用窗口收到返回时只关闭课表外观() {
        // 场景：课表外观覆盖分类页时系统向窗口发出返回，应保留外观与动画（issue #126）
        val nav = SettingsNavigation("外观与动画", true)
        compose.setContent {
            if (nav.page != null) ProfileCategoryPage(
                "外观与动画", onClose = nav::close,
                foreground = if (nav.timetableAppearance) {
                    { androidx.compose.material3.Text("课表外观") }
                } else null,
                onDismissForeground = nav::closeTimetableAppearance,
            ) { item { SettingsRow("主题模式") } }
        }
        compose.onNodeWithText("课表外观").assertIsDisplayed()
        compose.runOnIdle {
            @Suppress("DEPRECATION")
            org.robolectric.shadows.ShadowDialog.getLatestDialog().onBackPressed()
        }
        compose.onNodeWithText("课表外观").assertDoesNotExist()
        compose.onNodeWithText("主题模式").assertIsDisplayed()
    }
}
