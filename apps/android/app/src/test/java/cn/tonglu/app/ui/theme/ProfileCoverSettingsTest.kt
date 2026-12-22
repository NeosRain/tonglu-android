package cn.tonglu.app.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.ThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h900dp", application = android.app.Application::class)
class ProfileCoverSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() {
        context.getSharedPreferences("tonglu_settings", Context.MODE_PRIVATE).edit().clear().commit()
        AppTheme.setMode(context, ThemeMode.Light)
        ThemeAccent.load(context)
        ProfileCoverStyle.load(context)
    }

    private fun openCard() {
        compose.setContent {
            MaterialTheme {
                ThemeSettingsCard(onPickWallpaper = {}, onOpenTimetableAppearance = {})
            }
        }
    }

    @Test fun `点自定义颜色才展开滑杆，点默认恢复原样`() {
        // 场景：打开主题设置，顶部颜色默认不显示滑杆；点自定义展开，点默认收起并回到默认预览（issue #102）
        openCard()
        compose.onNodeWithText("色相", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("ProfileCoverOption:custom").performClick()
        compose.onNodeWithText("色相", substring = true).assertExists()
        compose.onNodeWithTag("ProfileCoverOption:default").performClick()
        compose.onNodeWithText("色相", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("渐变", substring = true)
    }

    @Test fun `切换渐变和纯色后预览立即变化`() {
        // 场景：选了自定义颜色后，切换渐变与纯色，顶部小预览立刻在原位改变（issue #102）
        openCard()
        compose.onNodeWithTag("ProfileCoverOption:custom").performClick()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("渐变", substring = true)
        compose.onNodeWithTag("ProfileCoverFill:solid").performClick()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("纯色", substring = true)
        compose.onNodeWithTag("ProfileCoverFill:gradient").performClick()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("渐变", substring = true)
    }
}
