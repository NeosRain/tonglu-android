package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.glass.canUseLiquidTabs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {
    @Test fun `默认是微信绿`() {
        // 场景：首次安装没有配色记录，启动使用微信绿（四大板块配色）
        assertEquals("WeChat", restoreAppPalette(null).name)
    }

    @Test fun `旧配色迁移`() {
        // 场景：升级读取旧名称和异常值，迁到对应预设或默认绿（四大板块配色）
        assertEquals("Alipay", restoreAppPalette("Porcelain").name)
        assertEquals("Ink", restoreAppPalette("Persimmon").name)
        assertEquals("WeChat", restoreAppPalette("unknown").name)
        assertEquals("WeChat", restoreAppPalette("").name)
    }

    @Test fun `六组配色对比度达标`() {
        // 场景：三套预设切换明暗，正文和弱文字在各自底色上可读（四大板块配色）
        assertEquals(listOf("Alipay", "WeChat", "Ink"), AppPalette.entries.map { it.name })
        for (palette in AppPalette.entries) for (dark in listOf(false, true)) {
            val colors = palette.colors(dark)
            assertTrue("$palette dark=$dark 正文", contrast(colors.textPrimary, colors.surface) >= 4.5f)
            assertTrue("$palette dark=$dark 弱文字", contrast(colors.textMuted, colors.canvas) >= 3f)
        }
    }

    private fun contrast(a: Color, b: Color): Float =
        (maxOf(a.luminance(), b.luminance()) + .05f) / (minOf(a.luminance(), b.luminance()) + .05f)

    @Test fun `卡片圆角随配色`() {
        // 场景：依次切换蓝绿黑，卡片半径随之更新（四大板块配色）
        assertEquals(12.dp, AppPalette.Alipay.cardCorner)
        assertEquals(8.dp, AppPalette.WeChat.cardCorner)
        assertEquals(10.dp, AppPalette.Ink.cardCorner)
    }

    @Test fun `默认背景也能启用液态底栏`() {
        // 场景：支持着色器的设备开启玻璃，无壁纸也应显示液态底栏，关闭或不支持时保持普通底栏（issue #050）
        assertTrue(canUseLiquidTabs(true, 35) { true })
        assertFalse(canUseLiquidTabs(false, 35) { error("关闭时不探测") })
        assertFalse(canUseLiquidTabs(true, 32) { error("低版本不探测") })
        assertFalse(canUseLiquidTabs(true, 35) { false })
    }

    @Test fun `无壁纸时顶栏仍使用配色背景`() {
        // 场景：设备支持玻璃，只有开启偏好且有壁纸才显示顶栏玻璃（issue #050）
        assertFalse(canUseNavigationGlass(true, 35, wallpaperActive = false) { true })
        assertTrue(canUseNavigationGlass(true, 35, wallpaperActive = true) { true })
        assertFalse(canUseNavigationGlass(false, 35, wallpaperActive = true) { true })
    }

    @Test fun `墨黑深色按钮反色`() {
        // 场景：墨黑切到深色，亮按钮使用深色文字（四大板块配色）
        assertEquals(Color(0xFF121212), AppPalette.Ink.colors(true).onAccent)
    }
}
