package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import cn.tonglu.app.ui.nav.MainTab

internal data class BottomBarMaterial(val appGlass: Boolean, val fill: Color, val outline: Color?)

internal fun bottomBarMaterial(tab: MainTab, wallpaperActive: Boolean, colors: PaletteColors): BottomBarMaterial {
    val appGlass = wallpaperActive && tab != MainTab.Books
    return BottomBarMaterial(appGlass, if (appGlass) Color.Transparent else colors.surface,
        if (wallpaperActive) null else colors.divider)
}

internal data class IconTileColors(val fill: Color, val ink: Color)

internal fun iconTileColors(preset: AppPalette, colors: PaletteColors, accent: Color = colors.accent): IconTileColors =
    IconTileColors(colors.chipIdle, if (preset == AppPalette.Ink) colors.textPrimary else accent)
