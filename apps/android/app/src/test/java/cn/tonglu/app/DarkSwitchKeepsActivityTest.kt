package cn.tonglu.app

import android.content.res.Configuration
import cn.tonglu.app.ui.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp-notnight", application = android.app.Application::class)
class DarkSwitchKeepsActivityTest {
    @Test fun 来回切换系统深色时主界面不重建且配色跟随() {
        // 场景：issue #139，登录填到一半来回切深色，主界面必须是同一个实例，密码和登录流程才不会丢
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        for (night in listOf(true, false, true)) {
            val config = Configuration(activity.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            controller.configurationChange(config)
            assertSame(activity, controller.get())
            activity.application.onConfigurationChanged(config)
            assertEquals(night, AppTheme.darkState)
        }
    }
}
