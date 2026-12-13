package cn.tonglu.app.ui.theme

import androidx.compose.ui.graphics.Color
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.coursePalette
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.themedCourseColor
import cn.tonglu.app.ui.whiteContrastOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainAppearanceTest {
    @Test fun wallpaperTransparencyAndClearWorkWithEitherNavigationStyle() {
        val previous = ThemeCanvas.wallpaperActive
        val base = AppPalette.Porcelain.colors(isDark = true).canvas
        try {
            for (glass in listOf(false, true)) {
                assertEquals(glass, canUseNavigationGlass(glass, 35) { true })
                ThemeCanvas.setActive(true)
                assertTrue(ThemeCanvas.resolve(base).alpha < 1f)
                ThemeCanvas.setActive(false)
                assertEquals(base, ThemeCanvas.resolve(base))
            }
        } finally {
            ThemeCanvas.setActive(previous)
        }
    }

    @Test fun courseTintFollowsPaletteModeAndCustomAccent() {
        val base = coursePalette.first()
        val porcelain = themedCourseColor(base, AppPalette.Porcelain.colors(isDark = false).accent)
        assertNotEquals(porcelain, themedCourseColor(base, AppPalette.Persimmon.colors(isDark = false).accent))
        assertNotEquals(porcelain, themedCourseColor(base, AppPalette.Porcelain.colors(isDark = true).accent))
        val custom = ThemeAccent.safeAccent(Color.Magenta, dark = false)
        assertNotEquals(porcelain, themedCourseColor(base, custom))
    }

    @Test fun themedCourseTilesStayOpaqueWithReadableWhiteText() {
        for (palette in AppPalette.entries) for (dark in listOf(false, true)) {
            val accent = palette.colors(dark).accent
            for (base in coursePalette) {
                val tile = themedCourseColor(base, accent)
                assertEquals(1f, tile.alpha, 0f)
                assertTrue("$palette dark=$dark", whiteContrastOf(tile) >= 4.5f)
            }
        }
    }
}
