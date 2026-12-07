package cn.tonglu.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.CourseDeletion
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ClassNotesDialog
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.CourseDetailDialog
import cn.tonglu.app.ui.CourseOverlapDialog
import cn.tonglu.app.ui.CourseOverlapSelection
import cn.tonglu.app.ui.CourseSelection
import cn.tonglu.app.ui.LaunchOrigin
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.shortPlace
import cn.tonglu.app.ui.timetable.LocalTimetableAppearance
import cn.tonglu.app.ui.timetable.LocalTimetablePaint
import cn.tonglu.app.ui.timetable.TodayCourseState
import cn.tonglu.app.ui.timetable.timetableCourseFill
import cn.tonglu.app.ui.timetable.timetableInk
import cn.tonglu.app.ui.timetable.timetablePaint
import kotlinx.coroutines.delay
import java.util.Calendar
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults

@Composable
internal fun TodayClassesCard(
    courses: List<CourseDto>,
    termStart: String?,
    semesterFinished: Boolean,
    busy: Boolean,
    onImport: () -> Unit,
    onAdd: () -> Unit,
    onEditCourse: (CourseDto) -> Unit,
    deletionWeek: Int?,
    onDeleteCourse: ((CourseDeletion) -> Unit)?,
    footer: @Composable () -> Unit,
) {
    // 分钟刷新留在今日卡，课表网格继续使用自己的时间线。
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    val periods = PeriodTable.slots()
    val schedule = remember(courses, periods, termStart, now) { todaySchedule(courses, periods, termStart, now) }
    var finishedExpanded by rememberSaveable(ScheduleText.todayEpochDay()) { mutableStateOf(false) }
    var detail by remember { mutableStateOf<CourseSelection?>(null) }
    var notes by remember { mutableStateOf<CourseDto?>(null) }
    var overlapping by remember { mutableStateOf<CourseOverlapSelection?>(null) }
    val onLongPressCourse: (CourseDto) -> Unit = {
        if (onDeleteCourse != null) detail = CourseSelection(it, startsWithDelete = true)
    }
    val openDetails: (CourseDto, ContainerOrigin?) -> Unit = { course, origin ->
        detail = CourseSelection(course, origin)
    }
    val openToday: (CourseDto, ContainerOrigin?) -> Unit = { course, origin ->
        val focus = schedule.focus as? TodayScheduleFocus.Today
        if (focus?.timing?.state == TodayCourseState.Ongoing && course in focus.overlapping) {
            origin?.let(LaunchOrigin::arm)
            notes = course
        } else openDetails(course, origin)
    }

    val appearance = LocalTimetableAppearance.current
    MiuixCard(
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = MiuixCardDefaults.defaultColors(color = AppColors.Surface, contentColor = AppColors.TextPrimary),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("今日", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(ScheduleText.todayLabel(), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.height(8.dp))
        val paint = timetablePaint(appearance?.settings ?: TimetableAppearance(), AppColors.Surface)
        CompositionLocalProvider(LocalTimetablePaint provides paint) {
            Column(Modifier.fillMaxWidth()) {
                val primary = AppColors.TextPrimary
                val secondary = AppColors.TextSecondary
                val holiday = schedule.holiday
                if (holiday != null) {
                    Text("今天放假 · ${holiday.name}，调课安排以学校通知为准", style = MaterialTheme.typography.bodySmall,
                        color = secondary)
                    Spacer(Modifier.height(6.dp))
                }
                val focus = schedule.focus
                val hasHighlight = focus is TodayScheduleFocus.Today ||
                    (focus is TodayScheduleFocus.Tomorrow && focus.firstCourse != null)
                if (courses.isEmpty()) {
                    Text("还没有导入课表", color = primary, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onImport) { Text("从教务导入") }
                        OutlinedButton(onClick = onAdd) { Text("手动添加") }
                    }
                } else when (focus) {
                    is TodayScheduleFocus.Today -> {
                        val ongoing = focus.timing.state == TodayCourseState.Ongoing
                        val label = if (ongoing) "正在上课" else "下一节"
                        val progress = if (ongoing) {
                            val clock = Calendar.getInstance().apply { timeInMillis = now }
                            todayCourseProgress(
                                PeriodTable.slot(focus.course.startPeriod)?.start?.let(PeriodTable::parseMinutes),
                                PeriodTable.slot(focus.course.endPeriod)?.end?.let(PeriodTable::parseMinutes),
                                clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE),
                            )
                        } else null
                        TodayCourseHighlight(focus.course, label, focus.timing.countdown, onTap = { origin ->
                            if (focus.overlapping.size > 1) overlapping = CourseOverlapSelection(focus.overlapping, origin)
                            else openToday(focus.course, origin)
                        }, onLongPress = { onLongPressCourse(focus.course) }, overlappingCount = focus.overlapping.size,
                            progress = progress)
                    }
                    is TodayScheduleFocus.Tomorrow -> {
                        val first = focus.firstCourse
                        if (first == null) Text("明天没有课", color = primary, style = MaterialTheme.typography.bodyMedium)
                        else TodayCourseHighlight(first, "明天首节", "时间待定".takeIf { first.timeText().isBlank() },
                            onTap = { openDetails(first, it) }, onLongPress = { onLongPressCourse(first) })
                    }
                    TodayScheduleFocus.NoCourseToday -> when {
                        semesterFinished -> Text("本学期已上完", color = primary, style = MaterialTheme.typography.bodyMedium)
                        holiday == null && schedule.untimed.isEmpty() -> Text("今天没有课", color = primary, style = MaterialTheme.typography.bodyMedium)
                        else -> Unit
                    }
                }
                if (hasHighlight && (schedule.laterToday.isNotEmpty() || schedule.finished.isNotEmpty() ||
                        schedule.untimed.isNotEmpty() || schedule.holidayCourses.isNotEmpty())) {
                    Spacer(Modifier.height(8.dp))
                }
                TodayCourseRows(schedule.laterToday, openDetails, onLongPressCourse)
                if (schedule.finished.isNotEmpty()) {
                    val topPadding = if (hasHighlight && schedule.laterToday.isEmpty()) 0.dp else 4.dp
                    Row(
                        Modifier.fillMaxWidth().padding(top = topPadding).heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = if (finishedExpanded) "收起已上完课程" else "展开已上完课程") {
                                finishedExpanded = !finishedExpanded
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("已上完 ${schedule.finished.size} 节", color = secondary, style = MaterialTheme.typography.bodySmall)
                        val arrow = if (finishedExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown
                        Icon(arrow, null, tint = secondary, modifier = Modifier.size(20.dp))
                    }
                    if (finishedExpanded) TodayCourseRows(schedule.finished, openDetails, onLongPressCourse, alpha = .55f)
                }
                if (schedule.untimed.isNotEmpty()) {
                    Text("时间待定", color = secondary, style = MaterialTheme.typography.labelSmall)
                    TodayCourseRows(schedule.untimed, openDetails, onLongPressCourse, untimed = true)
                }
                TodayCourseRows(schedule.holidayCourses, openDetails, onLongPressCourse)
                if (busy) {
                    Spacer(Modifier.height(6.dp))
                    Text("正在同步课表…", color = secondary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        footer()
    }
    overlapping?.let { selection ->
        CourseOverlapDialog(selection, onSelect = openToday, onDismiss = { overlapping = null })
    }
    detail?.let {
        CourseDetailDialog(it, courses, deletionWeek, onDeleteCourse, onEditCourse) { detail = null }
    }
    notes?.let { ClassNotesDialog(it, courses) { notes = null } }
}

@Composable
private fun TodayCourseHighlight(
    course: CourseDto,
    label: String,
    countdown: String?,
    onTap: (ContainerOrigin?) -> Unit,
    onLongPress: () -> Unit,
    overlappingCount: Int = 1,
    progress: Float? = null,
) {
    val corner = 16.dp
    val shape = RoundedCornerShape(corner)
    val custom = LocalTimetablePaint.current?.legacyTiles == false
    val fill = if (custom) timetableCourseFill(course.name) else AppColors.ChipIdle
    val titleInk = timetableInk(if (custom) AppColors.OnAccent else AppColors.TextPrimary, fill)
    val detailInk = timetableInk(if (custom) AppColors.OnAccent else AppColors.TextSecondary, fill)
    val origin = rememberLaunchSource(course.id, corner, fill)
    Column(
        Modifier.fillMaxWidth().launchOrigin(origin).clip(shape).background(fill)
            .combinedClickable(role = Role.Button, onClick = { onTap(origin.capture()) }, onLongClick = onLongPress)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = detailInk.label(), style = MaterialTheme.typography.labelMedium, color = detailInk.color)
            if (countdown != null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Text(countdown, modifier = detailInk.label(), style = MaterialTheme.typography.labelMedium,
                        color = detailInk.color, textAlign = TextAlign.End)
                }
            }
        }
        Text(course.name, modifier = titleInk.label(), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold, color = titleInk.color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val time = course.timeText().replace('-', '–')
        val location = shortPlace(course.location) ?: "教室待定"
        val metadata = buildList {
            if (time.isNotBlank()) add(time)
            add(location)
            if (overlappingCount > 1) add("另有 ${overlappingCount - 1} 节同时段课程")
        }.joinToString(" · ")
        Text(metadata, modifier = detailInk.label(), style = MaterialTheme.typography.bodySmall, color = detailInk.color)
        if (progress != null) {
            val barShape = RoundedCornerShape(50)
            Box(
                Modifier.fillMaxWidth().height(3.dp).progressSemantics(progress)
                    .background(detailInk.color.copy(alpha = .25f), barShape),
            ) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(detailInk.color, barShape))
            }
        }
    }
}

@Composable
private fun TodayCourseRows(
    courses: List<CourseDto>,
    onTap: (CourseDto, ContainerOrigin?) -> Unit,
    onLongPress: (CourseDto) -> Unit,
    alpha: Float = 1f,
    untimed: Boolean = false,
) {
    if (courses.isEmpty()) return
    val custom = LocalTimetablePaint.current?.legacyTiles == false
    val primary = AppColors.TextPrimary
    val secondary = AppColors.TextSecondary
    val timeWidth = maxOf(56.dp, with(LocalDensity.current) { 42.sp.toDp() })
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        courses.forEach { course -> key(course.id) {
            val time = if (untimed) "" else course.timeText()
            val marker = if (custom) timetableCourseFill(course.name) else AppColors.Accent
            val origin = rememberLaunchSource(course.id)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).height(IntrinsicSize.Min).launchOrigin(origin)
                    .alpha(alpha).clip(RoundedCornerShape(10.dp))
                    .combinedClickable(role = Role.Button, onClick = { onTap(course, origin.capture()) }, onLongClick = { onLongPress(course) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.width(timeWidth).padding(vertical = 6.dp)) {
                    Text(time.substringBefore('-').ifEmpty { "待定" }, style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold, color = primary)
                    if (time.isNotEmpty()) {
                        Text(time.substringAfter('-'), style = MaterialTheme.typography.labelSmall, color = secondary)
                    }
                }
                Box(Modifier.width(4.dp).fillMaxHeight().background(marker, RoundedCornerShape(50)))
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(course.name, style = MaterialTheme.typography.bodyLarge, color = primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    shortPlace(course.location)?.let { location ->
                        Text(location, style = MaterialTheme.typography.bodySmall, color = secondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } }
    }
}
