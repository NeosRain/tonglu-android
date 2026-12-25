package cn.tonglu.app.ui.timetable

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.data.theme.TimetableTextColor
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.courseColor
import cn.tonglu.app.ui.glass.GlassPanelStyle
import cn.tonglu.app.ui.LocalLiquidTabsEnabled
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.theme.ThemeWallpaper
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import kotlin.math.pow

internal data class TimetableGlass(val backdrop: Backdrop, val style: GlassPanelStyle)
internal val LocalTimetableGlass = staticCompositionLocalOf<TimetableGlass?> { null }

internal fun emptyGlassAlpha(luminance: Float, dark: Boolean): Float {
    val range = if (dark) .4f else .3f
    val fraction = ((luminance - .1f) / range).coerceIn(0f, 1f)
    return if (dark) .40f + .26f * fraction else .58f - .22f * fraction
}

internal val LocalTimetablePaint = staticCompositionLocalOf<TimetablePaint?> { null }

@Composable
internal fun timetableInk(original: Color, fill: Color = Color.Transparent): TimetableInk =
    LocalTimetablePaint.current?.ink(original, fill) ?: TimetableInk(original)

@Composable
internal fun timetableCourseFill(name: String): Color {
    val original = courseColor(name)
    return LocalTimetablePaint.current?.fill(original) ?: original
}

internal data class TimetableInk(val color: Color, val backing: Color = Color.Transparent) {
    fun label(modifier: Modifier = Modifier): Modifier =
        if (backing.alpha == 0f) modifier else modifier.background(backing, RoundedCornerShape(3.dp))
}

internal class TimetablePaint(
    private val appearance: TimetableAppearance,
    private val background: Color,
    private val darkest: Color = background,
    private val lightest: Color = background,
    private val legacy: Boolean = false,
    private val headerSurface: Color = background,
    private val themePhoto: Boolean = false,
    private val courseGlass: Color? = null,
    private val dark: Boolean = false,
    private val headerScrim: Boolean = true,
) {
    val style: TimetableCellStyle get() = appearance.style
    val depth: Int get() = appearance.depth
    val corner: Int get() = appearance.corner
    val cellHeight: Int get() = appearance.cellHeight
    val fontPercent: Int get() = appearance.fontPercent
    val showLocation: Boolean get() = appearance.showLocation
    val showTeacher: Boolean get() = appearance.showTeacher
    val grid: Boolean get() = appearance.grid
    val glassTiles: Boolean get() = style == TimetableCellStyle.Glass && courseGlass != null
    val legacyBackdrop: Boolean get() = legacy
    val headerTint: Color = headerSurface.copy(alpha = timetableHeaderScrimAlpha)

    fun fill(original: Color): Color {
        val alpha = depth / 100f
        return when (style) {
            TimetableCellStyle.Lined,
            TimetableCellStyle.Bar -> original.copy(alpha = alpha).compositeOver(headerSurface.compositeOver(background))
            TimetableCellStyle.Solid -> original.copy(alpha = alpha)
            TimetableCellStyle.Glass -> {
                // 深色背景会吃掉颜色，同一深浅值要多铺一些才和浅色主题差不多明显
                val tint = original.copy(alpha = if (dark) alpha + (1f - alpha) * .25f else alpha)
                if (courseGlass != null) tint.compositeOver(courseGlass) else tint
            }
        }
    }

    fun headingInk(original: Color): TimetableLabelInk =
        labelInk(original, Color.Transparent, scrimAlpha = if (headerScrim) headerTint.alpha else 0f)

    fun axisInk(original: Color, marker: Color = Color.Transparent, underScrim: Boolean = false): TimetableLabelInk =
        labelInk(original, marker, fading = underScrim, softShadow = true)

    private fun labelInk(
        original: Color, fill: Color, scrimAlpha: Float = 0f, fading: Boolean = false, softShadow: Boolean = false,
    ): TimetableLabelInk {
        fun composite(base: Color, alpha: Float): Color =
            fill.compositeOver(headerTint.copy(alpha = alpha).compositeOver(base))
        val average = composite(background, if (fading) headerTint.alpha / 2 else scrimAlpha)
        val automatic = timetableAutoInk(average)
        val useThemeInk = appearance.textColor == TimetableTextColor.Auto && legacy && !themePhoto &&
            timetableContrast(original.compositeOver(average), average) >= 4.5f
        val color = when (appearance.textColor) {
            TimetableTextColor.Light -> Color.White
            TimetableTextColor.Dark -> Color.Black
            TimetableTextColor.Auto -> if (useThemeInk) original else automatic
        }
        val shadow = if (softShadow) {
            val baseInk = if (useThemeInk) automatic else color
            timetableOppositeInk(baseInk).copy(alpha = .35f)
        } else {
            Color.Transparent
        }
        if (useThemeInk) return TimetableLabelInk(color, shadow)
        val extreme = if (color == Color.White) lightest else darkest
        val base = composite(extreme, scrimAlpha)
        val worst = if (fading) {
            val tinted = composite(extreme, headerTint.alpha)
            if ((tinted.luminance() > base.luminance()) == (color == Color.White)) tinted else base
        } else {
            base
        }
        val outline = timetableInkBacking(color, worst)
        return TimetableLabelInk(color, shadow, outline)
    }

    fun ink(original: Color, fill: Color = Color.Transparent): TimetableInk = when (appearance.textColor) {
        TimetableTextColor.Light -> TimetableInk(Color.White)
        TimetableTextColor.Dark -> TimetableInk(Color.Black)
        TimetableTextColor.Auto -> when (style) {
            TimetableCellStyle.Lined,
            TimetableCellStyle.Bar -> TimetableInk(sameHueInk(original, fill.compositeOver(background)))
            TimetableCellStyle.Solid -> {
                val actual = fill.compositeOver(background)
                val color = if (timetableContrast(Color.White, actual) >= 4.5f) Color.White else Color.Black
                val worst = fill.compositeOver(if (color == Color.White) lightest else darkest)
                TimetableInk(color, timetableInkBacking(color, worst))
            }
            TimetableCellStyle.Glass -> {
                val actual = fill.compositeOver(background)
                val color = timetableAutoInk(actual)
                val worst = fill.compositeOver(if (color == Color.White) lightest else darkest)
                TimetableInk(color, timetableInkBacking(color, worst))
            }
        }
    }

    private fun sameHueInk(original: Color, backdrop: Color): Color {
        if (timetableContrast(original, backdrop) >= 4.5f) return original
        val preferred = if (dark) Color.White else Color.Black
        val target = if (timetableContrast(preferred, backdrop) >= 4.5f) preferred else timetableAutoInk(backdrop)
        for (step in 1..20) {
            val candidate = lerp(original, target, step / 20f)
            if (timetableContrast(candidate, backdrop) >= 4.5f) return candidate
        }
        return target
    }
}

internal fun timetableAutoInk(background: Color): Color =
    if (background.luminance() >= 0.179129f) Color.Black else Color.White

private fun timetableOppositeInk(ink: Color): Color = if (ink == Color.White) Color.Black else Color.White

private fun timetableContrast(ink: Color, background: Color): Float {
    val a = ink.luminance()
    val b = background.luminance()
    return (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
}

/** 在最亮或最暗的可能像素上不足 4.5:1 时，只给文字补一层底色。 */
internal fun timetableInkBacking(ink: Color, background: Color): Color {
    val whiteInk = ink == Color.White
    fun readable(color: Color): Boolean {
        val luminance = color.luminance()
        return if (whiteInk) 1.05f / (luminance + .05f) >= 4.5f else (luminance + .05f) / .05f >= 4.5f
    }
    if (readable(background)) return Color.Transparent
    val backing = if (whiteInk) Color.Black else Color.White
    var low = 0f
    var high = 1f
    repeat(8) {
        val middle = (low + high) / 2f
        if (readable(backing.copy(alpha = middle).compositeOver(background))) high = middle else low = middle
    }
    return backing.copy(alpha = high)
}

@Composable
internal fun timetableShades(): List<Color> {
    val accent = AppColors.Accent
    val hue = cn.tonglu.app.ui.theme.ThemeAccent.hsvOf(accent).hue
    return listOf(-38f, -19f, 0f, 19f, 38f, 57f).mapIndexed { index, offset ->
        Color.hsv((hue + offset + 360f) % 360f, .12f + (index % 3) * .05f, .98f - (index / 3) * .03f)
    }
}

@Composable
internal fun TimetableBackdrop(
    settings: TimetableAppearance,
    photo: TimetablePhoto?,
    themeSurface: Color,
    modifier: Modifier = Modifier,
    courseGlass: Color? = null,
    showHeaderScrim: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val canvas = AppColors.CanvasOpaque
    val dim = settings.dimPercent(AppTheme.darkState) / 100f
    val mask = Color.Black.copy(alpha = dim)
    val solid = if (settings.background == TimetableBackground.Solid) {
        settings.customArgb?.let { Color(it) } ?: timetableShades()[settings.shade]
    } else null
    val localPhoto = photo?.takeIf { settings.background == TimetableBackground.Photo }
    val glassStyle = settings.style == TimetableCellStyle.Glass
    val themePhoto = solid == null && localPhoto == null && themeSurface.alpha < 1f &&
        ThemeWallpaper.active && ThemeWallpaper.image != null
    val effectiveGlass = if (glassStyle && (localPhoto != null || themePhoto)) {
        courseGlass ?: AppColors.CourseGlass
    } else null
    val paint = timetablePaint(settings, themeSurface, solid, localPhoto, mask, effectiveGlass, showHeaderScrim)
    val header = rememberTimetableHeader()
    // 玻璃取样的是课表自己的背景图，不要求全局壁纸，只看用户开关和系统支持。
    val enabled = LocalLiquidTabsEnabled.current
    val useGlass = remember(enabled, glassStyle, localPhoto != null) {
        glassStyle && canUseNavigationGlass(enabled, Build.VERSION.SDK_INT, localPhoto != null) { isRuntimeShaderSupported() }
    }
    val layer = if (useGlass) rememberLayerBackdrop() else null
    val glass = if (layer != null && localPhoto != null) {
        TimetableGlass(layer, GlassPanelStyle(surfaceAlpha = emptyGlassAlpha(localPhoto.luminance, AppTheme.darkState)))
    } else null
    Box(modifier.timetableHeaderRoot(header)) {
        if (solid != null || localPhoto != null || dim > 0f) {
            // 只记录背景兄弟层，包含照片模糊和压暗，不包含横带和玻璃自身。
            val source = if (layer != null) Modifier.layerBackdrop(layer) else Modifier
            Box(Modifier.matchParentSize().then(source).background(solid ?: if (localPhoto != null) canvas else Color.Transparent)) {
                if (localPhoto != null) {
                    Image(localPhoto.image, null, Modifier.fillMaxSize().blur(settings.blur.dp), contentScale = ContentScale.Crop)
                }
                if (dim > 0f) Box(Modifier.matchParentSize().background(mask))
            }
        }
        if (showHeaderScrim) Box(Modifier.matchParentSize().drawTimetableHeader(header, paint.headerTint))
        CompositionLocalProvider(
            LocalTimetablePaint provides paint,
            LocalTimetableHeader provides header,
            LocalTimetableGlass provides glass,
        ) { content() }
    }
}

/** 今日仅使用课程格子的绘制规则，背景由主题卡片提供。 */
@Composable
internal fun timetablePaint(
    settings: TimetableAppearance,
    themeSurface: Color,
    solid: Color? = null,
    localPhoto: TimetablePhoto? = null,
    mask: Color = Color.Transparent,
    courseGlass: Color? = null,
    showHeaderScrim: Boolean = true,
): TimetablePaint {
    val dark = AppTheme.darkState
    val canvas = AppColors.CanvasOpaque
    val usesTheme = solid == null && localPhoto == null
    val themePhoto = usesTheme && themeSurface.alpha < 1f && ThemeWallpaper.active && ThemeWallpaper.image != null
    val themeVeil = canvas.copy(alpha = ThemeWallpaper.veilAlpha(dark))
    val themeMask = Color.Black.copy(alpha = ThemeWallpaper.dimOverlayAlpha())
    fun masked(color: Color): Color {
        val base = when {
            themePhoto -> themeSurface.compositeOver(themeMask.compositeOver(themeVeil.compositeOver(color)))
            usesTheme -> themeSurface.compositeOver(canvas)
            else -> color
        }
        return mask.compositeOver(base)
    }
    val luminance = localPhoto?.luminance ?: if (themePhoto) ThemeWallpaper.luminance else 0f
    val gray = if (luminance <= .0031308f) 12.92f * luminance else 1.055f * luminance.pow(1f / 2.4f) - .055f
    val sampled = localPhoto != null || themePhoto
    val background = masked(solid ?: Color(gray, gray, gray))
    return TimetablePaint(settings, background,
        darkest = if (sampled) masked(Color.Black) else background,
        lightest = if (sampled) masked(Color.White) else background,
        legacy = settings.background == TimetableBackground.Theme && settings.dimPercent(dark) == 0,
        headerSurface = AppColors.SurfaceOpaque,
        themePhoto = themePhoto,
        courseGlass = courseGlass,
        dark = dark,
        headerScrim = showHeaderScrim,
    )

}

@Composable
internal fun TimetableGridLines(timeWidth: Dp, dayWidth: Dp, rows: Int, rowHeight: Dp, breaks: List<TimetableBreak>) {
    val paint = LocalTimetablePaint.current ?: return
    if (!paint.grid) return
    val ink = paint.ink(AppColors.TextSecondary).color.copy(alpha = .22f)
    Canvas(Modifier.fillMaxSize()) {
        for (day in 0..7) {
            val x = (timeWidth + dayWidth * day).toPx()
            drawLine(ink, Offset(x, 0f), Offset(x, size.height))
        }
        for (period in 1..rows) {
            val top = periodTop(period, rowHeight.toPx(), breaks, 22.dp.toPx())
            drawLine(ink, Offset(timeWidth.toPx(), top), Offset(size.width, top))
            if (period == rows || breaks.any { it.afterPeriod == period }) {
                val bottom = top + rowHeight.toPx()
                drawLine(ink, Offset(timeWidth.toPx(), bottom), Offset(size.width, bottom))
            }
        }
    }
}
