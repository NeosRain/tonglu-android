package cn.tonglu.app.ui.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import cn.tonglu.app.data.ScheduleText
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

internal data class CompactHeading(val title: AnnotatedString, val showScrim: Boolean)

internal fun compactHeading(showWeeks: Boolean, weekLabel: String, epochDay: Long): CompactHeading {
    if (showWeeks) return CompactHeading(AnnotatedString(weekLabel), showScrim = true)
    // 首页的 epochDay 已包含本地偏移，按 UTC 还原年月日，避免重复应用时区。
    val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = TimeUnit.DAYS.toMillis(epochDay)
    }
    val weekday = (day.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
    val title = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(ScheduleText.shortWeekday(weekday)) }
        append(" ${day.get(Calendar.MONTH) + 1}月${day.get(Calendar.DAY_OF_MONTH)}日")
    }
    return CompactHeading(title, showScrim = false)
}

internal const val timetableHeaderScrimAlpha = .72f
internal val LocalTimetableHeader = staticCompositionLocalOf<TimetableHeader?> { null }

internal class TimetableHeader {
    var root: LayoutCoordinates? = null
    var headingBottom by mutableFloatStateOf(0f)
    var weekdayBottom by mutableFloatStateOf(0f)

    fun bottomOf(child: LayoutCoordinates, includeHeight: Boolean = true): Float? =
        root?.takeIf { it.isAttached }?.localPositionOf(child, Offset.Zero)?.y
            ?.plus(if (includeHeight) child.size.height else 0)
}

@Composable
internal fun rememberTimetableHeader() = remember { TimetableHeader() }

internal fun Modifier.timetableHeaderRoot(header: TimetableHeader): Modifier =
    onGloballyPositioned { header.root = it }

@Composable
internal fun Modifier.timetableHeadingEnd(): Modifier {
    val header = LocalTimetableHeader.current ?: return this
    // 预览测量会查询裁切对齐线，标题坐标要等整张卡片实际放置后再读。
    return onGloballyPositioned { header.bottomOf(it)?.let { bottom -> header.headingBottom = bottom } }
}

@Composable
internal fun Modifier.timetableWeekdayEnd(track: Boolean = true, empty: Boolean = false): Modifier {
    val header = LocalTimetableHeader.current ?: return this
    if (!track) return this
    return onGloballyPositioned { header.bottomOf(it, includeHeight = !empty)?.let { bottom -> header.weekdayBottom = bottom } }
}

internal fun Modifier.drawTimetableHeader(header: TimetableHeader, tint: Color): Modifier = drawBehind {
    val start = header.headingBottom
    if (start > 0f) {
        val end = header.weekdayBottom.coerceAtLeast(start + 1f)
        // 标题整行使用固定透明度；从周次条开始淡出，在星期行下沿归零。
        drawRect(Brush.verticalGradient(0f to tint, start / end to tint, 1f to tint.copy(alpha = 0f), endY = end))
    }
}

internal data class TimetableLabelInk(
    val color: Color,
    val shadow: Color = Color.Transparent,
    val outline: Color = Color.Transparent,
)

@Composable
internal fun timetableHeadingInk(original: Color): TimetableLabelInk =
    LocalTimetablePaint.current?.headingInk(original) ?: TimetableLabelInk(original)

@Composable
internal fun timetableAxisInk(
    original: Color, marker: Color = Color.Transparent, underScrim: Boolean = false,
): TimetableLabelInk =
    LocalTimetablePaint.current?.axisInk(original, marker, underScrim) ?: TimetableLabelInk(original)

@Composable
internal fun TimetableLabel(
    text: String,
    ink: TimetableLabelInk,
    modifier: Modifier = Modifier,
    style: TextStyle = MiuixTheme.textStyles.main,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val radius = with(LocalDensity.current) { 1.dp.toPx() }
    val textStyle = style.copy(shadow = if (ink.shadow.alpha > 0f) Shadow(ink.shadow, blurRadius = radius) else null)
    if (ink.outline.alpha > 0f) {
        Box(modifier) {
            // 1dp 落在字形外侧，覆盖照片极值下柔影不足的区域。
            MiuixText(text, Modifier.clearAndSetSemantics { }, color = ink.outline, fontSize = fontSize,
                fontWeight = fontWeight, lineHeight = lineHeight, maxLines = maxLines, overflow = overflow,
                style = textStyle.copy(shadow = null, drawStyle = Stroke(2 * radius, join = StrokeJoin.Round)))
            MiuixText(text, color = ink.color, fontSize = fontSize, fontWeight = fontWeight,
                lineHeight = lineHeight, maxLines = maxLines, overflow = overflow, style = textStyle)
        }
    } else {
        MiuixText(text, modifier, color = ink.color, fontSize = fontSize, fontWeight = fontWeight,
            lineHeight = lineHeight, maxLines = maxLines, overflow = overflow, style = textStyle)
    }
}
