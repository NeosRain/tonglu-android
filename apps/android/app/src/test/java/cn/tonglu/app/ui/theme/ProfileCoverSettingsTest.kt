package cn.tonglu.app.ui.theme

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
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
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AppearancePreview()
                    AccentPicker()
                    ProfileCoverPicker()
                }
            }
        }
    }

    @Test fun `点自定义颜色才展开滑杆，点默认恢复原样`() {
        // 场景：打开主题设置，顶部颜色默认不显示滑杆；点自定义展开，点默认收起并回到默认预览（issue #102）
        openCard()
        compose.onNodeWithText("色相", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("ProfileCoverOption:custom").performScrollTo().performClick()
        compose.onNodeWithText("色相", substring = true).assertExists()
        compose.onNodeWithTag("ProfileCoverOption:default").performScrollTo().performClick()
        compose.onNodeWithText("色相", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("渐变", substring = true)
    }

    @Test fun `点主题纯色和主题渐变后预览立即变化`() {
        // 场景：外观页点「主题纯色」再点「主题渐变」，顶上小预览立刻跟着变，选中圈只在当前项（issue #109）
        openCard()
        compose.onNodeWithTag("ProfileCoverOption:theme-solid").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("纯色", substring = true)
        compose.onNodeWithTag("ProfileCoverOption:theme-gradient").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("ProfileCoverOption:theme-solid").assertIsNotSelected()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("渐变", substring = true)
    }

    @Test fun `自选颜色时能关掉渐变`() {
        // 场景：顶部颜色选「自选」，关掉渐变开关，小预览变纯色（issue #102 #109）
        openCard()
        compose.onNodeWithTag("ProfileCoverOption:custom").performScrollTo().performClick()
        compose.onNodeWithTag("ProfileCoverGradient").performScrollTo().assertIsOn().performClick().assertIsOff()
        compose.onNodeWithTag("ProfileCoverPreview").assertContentDescriptionContains("纯色", substring = true)
    }

    @Test fun `主题色点自选展开滑杆，点回预设收起`() {
        // 场景：主题色点「自选」出现滑杆并从当前颜色开始调，再点「微信绿」收起（issue #109）
        openCard()
        compose.onNodeWithTag("AccentOption:custom").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("色相", substring = true).assertExists()
        compose.onNodeWithTag("AccentOption:wechat").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("色相", substring = true).assertDoesNotExist()
    }
}
