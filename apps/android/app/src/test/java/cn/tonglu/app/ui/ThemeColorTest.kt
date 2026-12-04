package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorTest {
    @Test fun lightValuesRemainBitExact() {
        val legacy = listOf(0xFF6B7280, 0xFF9CA3AF, 0xFF4B5563, 0xFF374151,
            0xFFD9480F, 0xFF12833B, 0xFFB26A00, 0xFFF0F1F4, 0xFFEDEFF3,
            0xFFFFFFFF, 0xFFFFF3E0, 0xFFE8F0FE)
        legacy.forEach { value ->
            val original = Color(value)
            assertEquals(original, themeColor(original, Color.Black, isDark = false))
            assertEquals(original, noticeBackground(original, isDark = false))
            assertEquals(original, noticeForeground(original, isDark = false))
        }
    }

    @Test fun darkUsesSemanticDestination() {
        assertEquals(Color(0xFF272B33),
            themeColor(Color.White, Color(0xFF272B33), isDark = true))
        assertEquals(Color.White, AppColors.OnAccent)
    }

    @Test fun noticePairsHaveReadableDarkContrast() {
        listOf(0xFFFFF3E0 to 0xFFB26A00, 0xFFE8F0FE to 0xFF254E78,
            0xFFFFEBEE to 0xFFB91C1C, 0xFFE8F5E9 to 0xFF12833B).forEach { (bg, fg) ->
            val background = noticeBackground(Color(bg), isDark = true)
            val foreground = noticeForeground(Color(fg), isDark = true)
            val contrast = (foreground.luminance() + .05f) / (background.luminance() + .05f)
            assertTrue("notice contrast=$contrast", contrast >= 4.5f)
        }
    }

    private fun contrastOf(fg: Color, bg: Color): Float =
        (maxOf(fg.luminance(), bg.luminance()) + .05f) /
            (minOf(fg.luminance(), bg.luminance()) + .05f)

    @Test fun accentFillMaintainsWhiteInkAndControlContrastInEveryPalette() {
        AppPalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = palette.colors(dark)
                assertTrue("$palette dark=$dark 白字", contrastOf(AppColors.OnAccent, colors.accent) >= 4.5f)
                listOf(colors.canvas, colors.surface, colors.chipIdle).forEach { background ->
                    assertTrue("$palette dark=$dark 强调色", contrastOf(colors.accent, background) >= 3f)
                }
            }
        }
    }

    @Test fun headerInkIsReadableAgainstEveryBand() {
        AppPalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = palette.colors(dark)
                assertTrue("$palette dark=$dark 色带", contrastOf(colors.headerInk, colors.header) >= 4.5f)
            }
        }
    }

    @Test fun headerForegroundUsesBlackOrWhiteAccordingToBackground() {
        assertEquals(Color.Black, headerForeground(Color.White))
        assertEquals(Color.White, headerForeground(Color.Black))
    }

    @Test fun searchForegroundContrastsWithTheCompositedFill() {
        AppPalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = palette.colors(dark)
                listOf(colors.header, colors.accent).forEach { header ->
                    val search = headerSearchColors(header, dark)
                    val tint = if (dark) Color.Black else Color.White
                    assertEquals(tint, search.fill.copy(alpha = 1f))
                    assertTrue(search.fill.alpha > 0f && search.fill.alpha < 1f)
                    assertTrue("$palette dark=$dark", contrastOf(search.ink, search.fill.compositeOver(header)) >= 4.5f)
                }
            }
        }
    }

    @Test fun darkHeaderUsesToneOnToneBandWithWhiteInk() {
        // 2026-12-03 真机走查：深色首页色带是亮薄荷绿，和深色页面极不协调。
        // 深色色带必须是主色的暗调，且白字（状态栏图标与标题）仍可读。
        AppPalette.entries.forEach { palette ->
            val band = palette.colors(isDark = true).header
            assertTrue("$palette 深色色带应保持暗调，实际 ${band.luminance()}", band.luminance() < 0.12f)
            assertTrue("$palette 深色色带白字对比度不足", contrastOf(Color.White, band) >= 4.5f)
        }
    }

    @Test fun lightHeaderValuesRemainUnchanged() {
        // 浅色模式保持现状（proposal「不改色值本身（浅色）」）。
        assertEquals(Color(0xFF2F7D5B), AppPalette.Moss.colors(isDark = false).header)
        assertEquals(Color(0xFF3A63C9), AppPalette.Mist.colors(isDark = false).header)
        assertEquals(Color(0xFFD35F2A), AppPalette.Ember.colors(isDark = false).header)
    }

    @Test fun installedPalettePreferenceRestoresAndFallsBackToMoss() {
        assertEquals(AppPalette.Mist, restoreAppPalette(AppPalette.Mist.name))
        assertEquals(AppPalette.Moss, restoreAppPalette(null))
        assertEquals(AppPalette.Moss, restoreAppPalette("unknown"))
    }

    @Test fun toolIconsHaveWhiteInkContrastInBothModes() {
        cn.tonglu.app.ui.tools.ToolTone.entries.forEach { tone ->
            listOf(false, true).forEach { dark ->
                assertTrue("$tone dark=$dark", contrastOf(Color.White, tone.color(dark)) >= 4.5f)
            }
        }
    }
}
