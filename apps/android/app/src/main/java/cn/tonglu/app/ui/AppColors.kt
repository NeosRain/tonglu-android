package cn.tonglu.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.theme.ThemeAccent
import cn.tonglu.app.ui.theme.ThemeCanvas

/** 全应用唯一的主题口径：手动选择或跟随系统，玻璃与页面始终同步。 */
object AppTheme {
    private const val PREF_FILE = "tonglu_settings"
    private const val PREF_KEY = "dark_theme"
    private const val MODE_KEY = "theme_mode"
    private var callbacksInstalled = false

    var darkState by mutableStateOf(false)
        private set
    var modeState by mutableStateOf(ThemeMode.System)
        private set

    private fun systemDark(context: android.content.Context): Boolean =
        context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun savedMode(context: android.content.Context): ThemeMode {
        val prefs = context.getSharedPreferences(PREF_FILE, android.content.Context.MODE_PRIVATE)
        return restoreThemeMode(prefs.getString(MODE_KEY, null),
            if (prefs.contains(PREF_KEY)) prefs.getBoolean(PREF_KEY, false) else null)
    }

    fun enabled(context: android.content.Context): Boolean = resolveDark(savedMode(context), systemDark(context))

    /** 启动前同步，配置变化时也重算；无需改动 Activity 的主题主体。 */
    fun syncFrom(context: android.content.Context): Boolean {
        modeState = savedMode(context)
        darkState = resolveDark(modeState, systemDark(context))
        if (!callbacksInstalled) {
            val app = context.applicationContext
            app.registerComponentCallbacks(object : android.content.ComponentCallbacks {
                override fun onConfigurationChanged(config: android.content.res.Configuration) {
                    val night = config.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                        android.content.res.Configuration.UI_MODE_NIGHT_YES
                    darkState = resolveDark(modeState, night)
                }
                override fun onLowMemory() = Unit
            })
            callbacksInstalled = true
        }
        return darkState
    }

    fun setMode(context: android.content.Context, mode: ThemeMode) {
        context.getSharedPreferences(PREF_FILE, android.content.Context.MODE_PRIVATE)
            .edit().putString(MODE_KEY, mode.name).apply()
        modeState = mode
        darkState = resolveDark(mode, systemDark(context))
    }

    /** 兼容旧开关调用，只影响手动模式。 */
    fun setEnabled(context: android.content.Context, value: Boolean) =
        setMode(context, if (value) ThemeMode.Dark else ThemeMode.Light)
}

/** Keep the exact legacy light value while resolving the dark semantic colour at read time. */
internal fun themeColor(light: Color, dark: Color, isDark: Boolean = AppTheme.darkState): Color =
    if (isDark) dark else light

/** Notice backgrounds and their ink must adapt together; neither changes in light mode. */
internal fun noticeBackground(light: Color, isDark: Boolean = AppTheme.darkState): Color =
    if (isDark) lerp(light, Color(0xFF15171C), 0.84f) else light

internal fun noticeForeground(light: Color, isDark: Boolean = AppTheme.darkState): Color =
    if (isDark) lerp(light, Color.White, 0.62f) else light

internal data class PaletteColors(
    val canvas: Color,
    val surface: Color,
    val chipIdle: Color,
    val divider: Color,
    val accent: Color,
    val accentInk: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
) {
    val header: Color get() = surface
    val surfaceGlass: Color get() = surface
    val headerInk: Color get() = headerForeground(header)
}

internal enum class AppPalette(
    val label: String,
    val cardCorner: Dp,
    private val light: PaletteColors,
    private val dark: PaletteColors,
) {
    Alipay("克制蓝", 12.dp,
        light = PaletteColors(
            canvas = Color(0xFFF5F6F8), surface = Color(0xFFFFFFFF), chipIdle = Color(0xFFF2F3F5),
            divider = Color(0xFFEEF0F2), accent = Color(0xFF316DF7), accentInk = Color(0xFF245BDB),
            onAccent = Color(0xFFFFFFFF), textPrimary = Color(0xFF1F2329), textSecondary = Color(0xFF4E5969),
            textMuted = Color(0xFF888D96), danger = Color(0xFFF54A45),
        ),
        dark = PaletteColors(
            canvas = Color(0xFF111214), surface = Color(0xFF1C1D20), chipIdle = Color(0xFF26282C),
            divider = Color(0xFF2B2D31), accent = Color(0xFF3F74D3), accentInk = Color(0xFF7AA9FF),
            onAccent = Color(0xFFFFFFFF), textPrimary = Color(0xFFEBEDF0), textSecondary = Color(0xFFB4B9C2),
            textMuted = Color(0xFF7E848E), danger = Color(0xFFF26B7A),
        ),
    ),
    WeChat("微信绿", 8.dp,
        light = PaletteColors(
            canvas = Color(0xFFEDEDED), surface = Color(0xFFFFFFFF), chipIdle = Color(0xFFF2F2F2),
            divider = Color(0xFFE5E5E5), accent = Color(0xFF058844), accentInk = Color(0xFF047C3E),
            onAccent = Color(0xFFFFFFFF), textPrimary = Color(0xFF191919), textSecondary = Color(0xFF4C4C4C),
            textMuted = Color(0xFF888888), danger = Color(0xFFF24E4E),
        ),
        dark = PaletteColors(
            canvas = Color(0xFF111111), surface = Color(0xFF191919), chipIdle = Color(0xFF252525),
            divider = Color(0xFF2A2A2A), accent = Color(0xFF058844), accentInk = Color(0xFF3FD685),
            onAccent = Color(0xFFFFFFFF), textPrimary = Color(0xFFE6E6E6), textSecondary = Color(0xFFB2B2B2),
            textMuted = Color(0xFF7A7A7A), danger = Color(0xFFF26B7A),
        ),
    ),
    Ink("墨黑", 10.dp,
        light = PaletteColors(
            canvas = Color(0xFFF7F6F3), surface = Color(0xFFFFFFFF), chipIdle = Color(0xFFEFEEEA),
            divider = Color(0xFFECEBE6), accent = Color(0xFF1A1A1A), accentInk = Color(0xFF1A1A1A),
            onAccent = Color(0xFFFFFFFF), textPrimary = Color(0xFF1A1A1A), textSecondary = Color(0xFF555555),
            textMuted = Color(0xFF898989), danger = Color(0xFFE0453A),
        ),
        dark = PaletteColors(
            canvas = Color(0xFF121212), surface = Color(0xFF1C1C1C), chipIdle = Color(0xFF262626),
            divider = Color(0xFF2C2C2C), accent = Color(0xFFEDEDED), accentInk = Color(0xFFEDEDED),
            onAccent = Color(0xFF121212), textPrimary = Color(0xFFEDEDED), textSecondary = Color(0xFFB0B0B0),
            textMuted = Color(0xFF7C7C7C), danger = Color(0xFFF26B7A),
        ),
    );

    fun colors(isDark: Boolean): PaletteColors = if (isDark) dark else light
}

internal fun restoreAppPalette(stored: String?): AppPalette = when (stored) {
    "Porcelain" -> AppPalette.Alipay
    "Persimmon" -> AppPalette.Ink
    else -> AppPalette.entries.firstOrNull { it.name == stored } ?: AppPalette.WeChat
}

internal fun headerForeground(header: Color): Color =
    if (header.luminance() > 0.179f) Color.Black else Color.White

/** 全应用的语义色。强调色按钮使用对应的 [OnAccent]，顶栏用独立前景保证可读。 */
object AppColors {
    private val dark: Boolean get() = AppTheme.darkState
    internal val palette: PaletteColors get() = ThemeAccent.palette.colors(dark)

    val CanvasOpaque: Color get() = palette.canvas
    val Canvas: Color get() = ThemeCanvas.resolve(CanvasOpaque)

    /** 卡片可透出用户自选壁纸；全屏容器和浮层使用 [SurfaceOpaque]。 */
    val Surface: Color get() = ThemeCanvas.resolveCard(SurfaceOpaque, dark)
    val SurfaceOpaque: Color get() = palette.surface
    internal val iconTile: IconTileColors get() = iconTileColors(ThemeAccent.palette, palette, Accent)
    val ChipIdle: Color get() = palette.chipIdle
    val SurfaceGlass: Color get() = palette.surfaceGlass
    val CourseGlass: Color get() = SurfaceOpaque.copy(alpha = if (dark) .58f else .62f)
    val Accent: Color get() = if (dark) palette.accent else ThemeAccent.resolve(palette.accent, false)
    val AccentInk: Color get() = if (!dark && ThemeAccent.isCustom) Accent else palette.accentInk
    val Header: Color get() = palette.header
    val OnHeader: Color get() = palette.headerInk
    val OnAccent: Color get() = palette.onAccent
    val Danger: Color get() = palette.danger
    val Warning: Color get() = if (dark) Color(0xFFE0A33A) else Color(0xFF895600)
    val TextPrimary: Color get() = palette.textPrimary
    val TextSecondary: Color get() = palette.textSecondary
    val TextMuted: Color get() = palette.textMuted
    val NavInactive: Color get() = palette.textMuted
    val Divider: Color get() = palette.divider
}
