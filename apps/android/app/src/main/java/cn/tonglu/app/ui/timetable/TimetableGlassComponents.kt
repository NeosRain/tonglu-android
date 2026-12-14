package cn.tonglu.app.ui.timetable

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.nowLineSpans
import kotlinx.coroutines.delay

/** 状态只在使用它的子组件读取，避免每分钟重组整张课程网格。 */
@Composable
internal fun rememberTimetableMinute(): State<Int> = produceState(ScheduleText.nowMinutes()) {
    while (true) {
        delay(60_000L - System.currentTimeMillis() % 60_000L)
        value = ScheduleText.nowMinutes()
    }
}

@Composable
internal fun TimetableBreakPill(label: String, modifier: Modifier = Modifier) {
    val fill = AppColors.Surface.copy(alpha = .55f)
    val ink = timetableInk(AppColors.TextSecondary, fill)
    Box(modifier.height(22.dp).padding(horizontal = 2.dp, vertical = 2.dp)
        .background(fill, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center) {
        Text(label, modifier = ink.label(), style = MaterialTheme.typography.labelSmall, color = ink.color)
    }
}

/** draw 阶段读取分钟，课程块不会参与这条线的刷新。 */
@Composable
internal fun TimetableNowLine(slots: List<PeriodSlot>, breaks: List<TimetableBreak>, rowHeight: Dp, today: Int?,
    timeWidth: Dp, dayWidth: Dp, segments: List<TimetableSegment>, maxPeriod: Int) {
    if (today == null) return
    val minute = rememberTimetableMinute()
    val accent = AppColors.Accent
    val outline = AppColors.SurfaceOpaque
    Canvas(Modifier.fillMaxSize()) {
        val y = timetableTimeOffset(slots, rowHeight.toPx(), breaks, 22.dp.toPx(), minute.value) ?: return@Canvas
        val x = (timeWidth + dayWidth * (today - 1)).roundToPx().toFloat()
        val right = (timeWidth + dayWidth * today).roundToPx().toFloat()
        val inset = courseColumnInsetDp.dp.roundToPx()
        val width = dayWidth.roundToPx() - 2 * inset
        val covered = buildList {
            for (segment in segments) {
                val top = periodTop(segment.startPeriod, rowHeight.value, breaks, 22f).dp.roundToPx()
                val height = courseGridHeight(segment.startPeriod, segment.endPeriod.coerceAtMost(maxPeriod),
                    rowHeight.value, breaks, 22f).dp.roundToPx()
                val padding = 2.dp.roundToPx()
                if (y < top + padding || y > top + height - padding) continue
                val count = segment.visibleCount(width.toDp().value)
                val gap = courseColumnGapDp.dp.roundToPx()
                val tile = (width - gap * (count - 1)) / count.toFloat()
                repeat(count) { index ->
                    val start = x + inset + index * (tile + gap)
                    add(start..(start + tile))
                }
            }
        }
        for (span in nowLineSpans(x, right, covered)) {
            val start = Offset(span.start, y)
            val end = Offset(span.endInclusive, y)
            drawLine(outline, start, end, strokeWidth = 4.dp.toPx())
            drawLine(accent, start, end, strokeWidth = 2.dp.toPx())
        }
        val dot = Offset(timeWidth.toPx() - 4.dp.toPx(), y)
        drawCircle(outline, radius = 4.dp.toPx(), center = dot)
        drawCircle(accent, radius = 3.dp.toPx(), center = dot)
    }
}

/** 隐去跨休息课程所在列的胶囊片段。 */
internal fun Modifier.maskTimetableBreak(covered: List<Pair<Float, Float>>): Modifier = drawWithContent {
    var left = 0f
    covered.sortedBy { it.first }.forEach { (start, end) ->
        val right = start.coerceIn(0f, 1f) * size.width
        if (right > left) clipRect(left = left, right = right) { this@drawWithContent.drawContent() }
        left = maxOf(left, end.coerceIn(0f, 1f) * size.width)
    }
    if (left < size.width) clipRect(left = left) { this@drawWithContent.drawContent() }
}
