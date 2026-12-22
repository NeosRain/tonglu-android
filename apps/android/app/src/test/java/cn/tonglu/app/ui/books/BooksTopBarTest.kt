package cn.tonglu.app.ui.books

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class BooksTopBarTest {
    @get:Rule val compose = createComposeRule()

    private fun market(onScan: () -> Unit = {}) {
        compose.setContent {
            BooksHome(repository = null, course = null, revision = 0, onBack = null, onLogin = {},
                onPublish = {}, onMine = {}, onDetail = {}, onWanted = { _, _ -> }, onScan = onScan)
        }
    }

    @Test fun 从快递员返回保留顶栏搜索词() {
        // 场景：在二手书输入书名，进入快递员再返回，原搜索词仍在唯一输入框中（issue #089）
        market()
        compose.onNodeWithText("书名、作者或 ISBN").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("高等数学")
        compose.onNodeWithText("快递员").performClick()
        compose.onNodeWithText("登录查看本校订单").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals("高等数学")
    }

    @Test fun 顶栏扫码图标进入卖书流程() {
        // 场景：打开二手书，点击扫码图标，进入既有扫码卖书入口（issue #089）
        var scanning = false
        market { scanning = true }
        compose.onNodeWithContentDescription("扫码卖书").performClick()
        assertTrue(scanning)
    }
}
