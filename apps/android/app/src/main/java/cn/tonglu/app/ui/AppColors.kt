package cn.tonglu.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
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
    if (isDark) lerp(light, AppColors.OnAccent, 0.62f) else light

// 色带、强调文字、页面及卡片取自 apps/web/public/brand/theme.css。
internal data class PaletteColors(
    val canvas: Color,
    val surface: Color,
    val chipIdle: Color,
    val divider: Color,
    val accent: Color,
    val accentInk: Color,
    val header: Color,
) {
    val headerInk: Color get() = headerForeground(header)
}

internal enum class AppPalette(val label: String, private val light: PaletteColors, private val dark: PaletteColors) {
    Moss("苔林绿",
        PaletteColors(
            canvas = Color(0xFFEEF2EC), surface = Color.White, chipIdle = Color(0xFFF4F6F2),
            divider = Color(0xFFDFE5DC), accent = Color(0xFF2F7D5B),
            accentInk = Color(0xFF27694D), header = Color(0xFF2F7D5B),
        ),
        PaletteColors(
            canvas = Color(0xFF111713), surface = Color(0xFF18211B), chipIdle = Color(0xFF202A23),
            divider = Color(0xFF2B372F), accent = Color(0xFF40805C),
            // 深色色带用主色的暗调，和深色页面自然过渡；白字压上去仍 ≥12:1。
            accentInk = Color(0xFF6CC39A), header = Color(0xFF1F3A2B),
        ),
    ),
    Mist("雾蓝",
        PaletteColors(
            canvas = Color(0xFFEDF1F7), surface = Color.White, chipIdle = Color(0xFFF4F6FA),
            divider = Color(0xFFE1E6EE), accent = Color(0xFF3A63C9),
            accentInk = Color(0xFF345DBF), header = Color(0xFF3A63C9),
        ),
        PaletteColors(
            canvas = Color(0xFF121722), surface = Color(0xFF1A2130), chipIdle = Color(0xFF222A3A),
            divider = Color(0xFF2C3547), accent = Color(0xFF5472BB),
            accentInk = Color(0xFF8AABFB), header = Color(0xFF22395A),
        ),
    ),
    Ember("暖灰橙",
        PaletteColors(
            canvas = Color(0xFFF2F1EF), surface = Color.White, chipIdle = Color(0xFFF6F5F3),
            divider = Color(0xFFE5E2DD), accent = Color(0xFFBD5122),
            accentInk = Color(0xFFA84118), header = Color(0xFFD35F2A),
        ),
        PaletteColors(
            canvas = Color(0xFF171512), surface = Color(0xFF211E1A), chipIdle = Color(0xFF2A2621),
            divider = Color(0xFF38332C), accent = Color(0xFFB05E36),
            accentInk = Color(0xFFF08A58), header = Color(0xFF3B2418),
        ),
    );

    fun colors(isDark: Boolean): PaletteColors = if (isDark) dark else light
}

internal fun restoreAppPalette(stored: String?): AppPalette =
    AppPalette.entries.firstOrNull { it.name == stored } ?: AppPalette.Moss

internal object DarkPalette {
    val Danger: Color = Color(0xFFE06C6C)
    val TextPrimary: Color = Color(0xFFEDEFF3)
    val TextSecondary: Color = Color(0xFFA8AEBA)
    val TextMuted: Color = Color(0xFF8A919D)
    val NavInactive: Color = Color(0xFF9AA1AC)
}

internal fun headerForeground(header: Color): Color =
    if (header.luminance() > 0.179f) Color.Black else Color.White

/** 全应用的语义色。强调色按钮上的 [OnAccent] 恒白，顶栏用独立前景保证可读。 */
object AppColors {
    private val dark: Boolean get() = AppTheme.darkState
    private val palette: PaletteColors get() = ThemeAccent.palette.colors(dark)

    val CanvasOpaque: Color get() = palette.canvas
    val Canvas: Color get() = ThemeCanvas.resolve(CanvasOpaque)

    /** 卡片可透出用户自选壁纸；全屏容器和浮层使用 [SurfaceOpaque]。 */
    val Surface: Color get() = ThemeCanvas.resolveCard(SurfaceOpaque, dark)
    val SurfaceOpaque: Color get() = palette.surface
    val ChipIdle: Color get() = palette.chipIdle
    val Accent: Color get() = ThemeAccent.resolve(palette.accent, dark)
    val AccentInk: Color get() = if (ThemeAccent.isCustom) {
        if (dark) lerp(Accent, Color.White, .65f) else Accent
    } else palette.accentInk
    val Header: Color get() = if (ThemeAccent.isCustom) Accent else palette.header
    val OnHeader: Color get() = headerForeground(Header)
    val OnAccent: Color get() = Color.White
    val Danger: Color get() = if (dark) DarkPalette.Danger else Color(0xFFD14343)
    val TextPrimary: Color get() = if (dark) DarkPalette.TextPrimary else Color(0xFF17181C)
    val TextSecondary: Color get() = if (dark) DarkPalette.TextSecondary else Color(0xFF3E4247)
    val TextMuted: Color get() = if (dark) DarkPalette.TextMuted else Color(0xFF858B96)
    val NavInactive: Color get() = if (dark) DarkPalette.NavInactive else Color(0xFF535B66)
    val Divider: Color get() = palette.divider
}
