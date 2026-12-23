package cn.tonglu.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.CaptchaDto
import cn.tonglu.app.data.EmailCodeResponse
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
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

    private var sends = 0
    private var loads = 0

    private fun slide(to: Float = 150f) {
        compose.onNodeWithContentDescription("拼图滑块")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
        compose.waitForIdle()
    }

    private fun rejected(): Nothing = throw retrofit2.HttpException(retrofit2.Response.error<Any>(400,
        """{"message":"人机验证未通过，请刷新后重试"}""".toResponseBody("application/json".toMediaType())))

    private fun open(sent: Boolean = true, offline: Boolean = false) {
        compose.setContent {
            EmailLoginScreen(
                state = AppUiState(), onSubmit = {}, onCheckUsername = { error("不应查重") },
                onPreview = {}, onCaptcha = { CaptchaDto("challenge", "") },
                onSlider = { loads++; CaptchaDto("challenge$loads", png(320), 10, png(52)) },
                onSendCode = { _, id, position ->
                    sends++
                    if (offline) throw java.io.IOException()
                    if (id != "challenge$loads" || position != "150") rejected()
                    EmailCodeResponse(sent, 300)
                },
                onSendResetCode = { _, _, _ -> error("不应重置密码") },
                onResetPassword = { _, _, _ -> }, onBack = {},
            )
        }
        compose.onNodeWithText("注册").performScrollTo().performClick()
        compose.onNodeWithText("邮箱").performScrollTo().performTextInput("example@qq.com")
    }

    private fun ask() {
        compose.onNodeWithText("获取验证码").performScrollTo().performClick()
        compose.onNodeWithText("安全验证").assertIsDisplayed()
    }

    @Test fun 点获取验证码才弹出拼图_拼对后自动关闭并倒计时() {
        // 场景：表单里平时没有拼图；点按钮弹出，松手拼对即关闭、发码、倒计时，提示紧挨输入框（issue #151）
        open()
        compose.onNodeWithContentDescription("拼图滑块").assertDoesNotExist()
        assertEquals(0, loads)
        ask()
        slide()
        compose.onNodeWithText("安全验证").assertDoesNotExist()
        compose.onNodeWithText("验证码已发送到 example@qq.com，没看到请检查垃圾邮件").assertExists()
        compose.onNodeWithText("后重发", substring = true).assertIsNotEnabled()
        assertEquals(1, sends)
    }

    @Test fun 没对准时留在弹窗里换图重试() {
        // 场景：松手位置不对，弹窗不关，换一张并提示，再拼对就发码（issue #151）
        open()
        ask()
        slide(90f)
        compose.onNodeWithText("没对准，换了一张，再试一次").assertIsDisplayed()
        assertEquals(2, loads)
        slide()
        compose.onNodeWithText("安全验证").assertDoesNotExist()
        assertEquals(2, sends)
    }

    @Test fun 取消不发码且可以再次打开() {
        // 场景：不想验证了点取消，不发邮件、不进入倒计时（issue #151）
        open()
        ask()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("安全验证").assertDoesNotExist()
        assertEquals(0, sends)
        compose.onNodeWithText("获取验证码").assertIsEnabled()
        ask()
    }

    @Test fun 弹窗里的拼图过期后自动换新() {
        // 场景：弹窗开着超过有效期，自动换图并提醒，不提交旧图（issue #150）
        open()
        ask()
        compose.mainClock.advanceTimeBy(11000)
        compose.onNodeWithText("拼图已过期，换了一张新的").assertExists()
        assertEquals(2, loads)
        assertEquals(0, sends)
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
        assertEquals(2, loads)
    }

    @Test fun 未投递时明确提示失败并允许重试() {
        // 场景：服务返回未投递，页面不能报成功或启动重发倒计时（issue #150）
        open(sent = false)
        ask()
        slide()
        compose.onNodeWithText("验证码发送失败").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
        compose.onNodeWithText("获取验证码").assertIsEnabled()
    }

    @Test fun 网络失败后显示可见的错误说明() {
        // 场景：发送时网络断开，弹窗明确告知原因（issue #150）
        open(offline = true)
        ask()
        slide()
        compose.onNodeWithText("验证码发送失败").assertIsDisplayed()
        compose.onNodeWithText("无法连接服务器，请检查网络").assertIsDisplayed()
    }
}
