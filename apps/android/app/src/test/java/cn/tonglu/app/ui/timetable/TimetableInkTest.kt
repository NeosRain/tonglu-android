package cn.tonglu.app.ui.timetable

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableInkTest {
    @Test
    fun `课程色格子文字对比度`() {
        // 场景：深色玻璃课程格覆盖明暗照片，自动课程名文字对比度至少为 4.5（#034）
        val paint = TimetablePaint(
            TimetableAppearance(background = TimetableBackground.Photo, opacity = 50),
            background = Color.Black, darkest = Color.Black, lightest = Color.White,
            courseGlass = Color(0x94121621), dark = true,
        )
        val fill = paint.fill(Color(0xFF295824))
        val ink = paint.ink(Color.White, fill)
        for (pixel in listOf(Color.Black, Color.White)) {
            val backdrop = ink.backing.compositeOver(fill.compositeOver(pixel))
            assertTrue(contrastRatio(ink.color, backdrop) >= 4.5f)
        }
    }

    @Test fun brightBackgroundGetsDarkInk() {
        assertEquals(Color.Black, timetableAutoInk(Color(0xFFE7EFFF)))
    }

    @Test fun darkBackgroundGetsLightInk() {
        assertEquals(Color.White, timetableAutoInk(Color(0xFF232A33)))
    }

    @Test fun automaticPhotoInkKeepsContrastAtBothPixelExtremes() {
        val paint = TimetablePaint(
            TimetableAppearance(background = TimetableBackground.Photo, opacity = 30),
            background = Color(0xFFBBBBBB), darkest = Color.Black, lightest = Color.White,
        )
        val fill = paint.fill(Color(0xFF295824))
        assertEquals(.3f, fill.alpha, .002f)
        val ink = paint.ink(Color.White, fill)
        assertEquals(Color.Black, ink.color)
        for (pixel in listOf(Color.Black, Color.White)) {
            val backdrop = ink.backing.compositeOver(fill.compositeOver(pixel))
            assertTrue((backdrop.luminance() + .05f) / .05f >= 4.5f)
        }
    }

    @Test fun previewTitleKeepsContrastOnBlackPhotoInLightTheme() {
        val paint = TimetablePaint(
            TimetableAppearance(background = TimetableBackground.Photo),
            background = Color.Black, darkest = Color.Black, lightest = Color.White,
            headerSurface = Color.White,
        )
        val ink = paint.headingInk(Color(0xFF18211B))
        val backdrop = paint.headerTint.compositeOver(Color.Black)
        val contrast = contrastRatio(ink.color, backdrop)
        assertTrue("preview title contrast=$contrast", contrast >= 4.5f)
    }

    @Test fun headerScrimKeepsAutomaticTitleReadableAcrossPhotoHighlightsAndShadows() {
        val settings = TimetableAppearance(background = TimetableBackground.Photo)
        for (surface in listOf(Color.White, Color(0xFF211E1A))) {
            val paint = TimetablePaint(settings, Color.White, Color.Black, Color.White, headerSurface = surface)
            val ink = paint.headingInk(Color.Gray)
            assertEquals(if (surface == Color.White) Color.Black else Color.White, ink.color)
            assertEquals(Color.Transparent, ink.outline)
            for (pixel in listOf(Color.Black, Color.White)) {
                val backdrop = paint.headerTint.compositeOver(pixel)
                assertTrue(contrastRatio(ink.color, backdrop) >= 4.5f)
            }
        }
    }

    @Test fun axisOutlineMaintainsContrastAtBothPhotoPixelExtremes() {
        for (background in listOf(Color(0xFF252525), Color(0xFFCACACA))) {
            val paint = TimetablePaint(
                TimetableAppearance(background = TimetableBackground.Photo), background,
                darkest = Color.Black, lightest = Color.White,
            )
            val ink = paint.axisInk(Color.Gray)
            val opposite = if (ink.color == Color.White) Color.Black else Color.White
            assertEquals(opposite.copy(alpha = .35f), ink.shadow)
            for (pixel in listOf(Color.Black, Color.White)) {
                val backdrop = ink.outline.compositeOver(pixel)
                val ratio = contrastRatio(ink.color, backdrop)
                assertTrue("axis contrast=$ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun weekdayOutlineAccountsForTintAboveTheGradientEnd() {
        val surface = Color.White
        val paint = TimetablePaint(
            TimetableAppearance(background = TimetableBackground.Photo),
            background = Color.Black, darkest = Color.Black, lightest = Color(0xFF404040),
            headerSurface = surface,
        )
        val ink = paint.axisInk(Color.Gray, underScrim = true)
        val top = surface.copy(alpha = timetableHeaderScrimAlpha).compositeOver(Color(0xFF404040))
        assertEquals(Color.White, ink.color)
        assertTrue(contrastRatio(ink.color, ink.outline.compositeOver(top)) >= 4.5f)
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val aLuminance = a.luminance()
        val bLuminance = b.luminance()
        return (maxOf(aLuminance, bLuminance) + .05f) / (minOf(aLuminance, bLuminance) + .05f)
    }
}
