package cn.tonglu.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.ui.timetable.LocalTimetablePaint
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.ui.timetable.TimetableInk
import cn.tonglu.app.ui.timetable.TimetablePaint

/** 色条款式给左侧竖条（4dp 边距 + 3dp 宽）让位，文字不压在竖条上。 */
private fun textStart(paint: TimetablePaint?, normal: Int) =
    (if (paint?.style == TimetableCellStyle.Bar) 8 else normal).dp

private fun textEnd(paint: TimetablePaint?, normal: Int) =
    (if (paint?.style == TimetableCellStyle.Bar) 2 else normal).dp

/** 单节保留课名和教室；多节有空间时再补教师。 */
@Composable
internal fun CourseCardContent(course: CourseDto,
    singlePeriod: Boolean = course.startPeriod == course.endPeriod) {
    val paint = LocalTimetablePaint.current
    CourseTileText(
        course,
        Modifier.padding(start = textStart(paint, 4), end = textEnd(paint, 4), top = 5.dp, bottom = 5.dp),
        showLocation = paint?.showLocation ?: true,
        showTeacher = (paint?.showTeacher ?: true) && !singlePeriod,
    )
}

@Composable
internal fun OverlapCardContent(course: CourseDto, hasBadge: Boolean) {
    val paint = LocalTimetablePaint.current
    CourseTileText(course, Modifier.padding(
        start = textStart(paint, 3), end = textEnd(paint, 3), top = if (hasBadge) 16.dp else 5.dp, bottom = 2.dp,
    ), showLocation = paint?.showLocation ?: true, showTeacher = false)
}

@Composable
private fun CourseTileText(course: CourseDto, modifier: Modifier, showLocation: Boolean, showTeacher: Boolean) {
    val paint = LocalTimetablePaint.current
    val original = courseColor(course.name)
    val fill = paint?.fill(original) ?: original
    val ink = paint?.ink(original, fill) ?: TimetableInk(AppColors.OnAccent)
    val scale = (paint?.fontPercent ?: 100) / 100f
    // 换款式时左右边距会变，已有的格子只更新宽度、不更新位置，所以按款式重建。
    key(paint?.style) {
        BoxWithConstraints(Modifier.fillMaxSize().then(modifier)) {
            val textHeight = maxHeight.value / LocalDensity.current.fontScale
            // 先给两行课名留出 28sp，再按 11sp 一行为教室分配高度。
            val locationLines = if (textHeight >= 50f * scale) 2 else 1
            val location = if (showLocation) shortPlace(course.location) else null
            val teacherHeight = 28f * scale + (if (location == null) 0f else locationLines * 11f * scale) + 12f * scale
            val teacher = course.teacher?.takeIf { showTeacher && textHeight >= teacherHeight && it.isNotBlank() }
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                // Column 先测量无 weight 的教室和教师，再将剩余高度交给课名。
                BasicText(course.name, modifier = ink.label(Modifier.weight(1f, fill = false)),
                    style = MaterialTheme.typography.bodySmall.copy(color = ink.color, lineHeight = TextUnit.Unspecified,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = (10f * scale).sp,
                        maxFontSize = (12f * scale).sp,
                        stepSize = (0.5f * scale).sp,
                    ),
                )
                location?.let {
                    Text("@$it", modifier = ink.label(), color = ink.color,
                        fontSize = (9f * scale).sp, lineHeight = (11f * scale).sp,
                        textAlign = TextAlign.Center, maxLines = locationLines, overflow = TextOverflow.Ellipsis)
                }
                teacher?.let {
                    Text(it, modifier = ink.label(), color = ink.color,
                        fontSize = (9f * scale).sp, lineHeight = (12f * scale).sp,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
