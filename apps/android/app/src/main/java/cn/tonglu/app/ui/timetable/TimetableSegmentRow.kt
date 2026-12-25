package cn.tonglu.app.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.courseColor
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

internal val courseTileCorner = 14.dp

@Composable
internal fun TimetableSegmentRow(
    segment: TimetableSegment,
    modifier: Modifier = Modifier,
    card: @Composable (CourseDto, Modifier, Int) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val count = segment.visibleCount(maxWidth.value)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(courseColumnGapDp.dp)) {
            segment.courses.take(count).forEach { course ->
                key(course.id) {
                    card(course, Modifier.weight(1f), segment.courses.size - count)
                }
            }
        }
    }
}

internal fun Modifier.courseTile(
    original: Color,
    fill: Color,
    style: TimetableCellStyle,
    corner: Dp,
): Modifier {
    val shape = RoundedCornerShape(corner)
    val tile = clip(shape).background(fill)
    return when (style) {
        TimetableCellStyle.Lined -> tile.border(.75.dp, original.copy(alpha = .45f), shape)
        TimetableCellStyle.Bar -> tile.drawBehind {
            val barWidth = 3.dp.toPx()
            val cap = barWidth / 2f
            val x = 4.dp.toPx() + cap
            val top = 4.dp.toPx() + cap
            val bottom = size.height - 4.dp.toPx() - cap
            drawLine(original, Offset(x, top), Offset(x, bottom), barWidth, StrokeCap.Round)
        }
        TimetableCellStyle.Solid,
        TimetableCellStyle.Glass -> tile
            .background(Brush.verticalGradient(listOf(
                Color.White.copy(alpha = .12f * fill.alpha), Color.Transparent,
            )))
            .border(.75.dp, Color.White.copy(alpha = .30f * fill.alpha), shape)
    }
}

@Composable
internal fun CourseOverlapBadge(count: Int, modifier: Modifier = Modifier) {
    Text(
        "+$count", color = AppColors.TextPrimary, fontSize = 9.sp, lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = modifier.background(AppColors.SurfaceOpaque, RoundedCornerShape(50))
            .padding(horizontal = 4.dp),
    )
}

@Composable
internal fun ReadOnlyCourseTile(
    course: CourseDto,
    hiddenCount: Int,
    modifier: Modifier = Modifier,
    onTap: (ContainerOrigin?) -> Unit,
    onLongPress: (() -> Unit)? = null,
    interactive: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val paint = LocalTimetablePaint.current
    val style = paint?.style ?: TimetableCellStyle.Lined
    val corner = paint?.corner?.dp ?: courseTileCorner
    val original = courseColor(course.name)
    val fill = paint?.fill(original) ?: original
    val origin = rememberLaunchSource(course.id, corner, fill)
    val interaction = if (interactive) Modifier.launchOrigin(origin).combinedClickable(
        role = Role.Button,
        onClickLabel = if (hiddenCount > 0) "查看全部 ${hiddenCount + 1} 门重叠课程" else "查看课程",
        onClick = { onTap(origin.capture()) },
        onLongClick = onLongPress,
    ) else Modifier
    Box(modifier.courseTile(original, fill, style, corner).then(interaction)) {
        content()
        if (hiddenCount > 0) CourseOverlapBadge(hiddenCount, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp))
    }
}
