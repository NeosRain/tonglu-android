package cn.tonglu.app.ui.glass

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import cn.tonglu.app.ui.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DarkGlassBarsTest {
    @Test
    fun scrollFadeClampsToTheScrollRange() {
        assertEquals(0f, topBarFadeFraction(-5f, 120f, reduceMotion = false), 0f)
        assertEquals(0f, topBarFadeFraction(0f, 120f, reduceMotion = false), 0f)
        assertEquals(.5f, topBarFadeFraction(60f, 120f, reduceMotion = false), 0f)
        assertEquals(1f, topBarFadeFraction(120f, 120f, reduceMotion = false), 0f)
        assertEquals(1f, topBarFadeFraction(200f, 120f, reduceMotion = false), 0f)
    }

    @Test
    fun glassNavigationTintStaysTranslucentInBothThemes() {
        listOf(false, true).forEach { dark ->
            val surface = AppPalette.Alipay.colors(dark).surface
            assertTrue(GlassTokens.navigationSurface(surface, dark, glass = true).alpha <= .40f)
        }
    }

    @Test
    fun reducedMotionUsesOnlyTransparentAndScrolledStates() {
        assertEquals(0f, topBarFadeFraction(0f, 120f, reduceMotion = true), 0f)
        assertEquals(1f, topBarFadeFraction(1f, 120f, reduceMotion = true), 0f)
    }

    @Test
    fun `非玻璃导航使用不透明面板`() {
        // 场景：明暗主题下关闭玻璃导航，底栏使用面板实色（四大板块配色）
        listOf(false, true).forEach { dark ->
            val surface = AppPalette.Alipay.colors(dark).surface
            val fallback = GlassTokens.navigationSurface(surface, dark, glass = false)
            assertEquals(surface, fallback.copy(alpha = 1f))
            assertEquals(1f, fallback.alpha, 0f)
        }
    }

    @Test
    fun glassNavigationLabelsContrastWithBlackAndWhiteBackdrops() {
        AppPalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val colors = palette.colors(dark)
                val tint = GlassTokens.navigationSurface(colors.surface, dark, glass = true)
                val ink = colors.textPrimary
                val selected = GlassTokens.navigationGlassAccent(colors.accentInk, ink)
                val inactive = if (dark) GlassTokens.DarkNavigationInactive else ink
                val contrast = GlassTokens.navigationBackdropContrast(dark)
                val brightness = GlassTokens.navigationBackdropBrightness(dark)
                val indicator = GlassTokens.navigationGlassIndicator(dark)
                listOf(0f, 1f).forEach { sample ->
                    // Kyant colorControls 调整对比度、亮度后，再叠加表面染色和选中胶囊。
                    val tone = (sample - .5f) * contrast + .5f + brightness
                    val background = tint.compositeOver(Color(tone, tone, tone))
                    assertReadable(inactive, background, "$palette dark=$dark sample=$sample inactive")
                    assertReadable(selected, background, "$palette dark=$dark sample=$sample selected label")
                    assertReadable(selected, indicator.compositeOver(background), "$palette dark=$dark sample=$sample indicator")
                }
            }
        }
    }

    private fun assertReadable(ink: Color, background: Color, label: String) {
        val inkLightness = ink.luminance()
        val bgLightness = background.luminance()
        val ratio = (maxOf(inkLightness, bgLightness) + .05f) / (minOf(inkLightness, bgLightness) + .05f)
        assertTrue("$label contrast=$ratio", ratio >= 4.5f)
    }

    @Test
    fun disabledSettingSkipsTheShaderProbe() {
        assertFalse(canUseNavigationGlass(enabled = false, sdk = 33, wallpaperActive = true) { error("unexpected shader probe") })
    }

    @Test
    fun olderAndroidSkipsTheShaderProbe() {
        assertFalse(canUseNavigationGlass(enabled = true, sdk = 32, wallpaperActive = true) { error("unexpected shader probe") })
    }

    @Test
    fun supportedAndroidStillRequiresRuntimeShaders() {
        assertFalse(canUseNavigationGlass(enabled = true, sdk = 33, wallpaperActive = true) { false })
        assertTrue(canUseNavigationGlass(enabled = true, sdk = 33, wallpaperActive = true) { true })
    }
}
