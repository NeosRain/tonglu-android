package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.nav.MainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarMaterialTest {
    @Test fun `四个标签页底栏一致不透明`() {
        // 场景：未设壁纸时切换四个主标签页，胶囊直接绘制不透明 surface（#037）
        for (tab in MainTab.entries) for (dark in listOf(false, true)) {
            val colors = AppPalette.WeChat.colors(dark)
            val bar = bottomBarMaterial(tab, false, colors)
            assertFalse(tab.name, bar.appGlass)
            assertEquals(if (dark) Color(0xFF191919) else Color.White, bar.fill)
            assertEquals(1f, bar.fill.alpha, 0f)
            assertEquals(if (dark) Color(0xFF2A2A2A) else Color(0xFFE5E5E5), bar.outline)
        }
    }
}

class PaletteSwatchTest {
    @Test fun `色样在深浅色下可辨`() {
        // 场景：切换深浅模式与选中态，墨黑深色反白，三色对当前卡片对比度至少 3 且描边可辨（#038）
        for (dark in listOf(true, false)) for (host in AppPalette.entries) {
            val colors = host.colors(dark)
            for (preset in AppPalette.entries) for (selected in listOf(false, true)) {
                val sample = paletteSwatch(preset, dark, selected, colors)
                if (preset == AppPalette.Ink && dark) assertEquals(Color(0xFFEDEDED), sample.fill)
                val a = sample.fill.luminance()
                val b = colors.surface.luminance()
                assertTrue("$preset on $host dark=$dark", (maxOf(a, b) + .05f) / (minOf(a, b) + .05f) >= 3f)
                assertEquals(if (selected) 2.dp else 1.dp, sample.width)
                if (host == AppPalette.WeChat) {
                    val outline = if (dark) {
                        if (selected) 0xFFE6E6E6 else 0xFF2A2A2A
                    } else {
                        if (selected) 0xFF191919 else 0xFFE5E5E5
                    }
                    assertEquals(Color(outline), sample.outline)
                }
            }
        }
    }
}

class IconTileColorsTest {
    @Test fun `图标底块统一`() {
        // 场景：设置、我的宫格和快捷工具切换配色，底块统一用 chipIdle，墨黑使用正文色（#038）
        fun checkTile(preset: AppPalette, dark: Boolean, fill: Long, ink: Long) {
            val tile = iconTileColors(preset, preset.colors(dark))
            assertEquals(Color(fill), tile.fill)
            assertEquals(Color(ink), tile.ink)
        }
        checkTile(AppPalette.WeChat, false, 0xFFF2F2F2, 0xFF058844)
        checkTile(AppPalette.WeChat, true, 0xFF252525, 0xFF058844)
        checkTile(AppPalette.Alipay, false, 0xFFF2F3F5, 0xFF316DF7)
        checkTile(AppPalette.Alipay, true, 0xFF26282C, 0xFF3F74D3)
        checkTile(AppPalette.Ink, false, 0xFFEFEEEA, 0xFF1A1A1A)
        checkTile(AppPalette.Ink, true, 0xFF262626, 0xFFEDEDED)
    }
}
