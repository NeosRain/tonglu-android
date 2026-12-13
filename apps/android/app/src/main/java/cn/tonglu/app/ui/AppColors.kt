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

internal data class PaletteColors(
    val canvas: Color,
    val surface: Color,
    val chipIdle: Color,
    val divider: Color,
    val accent: Color,
    val accentInk: Color,
    val header: Color,
    val surfaceGlass: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val courseGlass: Color,
) {
    val headerInk: Color get() = headerForeground(header)
}

private val obsidian = PaletteColors(
    canvas = Color(0xFF090B10), surface = Color(0xFF121621), chipIdle = Color(0xFF171D2D),
    divider = Color(0xFF262E44), accent = Color(0xFF6941FF),
    accentInk = Color(0xFFA996FF), header = Color(0xFF1F1947),
    surfaceGlass = Color(0xCC171C2B), textPrimary = Color(0xFFF2F5FA),
    textSecondary = Color(0xFFA8B3C7), textMuted = Color(0xFF8592AA), danger = Color(0xFFF26B7A),
    courseGlass = Color(0xFF121621).copy(alpha = .58f),
)

internal enum class AppPalette(val label: String, private val light: PaletteColors) {
    Porcelain("晴空瓷蓝",
        PaletteColors(
            canvas = Color(0xFFF2F6FC), surface = Color.White, chipIdle = Color(0xFFE7EEF8),
            divider = Color(0xFFD8E3F2), accent = Color(0xFF1B64F2),
            accentInk = Color(0xFF1452CC), header = Color(0xFF1B64F2),
            surfaceGlass = Color(0xCCFFFFFF), textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF334155), textMuted = Color(0xFF58677E), danger = Color(0xFFD9383A),
            courseGlass = Color.White.copy(alpha = .62f),
        ),
    ),
    Persimmon("暖纸丹柿",
        PaletteColors(
            canvas = Color(0xFFF6F1E8), surface = Color(0xFFFFFDF9), chipIdle = Color(0xFFEDE6DA),
            divider = Color(0xFFE2D8C8), accent = Color(0xFFC4451C),
            accentInk = Color(0xFFA83712), header = Color(0xFFC4451C),
            surfaceGlass = Color(0xCCFFFDF8), textPrimary = Color(0xFF1E1915),
            textSecondary = Color(0xFF4A4038), textMuted = Color(0xFF695D52), danger = Color(0xFFC73232),
            courseGlass = Color(0xFFFFFDF9).copy(alpha = .70f),
        ),
    );

    fun colors(isDark: Boolean): PaletteColors = if (isDark) obsidian else light
}

internal fun restoreAppPalette(stored: String?): AppPalette =
    AppPalette.entries.firstOrNull { it.name == stored } ?: AppPalette.Porcelain

internal object DarkPalette {
    val TextPrimary = obsidian.textPrimary
    val TextSecondary = obsidian.textSecondary
    val NavInactive = obsidian.textMuted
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
    val SurfaceGlass: Color get() = palette.surfaceGlass
    val CourseGlass: Color get() = palette.courseGlass
    val Accent: Color get() = if (dark) palette.accent else ThemeAccent.resolve(palette.accent, false)
    val AccentInk: Color get() = if (!dark && ThemeAccent.isCustom) Accent else palette.accentInk
    val Header: Color get() = if (!dark && ThemeAccent.isCustom) Accent else palette.header
    val OnHeader: Color get() = headerForeground(Header)
    val OnAccent: Color get() = Color.White
    val Danger: Color get() = palette.danger
    val TextPrimary: Color get() = palette.textPrimary
    val TextSecondary: Color get() = palette.textSecondary
    val TextMuted: Color get() = palette.textMuted
    val NavInactive: Color get() = palette.textMuted
    val Divider: Color get() = palette.divider
}
