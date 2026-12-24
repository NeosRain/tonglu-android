package cn.tonglu.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolNavigation
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class ScheduleImportBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun clearGuard() = OverlayDismissGuard.reset()

    private fun button(text: String) = compose.onNodeWithText(text).assertHasClickAction()
        .assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    private fun screen(startWithFile: Boolean, close: () -> Unit) {
        val nav = SchoolNavigation(compose.activity.getSharedPreferences("import-back", 0), "@local")
        compose.setContent {
            CompositionLocalProvider(LocalSchoolNavigation provides nav) {
                ScheduleImportScreen(close, { _, _, _ -> }, { _, _, _ -> }, startWithFile = startWithFile)
            }
        }
    }

    @Test fun `直接进文件页时返回关闭导入`() {
        // 场景：从首页直接进入选文件页，按返回关闭整个导入页而不是回到导入首页（issue #147）
        var closed = false
        screen(startWithFile = true) { closed = true }
        button("选择课表文件").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(3000) { closed }
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test fun `从导入首页进文件页时返回首页`() {
        // 场景：从导入首页点进选文件页，按返回仍回到导入首页（issue #147）
        var closed = false
        screen(startWithFile = false) { closed = true }
        button("从其他课表导入").performClick()
        button("选择课表文件").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("选择课表文件").assertDoesNotExist()
        button("从其他课表导入").assertIsDisplayed()
        compose.runOnIdle { assertFalse(closed) }
    }
}
