package cn.tonglu.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.R
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.CaptchaDto
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class EmailLoginLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun openLogin() {
        compose.setContent {
            EmailLoginScreen(
                state = AppUiState(), onSubmit = {}, onCheckUsername = { error("不应查重") },
                onPreview = {}, onCaptcha = { CaptchaDto("test", "") },
                onSendCode = { _, _, _ -> error("不应发送验证码") },
                onSendResetCode = { _, _, _ -> error("不应重置密码") },
                onResetPassword = { _, _, _ -> }, onBack = {},
            )
        }
    }

    @Test fun 手机宽度下品牌区在卡片上方且显示瓶盖校区与口号() {
        // 场景：手机打开登录页，品牌名称和口号均显示在登录卡片上方（issue #095）
        openLogin()
        val name = compose.onNodeWithText("瓶盖校区").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val slogan = compose.onNodeWithText("让学习和生活，轻松一点").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("EmailLoginCard").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(name.bottom <= slogan.top && slogan.bottom <= card.top)
        compose.onNode(hasText("欢迎回来") and hasAnyAncestor(hasTestTag("EmailLoginCard"))).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w600dp-h800dp")
    fun 平板宽度下品牌区与登录卡片左右并排() {
        // 场景：可用宽度刚好为 600dp，品牌区居左并与右侧卡片在纵向重叠（issue #095）
        openLogin()
        val brand = compose.onNodeWithText("瓶盖校区").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag("EmailLoginCard").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(brand.right <= card.left && brand.center.y in card.top..card.bottom)
    }

    @Test fun 注册态卡片标题为创建账号且保留邮箱与用户名输入() {
        // 场景：点击注册，卡内显示创建账号以及可编辑的邮箱和用户名字段（issue #095）
        openLogin()
        compose.onNodeWithText("注册").performClick()
        val inCard = hasAnyAncestor(hasTestTag("EmailLoginCard"))
        compose.onNode(hasText("创建账号") and inCard).assertIsDisplayed()
        compose.onNode(hasText("邮箱") and hasSetTextAction() and inCard).assertIsDisplayed()
        compose.onNode(hasText("用户名") and hasSetTextAction() and inCard).assertIsDisplayed()
    }

    @Test fun 登录页仍使用原品牌图标() {
        // 场景：打开登录页，显示的图标仍使用原启动器前景资源（issue #095）
        openLogin()
        compose.onNodeWithTag("LoginIcon:${R.drawable.ic_launcher_portrait}").assertIsDisplayed()
    }
}
