package cn.tonglu.app.ui.startup

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupColorsTest {
    private val brand = Color(0xFF2F7D5B)
    private val lightAccent = Color(0xFF07C160)

    @Test fun 没有系统开屏交接时字标仍为白色() {
        // 场景：活动重建跳过系统开屏，浅色主题色下字标偶现变黑（issue #054）
        val colors = startupColors(systemHandoff = false, brand = brand)
        assertEquals(Color.White, colors.ink)
        assertEquals(brand, colors.fill)
    }

    @Test fun 两种启动路径颜色一致() {
        // 场景：冷启动与重建启动开屏底色、字标颜色不能不一致（issue #054）
        assertEquals(startupColors(true, brand), startupColors(false, brand))
    }
}
