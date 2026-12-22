package cn.tonglu.app.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

/** 「我的」页顶部颜色来源：默认保留原样，也可跟随主题色或单独自定。 */
internal enum class ProfileCoverSource { Default, FollowTheme, Custom }

/** 跟随主题色 / 自定义颜色的填充方式。 */
internal enum class ProfileCoverFill { Gradient, Solid }

internal data class ProfileCoverColors(val start: Color, val end: Color)

/**
 * 「我的」页顶部大色块的外观偏好，只存本机，与全局主题色互不影响。
 *
 * 默认模式沿用原来的混合渐变（含跟随头像颜色）；后两种模式的选中颜色先经
 * [ThemeAccent.safeAccent] 校正，渐变终点再在同一色系里压深一档，保证白字
 * 在浅色和深色下都清楚。
 */
internal object ProfileCoverStyle {
    private const val PREF_FILE = "tonglu_settings"
    internal const val SOURCE_KEY = "profile_cover_source"
    internal const val FILL_KEY = "profile_cover_fill"
    internal const val CUSTOM_KEY = "profile_cover_custom_argb"
    private val DEFAULT_START_TINT = Color(0xFF285C9D)
    private val DEFAULT_END_TINT = Color(0xFF784883)

    var source by mutableStateOf(ProfileCoverSource.Default)
        private set

    var fill by mutableStateOf(ProfileCoverFill.Gradient)
        private set

    var customArgb by mutableStateOf<Int?>(null)
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val sourceText = runCatching { prefs.getString(SOURCE_KEY, null) }.getOrNull()
        val fillText = runCatching { prefs.getString(FILL_KEY, null) }.getOrNull()
        val color = runCatching { prefs.getInt(CUSTOM_KEY, 0) }.getOrNull()?.takeIf { it != 0 }
        val restored = ProfileCoverSource.entries.firstOrNull { it.name == sourceText }
        if (restored == null || (restored == ProfileCoverSource.Custom && color == null)) {
            source = ProfileCoverSource.Default
            fill = ProfileCoverFill.Gradient
            customArgb = null
            return
        }
        source = restored
        fill = ProfileCoverFill.entries.firstOrNull { it.name == fillText } ?: ProfileCoverFill.Gradient
        customArgb = color
    }

    fun selectSource(context: Context, selected: ProfileCoverSource) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putString(SOURCE_KEY, selected.name).apply()
        source = selected
    }

    fun selectFill(context: Context, selected: ProfileCoverFill) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putString(FILL_KEY, selected.name).apply()
        fill = selected
    }

    fun selectCustom(context: Context, color: Color) {
        val argb = color.toArgb()
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putString(SOURCE_KEY, ProfileCoverSource.Custom.name)
            .putInt(CUSTOM_KEY, argb).apply()
        source = ProfileCoverSource.Custom
        customArgb = argb
    }

    fun resolve(avatarColor: Color?, accent: Color, dark: Boolean,
                source: ProfileCoverSource = this.source, fill: ProfileCoverFill = this.fill): ProfileCoverColors {
        if (source == ProfileCoverSource.Default) {
            val seed = avatarColor ?: accent
            return ProfileCoverColors(
                lerp(seed, DEFAULT_START_TINT, .58f),
                lerp(seed, DEFAULT_END_TINT, .68f),
            )
        }
        val raw = when (source) {
            ProfileCoverSource.FollowTheme -> accent
            ProfileCoverSource.Custom -> customArgb?.let { Color(it) } ?: accent
            ProfileCoverSource.Default -> error("默认分支已提前返回")
        }
        val start = ThemeAccent.safeAccent(raw, dark)
        if (fill == ProfileCoverFill.Solid) return ProfileCoverColors(start, start)
        // 只会比起点更深，白字对比度不会变差；再校正一次反而会把深色模式的渐变拉平。
        return ProfileCoverColors(start, lerp(start, Color.Black, .38f))
    }
}
