package cn.tonglu.app.data.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableAppearanceTest {
    @Test fun `没改过外观的人看到格线款式`() {
        // 场景：从未保存过外观设置，读取后默认使用格线款式和新的格子参数（issue #174）
        val settings = TimetableAppearance.decode(null)
        assertEquals(TimetableAppearance(), settings)
        assertEquals(TimetableBackground.Theme, settings.background)
        assertEquals(TimetableTextColor.Auto, settings.textColor)
        assertEquals(TimetableCellStyle.Lined, settings.style)
        assertEquals(16, settings.depth)
        assertTrue(settings.grid)
        assertEquals(56, settings.cellHeight)
        assertEquals(14, settings.corner)
        assertEquals(100, settings.fontPercent)
        assertTrue(settings.showLocation)
        assertTrue(settings.showTeacher)
        assertEquals(0, settings.dimPercent(false))
        assertEquals(0, settings.dimPercent(true))
    }

    @Test fun `旧设置用了背景图的人仍是玻璃款式`() {
        // 场景：旧版保存了背景图或纯色外观，升级后仍以玻璃款式呈现且不迁移旧不透明度（issue #174）
        val photo = TimetableAppearance.decode("Photo|2||6||65|Auto|false")
        assertEquals(TimetableCellStyle.Glass, photo.style)
        assertEquals(38, photo.depth)
        assertEquals(TimetableBackground.Photo, photo.background)
        assertEquals(false, photo.grid)

        val solid = TimetableAppearance.decode("Solid|3||0||80|Light|true")
        assertEquals(TimetableCellStyle.Glass, solid.style)
        assertEquals(9, solid.depth)
        assertEquals(TimetableTextColor.Light, solid.textColor)
        assertTrue(solid.grid)
    }

    @Test fun `换款式后深浅和格线回到该款式默认`() {
        // 场景：用户调过深浅和网格线后换款式，只有深浅和网格线回到新款式默认（issue #174）
        val tuned = TimetableAppearance(
            style = TimetableCellStyle.Bar, background = TimetableBackground.Photo,
            depth = 40, grid = true, gridCustomized = true,
        )
        val lined = tuned.withStyle(TimetableCellStyle.Lined)
        assertEquals(TimetableCellStyle.Lined, lined.style)
        assertEquals(16, lined.depth)
        assertTrue(lined.grid)
        assertEquals(false, lined.gridCustomized)

        val glass = tuned.withStyle(TimetableCellStyle.Glass)
        assertEquals(38, glass.depth)
        assertEquals(false, glass.grid)

        val solid = tuned.withStyle(TimetableCellStyle.Solid)
        assertEquals(100, solid.depth)
        assertEquals(false, solid.grid)

        val bar = tuned.copy(style = TimetableCellStyle.Solid).withStyle(TimetableCellStyle.Bar)
        assertEquals(18, bar.depth)
        assertEquals(false, bar.grid)
    }

    @Test fun `换款式不影响格子高度圆角和字号`() {
        // 场景：用户调好高度、圆角、字号和显示开关，切换款式时这些项保持不变（issue #174）
        val tuned = TimetableAppearance(
            style = TimetableCellStyle.Solid, background = TimetableBackground.Photo, depth = 60,
            cellHeight = 72, corner = 10, fontPercent = 115,
            showLocation = false, showTeacher = false, textColor = TimetableTextColor.Dark,
            grid = true, gridCustomized = true,
        )
        val next = tuned.withStyle(TimetableCellStyle.Glass)
        assertEquals(72, next.cellHeight)
        assertEquals(10, next.corner)
        assertEquals(115, next.fontPercent)
        assertEquals(false, next.showLocation)
        assertEquals(false, next.showTeacher)
        assertEquals(TimetableTextColor.Dark, next.textColor)
        assertEquals(TimetableBackground.Photo, next.background)
    }

    @Test fun `手动关掉格线后仍然记住`() {
        // 场景：格线款式默认开启网格，用户手动关闭并保存后重新读取仍然关闭（issue #174）
        val off = TimetableAppearance().copy(grid = false, gridCustomized = true)
        val restored = TimetableAppearance.decode(off.encode())
        assertEquals(TimetableCellStyle.Lined, restored.style)
        assertEquals(false, restored.grid)
        assertTrue(restored.gridCustomized)

        val solidOn = off.withStyle(TimetableCellStyle.Solid).copy(grid = true, gridCustomized = true)
        val reloaded = TimetableAppearance.decode(solidOn.encode())
        assertEquals(TimetableCellStyle.Solid, reloaded.style)
        assertTrue(reloaded.grid)
        assertTrue(reloaded.gridCustomized)
    }

    @Test fun `保存再读出来每一项都不变`() {
        // 场景：保存包含全部格子设置的外观后重新读取，每一项都保持一致（issue #174）
        val saved = TimetableAppearance(
            background = TimetableBackground.Photo, shade = 4, customArgb = 0xFF538146.toInt(),
            blur = 18, dim = 12, textColor = TimetableTextColor.Light,
            style = TimetableCellStyle.Bar, depth = 47, cellHeight = 80, corner = 6, fontPercent = 125,
            showLocation = false, showTeacher = false, grid = true, gridCustomized = true,
        )
        assertEquals(saved, TimetableAppearance.decode(saved.encode()))
    }

    @Test fun `设置内容损坏时用默认外观`() {
        // 场景：本机保存的外观内容损坏或枚举未知，读取时不崩溃并回到默认外观（issue #174）
        assertEquals(TimetableAppearance(), TimetableAppearance.decode("损坏的外观设置"))
        assertEquals(TimetableAppearance(), TimetableAppearance.decode(""))
        assertEquals(TimetableAppearance(), TimetableAppearance.decode(
            "Unknown|bad|bad|bad|bad|bad|Unknown|bad|Unknown|bad|bad|bad|bad|bad|bad|bad",
        ))
    }

    @Test fun clampsOutOfRangeSettingsAndUsesFallbackEnums() {
        val settings = TimetableAppearance.decode(
            "Unknown|12|bad|28|-1||Unknown|bad|Solid|999|999|-1|999|bad|bad|bad",
        )
        assertEquals(TimetableBackground.Theme, settings.background)
        assertEquals(5, settings.shade)
        assertNull(settings.customArgb)
        assertEquals(25, settings.blur)
        assertEquals(0, settings.dim)
        assertEquals(TimetableTextColor.Auto, settings.textColor)
        assertEquals(TimetableCellStyle.Solid, settings.style)
        assertEquals(100, settings.depth)
        assertEquals(88, settings.cellHeight)
        assertEquals(0, settings.corner)
        assertEquals(130, settings.fontPercent)
        assertTrue(settings.showLocation)
        assertTrue(settings.showTeacher)
        assertEquals(false, settings.grid)
    }

    @Test fun customBackgroundUsesDeeperDefaultMaskInDarkMode() {
        for (source in listOf(TimetableBackground.Solid, TimetableBackground.Photo)) {
            val settings = TimetableAppearance(background = source)
            assertTrue(settings.dimPercent(true) > settings.dimPercent(false))
        }
    }
}
