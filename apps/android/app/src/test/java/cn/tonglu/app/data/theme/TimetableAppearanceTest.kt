package cn.tonglu.app.data.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableAppearanceTest {
    @Test fun missingSettingsPreserveThemeAppearance() {
        val settings = TimetableAppearance.decode(null)
        assertEquals(TimetableAppearance(), settings)
        assertEquals(TimetableBackground.Theme, settings.background)
        assertEquals(TimetableTextColor.Auto, settings.textColor)
        assertEquals(100, settings.opacity)
        assertEquals(0, settings.dimPercent(false))
        assertEquals(0, settings.dimPercent(true))
    }

    @Test fun persistsUserChoicesAcrossReload() {
        val saved = TimetableAppearance(
            background = TimetableBackground.Photo, shade = 4, customArgb = 0xFF538146.toInt(),
            blur = 18, dim = 0, opacity = 65, textColor = TimetableTextColor.Light, grid = true,
        )
        assertEquals(saved, TimetableAppearance.decode(saved.encode()))
    }

    @Test fun clampsOutOfRangeSettingsAndUsesFallbackEnums() {
        val settings = TimetableAppearance.decode("Unknown|12|bad|28|-1|12|Unknown|bad")
        assertEquals(TimetableBackground.Theme, settings.background)
        assertEquals(5, settings.shade)
        assertNull(settings.customArgb)
        assertEquals(25, settings.blur)
        assertEquals(0, settings.dim)
        assertEquals(30, settings.opacity)
        assertEquals(TimetableTextColor.Auto, settings.textColor)
    }

    @Test fun customBackgroundUsesDeeperDefaultMaskInDarkMode() {
        for (source in listOf(TimetableBackground.Solid, TimetableBackground.Photo)) {
            val settings = TimetableAppearance(background = source)
            assertTrue(settings.dimPercent(true) > settings.dimPercent(false))
        }
    }
}
