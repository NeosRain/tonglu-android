package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.nav.MainTab

internal data class BottomBarMaterial(val appGlass: Boolean, val fill: Color, val outline: Color?)

internal fun bottomBarMaterial(tab: MainTab, wallpaperActive: Boolean, colors: PaletteColors): BottomBarMaterial {
    val appGlass = wallpaperActive && tab != MainTab.Books
    return BottomBarMaterial(appGlass, if (appGlass) Color.Transparent else colors.surface,
        if (wallpaperActive) null else colors.divider)
}

internal data class PaletteSwatch(val fill: Color, val ink: Color, val outline: Color, val width: Dp)

internal fun paletteSwatch(preset: AppPalette, dark: Boolean, selected: Boolean, host: PaletteColors): PaletteSwatch {
    val colors = preset.colors(dark)
    return PaletteSwatch(colors.accent, colors.onAccent,
        if (selected) host.textPrimary else host.divider, if (selected) 2.dp else 1.dp)
}

internal data class IconTileColors(val fill: Color, val ink: Color)

internal fun iconTileColors(preset: AppPalette, colors: PaletteColors, accent: Color = colors.accent): IconTileColors =
    IconTileColors(colors.chipIdle, if (preset == AppPalette.Ink) colors.textPrimary else accent)
