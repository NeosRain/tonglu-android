package cn.tonglu.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import cn.tonglu.app.ui.timetable.timetableCourseFill
import cn.tonglu.app.ui.timetable.timetableInk

/** 单节保留课名和教室；多节有空间时再补教师。 */
@Composable
internal fun CourseCardContent(course: CourseDto,
    singlePeriod: Boolean = course.startPeriod == course.endPeriod) {
    CourseTileText(course, Modifier.padding(horizontal = 4.dp, vertical = 5.dp), showTeacher = !singlePeriod)
}

@Composable
internal fun OverlapCardContent(course: CourseDto, hasBadge: Boolean) {
    CourseTileText(course, Modifier.padding(
        start = 3.dp, end = 3.dp, top = if (hasBadge) 16.dp else 5.dp, bottom = 2.dp,
    ))
}

private val courseTitleAutoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 12.sp, stepSize = 0.5.sp)

@Composable
private fun CourseTileText(course: CourseDto, modifier: Modifier, showTeacher: Boolean = false) {
    val ink = timetableInk(AppColors.OnAccent, timetableCourseFill(course.name))
    BoxWithConstraints(Modifier.fillMaxSize().then(modifier)) {
        val textHeight = maxHeight.value / LocalDensity.current.fontScale
        // 先给两行课名留出 28sp，再按 11sp 一行为教室分配高度。
        val locationLines = if (textHeight >= 50f) 2 else 1
        val location = shortPlace(course.location)
        val teacherHeight = 28f + (if (location == null) 0 else locationLines * 11) + 12f
        val teacher = course.teacher?.takeIf { showTeacher && textHeight >= teacherHeight && it.isNotBlank() }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            // Column 先测量无 weight 的教室和教师，再将剩余高度交给课名。
            BasicText(course.name, modifier = ink.label(Modifier.weight(1f, fill = false)),
                style = MaterialTheme.typography.bodySmall.copy(color = ink.color, lineHeight = TextUnit.Unspecified,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                maxLines = 2, overflow = TextOverflow.Ellipsis, autoSize = courseTitleAutoSize)
            location?.let {
                Text("@$it", modifier = ink.label(), color = ink.color, fontSize = 9.sp, lineHeight = 11.sp,
                    textAlign = TextAlign.Center, maxLines = locationLines, overflow = TextOverflow.Ellipsis)
            }
            teacher?.let {
                Text(it, modifier = ink.label(), color = ink.color, fontSize = 9.sp, lineHeight = 12.sp,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
