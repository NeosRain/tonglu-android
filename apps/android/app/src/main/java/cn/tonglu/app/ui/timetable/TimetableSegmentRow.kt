package cn.tonglu.app.ui.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.courseColor
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

internal val courseTileCorner = 14.dp
internal val courseTileShape = RoundedCornerShape(courseTileCorner)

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

internal fun Modifier.courseTile(color: Color): Modifier =
    clip(courseTileShape).background(color)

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
    val origin = rememberLaunchSource(course.id, courseTileCorner)
    val interaction = if (interactive) Modifier.launchOrigin(origin).combinedClickable(
        role = Role.Button,
        onClickLabel = if (hiddenCount > 0) "查看全部 ${hiddenCount + 1} 门重叠课程" else "查看课程",
        onClick = { onTap(origin.capture()) },
        onLongClick = onLongPress,
    ) else Modifier
    val paint = LocalTimetablePaint.current
    val original = courseColor(course.name)
    Box(modifier.courseTile(paint?.fill(original) ?: original).then(interaction)) {
        paint?.accentBar(original)?.let { color ->
            Spacer(Modifier.width(3.dp).fillMaxHeight().background(color))
        }
        content()
        if (hiddenCount > 0) CourseOverlapBadge(hiddenCount, Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 3.dp))
    }
}
