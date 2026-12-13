package cn.tonglu.app.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.restoreAppPalette
import kotlin.math.max
import kotlin.math.min

/** 主题配色和既有自定义强调色共用原来的本机外观偏好。 */
internal object ThemeAccent {
    private const val PREF_FILE = "tonglu_settings"
    private const val PRESET_KEY = AppearanceMigration.PALETTE_KEY
    private const val PREF_KEY = "theme_accent_argb"
    private const val CUSTOM_KEY = "theme_custom_accent"

    var palette by mutableStateOf(restoreAppPalette(null))
        private set

    /** 浅色下白字压上去仍 ≥4.5 的最高亮度（给色值量化留余量）。 */
    private const val MAX_LUMINANCE = 0.174f

    /** 深色强调色压在最亮的 ChipIdle 上需要至少 3:1。 */
    private const val MIN_DARK_LUMINANCE = 0.17f

    /** 深色下白字压在强调色上的最高亮度。 */
    private const val MAX_DARK_LUMINANCE = 0.174f

    var rawArgb by mutableStateOf<Int?>(null)
        private set

    var isCustom by mutableStateOf(false)
        private set

    fun load(context: Context) {
        // 必须先于读取：老用户旧自定义色 / 玻璃开关在这里一次性迁到新外观，
        // 之后由版本标记锁住，用户再改不会被覆盖（见 AppearanceMigration）。
        AppearanceMigration.apply(context)
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        palette = restoreAppPalette(prefs.getString(PRESET_KEY, null))
        rawArgb = prefs.getInt(PREF_KEY, 0).takeIf { it != 0 }
        isCustom = rawArgb != null && prefs.getBoolean(CUSTOM_KEY, true)
    }

    fun selectPalette(context: Context, selected: AppPalette) {
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putString(PRESET_KEY, selected.name).putBoolean(CUSTOM_KEY, false).apply()
        palette = selected
        isCustom = false
    }

    /** 拖动自定义滑杆时异步写入，避免每帧阻塞 UI。 */
    fun select(context: Context, color: Color) {
        val argb = color.toArgb()
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE).edit()
            .putInt(PREF_KEY, argb).putBoolean(CUSTOM_KEY, true).apply()
        rawArgb = argb
        isCustom = true
    }

    fun resolve(defaultColor: Color, dark: Boolean): Color =
        rawArgb?.takeIf { isCustom }?.let { safeAccent(Color(it), dark) } ?: defaultColor

    /** 把任意颜色夹到「白字可读 / 深色底可见」的亮度区间，色相不变。 */
    fun safeAccent(raw: Color, dark: Boolean): Color {
        val current = raw.luminance()
        if (!dark) {
            return if (current <= MAX_LUMINANCE) raw else darkenTo(raw, MAX_LUMINANCE)
        }
        return when {
            current < MIN_DARK_LUMINANCE -> lightenTo(raw, MIN_DARK_LUMINANCE)
            current > MAX_DARK_LUMINANCE -> darkenTo(raw, MAX_DARK_LUMINANCE)
            else -> raw
        }
    }

    /** 自定义滑杆的明度上限：再往上白字就不够 4.5:1 了，所以直接不许拖上去。 */
    fun maxValueFor(hue: Float, saturation: Float): Float {
        var low = 0f
        var high = 1f
        repeat(20) {
            val mid = (low + high) * .5f
            if (Color.hsv(hue, saturation, mid).luminance() <= MAX_LUMINANCE) low = mid else high = mid
        }
        return low.coerceAtLeast(.12f)
    }

    fun hsvOf(color: Color): Hsv {
        val r = color.red
        val g = color.green
        val b = color.blue
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val delta = high - low
        val hue = when {
            delta < 0.00001f -> 0f
            high == r -> 60f * (((g - b) / delta) % 6f)
            high == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        val saturation = if (high <= 0.00001f) 0f else delta / high
        return Hsv(hue, saturation, high)
    }

    private fun darkenTo(raw: Color, target: Float): Color {
        var low = 0f
        var high = 1f
        repeat(22) {
            val mid = (low + high) * .5f
            if (lerp(raw, Color.Black, mid).luminance() > target) low = mid else high = mid
        }
        return lerp(raw, Color.Black, high)
    }

    private fun lightenTo(raw: Color, target: Float): Color {
        var low = 0f
        var high = 1f
        repeat(22) {
            val mid = (low + high) * .5f
            if (lerp(raw, Color.White, mid).luminance() < target) low = mid else high = mid
        }
        return lerp(raw, Color.White, high)
    }
}

internal data class Hsv(val hue: Float, val saturation: Float, val value: Float)
