package cn.tonglu.app.ui

import android.graphics.Color
import android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class OriginDialogWindowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Suppress("DEPRECATION")
    @Test fun `弹窗打开时状态栏不变黑`() {
        // 场景：打开确认弹窗，窗口自己负责状态栏底色且为透明，系统不会补一条黑边（issue #149）
        compose.setContent {
            OriginAlertDialog(onDismissRequest = {}, confirmButton = { Text("知道了") }, title = { Text("保存草稿？") })
        }
        compose.runOnIdle {
            val window = ShadowDialog.getLatestDialog().window!!
            assertTrue(window.attributes.flags and FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS != 0)
            assertEquals(Color.TRANSPARENT, window.statusBarColor)
        }
    }
}
