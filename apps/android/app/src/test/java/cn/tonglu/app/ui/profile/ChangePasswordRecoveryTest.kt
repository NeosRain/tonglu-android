package cn.tonglu.app.ui.profile

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class ChangePasswordRecoveryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `忘了旧密码能改用邮箱验证码`() {
        // 场景：改密码时忘了旧密码，点「忘记旧密码」打开邮箱找回，绑定邮箱已经填好（issue #114）
        compose.setContent {
            MaterialTheme {
                ChangePasswordDialog(null, { _, _ -> }, {}, {}, recovery = PasswordRecovery("me@example.com",
                    { error("离线") }, { _, _, _ -> error("不应发送") }, { _, _, _ -> error("不应重置") }))
            }
        }
        compose.onNodeWithText("忘记旧密码？用邮箱验证码重设").performClick()
        compose.onNodeWithText("找回密码").assertExists()
        compose.onNodeWithText("me@example.com").assertExists()
        compose.onNodeWithText("获取邮箱验证码").assertExists()
    }
}
