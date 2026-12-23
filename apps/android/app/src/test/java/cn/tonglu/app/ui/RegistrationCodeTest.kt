package cn.tonglu.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.CaptchaDto
import cn.tonglu.app.data.EmailCodeResponse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class RegistrationCodeTest {
    @get:Rule val compose = createComposeRule()

    private fun png(width: Int): String {
        val out = java.io.ByteArrayOutputStream()
        android.graphics.Bitmap.createBitmap(width, 120, android.graphics.Bitmap.Config.ARGB_8888)
            .compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    }

    private fun slide() {
        compose.onNodeWithContentDescription("拼图滑块").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(150f) }
    }

    private fun open(sent: Boolean = true, offline: Boolean = false) {
        compose.setContent {
            EmailLoginScreen(
                state = AppUiState(), onSubmit = {}, onCheckUsername = { error("不应查重") },
                onPreview = {}, onCaptcha = { CaptchaDto("challenge", "") },
                onSlider = { CaptchaDto("challenge", png(320), 10, png(52)) },
                onSendCode = { _, _, position ->
                    if (offline) throw java.io.IOException()
                    EmailCodeResponse(sent && position == "150", 300)
                },
                onSendResetCode = { _, _, _ -> error("不应重置密码") },
                onResetPassword = { _, _, _ -> }, onBack = {},
            )
        }
        compose.onNodeWithText("注册").performScrollTo().performClick()
        compose.onNodeWithText("邮箱").performScrollTo().performTextInput("example@qq.com")
        slide()
    }

    @Test fun 过期换图后旧答案不可提交() {
        // 场景：注册页停留超过图形码有效期，旧答案清空且不能继续发送（issue #150）
        open()
        compose.onNodeWithText("获取验证码").assertIsEnabled()
        compose.mainClock.advanceTimeBy(11000)
        compose.onNodeWithText("获取验证码").assertIsNotEnabled()
        compose.onNodeWithText("拼图已刷新，请重新拖动滑块").assertExists()
    }

    @Test fun 找回密码的图形码过期后自动换新() {
        // 场景：找回密码页停留超过两分钟，自动换图并提醒重填，不再提交旧图（issue #150）
        var loads = 0
        compose.setContent {
            cn.tonglu.app.ui.profile.PasswordResetDialog(
                initialEmail = "example@qq.com", origin = null,
                onCaptcha = { loads++; CaptchaDto("challenge$loads", png(94), if (loads == 1) 10 else 120) },
                onSendCode = { _, _, _ -> error("不应发送") }, onReset = { _, _, _ -> },
                onSuccess = {}, onClose = {},
            )
        }
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("1234")
        compose.mainClock.advanceTimeBy(11000)
        compose.onNodeWithText("1234").assertDoesNotExist()
        compose.onNodeWithText("图形验证码已过期，换了一张新的，请重新填写").assertExists()
        org.junit.Assert.assertEquals(2, loads)
    }

    @Test fun 发送成功弹出收件提示() {
        // 场景：发送成功，用户无需滚动即可看到查收提醒（issue #150）
        open()
        compose.onNodeWithText("获取验证码").performScrollTo().performClick()
        compose.onNodeWithText("验证码已发送").assertIsDisplayed()
    }

    @Test fun 未投递时明确提示失败并允许重试() {
        // 场景：服务返回未投递，页面不能报成功或启动重发倒计时（issue #150）
        open(false)
        compose.onNodeWithText("获取验证码").performScrollTo().performClick()
        compose.onNodeWithText("验证码发送失败").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
        compose.onNodeWithText("获取验证码").assertIsNotEnabled()
        slide()
        compose.onNodeWithText("获取验证码").assertIsEnabled()
    }

    @Test fun 网络失败后显示可见的错误说明() {
        // 场景：发送时网络断开，弹窗明确告知原因，换图不清掉错误（issue #150）
        open(offline = true)
        compose.onNodeWithText("获取验证码").performScrollTo().performClick()
        compose.onNodeWithText("验证码发送失败").assertIsDisplayed()
        compose.onNodeWithText("无法连接服务器，请检查网络").assertIsDisplayed()
    }
}
