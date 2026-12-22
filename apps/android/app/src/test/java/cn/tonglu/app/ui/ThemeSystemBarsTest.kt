package cn.tonglu.app.ui

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.WindowCompat
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ThemeSystemBarsTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var window: Window
    private var darkIcons = { false }
    private var pageDark by mutableStateOf(false)
    private var floorOpen by mutableStateOf(false)
    private var tick by mutableStateOf(0)

    @Composable private fun Page() {
        ThemeSystemBars(dark = pageDark)
        Text("页面$tick")
    }

    private fun show() {
        compose.setContent {
            val view = LocalView.current
            var context = view.context
            while (context is ContextWrapper && context !is Activity) context = context.baseContext
            window = (context as Activity).window
            darkIcons = { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars }
            Page()
            if (floorOpen) ThemeSystemBars(dark = true)
        }
        compose.runOnIdle { assertEquals(true, darkIcons()) }
        floorOpen = true
        compose.runOnIdle { assertEquals(false, darkIcons()) }
    }

    @Test fun 深色页面关掉后状态栏图标变回深色() {
        // 场景：浅色首页打开深色刷题室再返回，状态栏图标由白变回深色（issue #104）
        show()
        floorOpen = false
        compose.runOnIdle { assertEquals(true, darkIcons()) }
    }

    @Test fun 深色页面打开时下层重组不会抢走状态栏颜色() {
        // 场景：刷题室开着时首页内容刷新，状态栏图标仍是白色（issue #104）
        show()
        tick = 1
        compose.runOnIdle { assertEquals(false, darkIcons()) }
    }

    @Test fun `深色页面打开期间切换主题，关掉后按新主题显示`() {
        // 场景：刷题室开着时系统切到深色，返回后首页是深色，图标保持白色；再切回浅色变深（issue #104）
        show()
        pageDark = true
        compose.runOnIdle { assertEquals(false, darkIcons()) }
        floorOpen = false
        compose.runOnIdle { assertEquals(false, darkIcons()) }
        pageDark = false
        compose.runOnIdle { assertEquals(true, darkIcons()) }
    }
}
