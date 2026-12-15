package cn.tonglu.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.shortPlace
import cn.tonglu.app.ui.timetable.LocalTimetableAppearance
import cn.tonglu.app.ui.timetable.LocalTimetablePaint
import cn.tonglu.app.ui.timetable.TimetableInk
import cn.tonglu.app.ui.timetable.TodayCourseState
import cn.tonglu.app.ui.timetable.timetableCourseFill
import cn.tonglu.app.ui.timetable.timetableInk
import cn.tonglu.app.ui.timetable.timetableInkBacking
import cn.tonglu.app.ui.timetable.timetablePaint
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
private fun rememberTodayMinute(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
internal fun rememberTodaySchedule(courses: List<CourseDto>, termStart: String?, now: Long = rememberTodayMinute()): TodaySchedule {
    val periods = PeriodTable.slots()
    return remember(courses, periods, termStart, now) { todaySchedule(courses, periods, termStart, now) }
}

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
    importActions: (@Composable () -> Unit)? = null,
    footer: @Composable () -> Unit,
) {
    // 分钟刷新留在今日卡，课表网格继续使用自己的时间线。
    val now = rememberTodayMinute()
    val schedule = rememberTodaySchedule(courses, termStart, now)
    val periods = PeriodTable.slots()
    val emptyState = remember(schedule, courses, periods, termStart, now, semesterFinished) {
        todayEmptyState(schedule, courses, periods, termStart, now, semesterFinished)
    }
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
    Column(Modifier.fillMaxWidth().appSurface().padding(horizontal = 14.dp, vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("今日", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(ScheduleText.todayLabel(), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.height(3.dp))
        val paint = timetablePaint(
            (appearance?.settings ?: TimetableAppearance()).forSurface(homeCard = false),
            AppColors.Surface,
        )
        CompositionLocalProvider(LocalTimetablePaint provides paint) {
            Column(Modifier.fillMaxWidth()) {
                val primary = AppColors.TextPrimary
                val secondary = AppColors.TextSecondary
                val holiday = schedule.holiday
                if (holiday != null && courses.isEmpty()) {
                    Text("今天放假 · ${holiday.name}，调课安排以学校通知为准", style = MaterialTheme.typography.bodySmall,
                        color = secondary)
                    Spacer(Modifier.height(6.dp))
                }
                val focus = schedule.focus
                val highlight = when (focus) {
                    is TodayScheduleFocus.Today -> {
                        val ongoing = focus.timing.state == TodayCourseState.Ongoing
                        val progress = if (ongoing) {
                            val clock = Calendar.getInstance().apply { timeInMillis = now }
                            todayCourseProgress(
                                PeriodTable.slot(focus.course.startPeriod)?.start?.let(PeriodTable::parseMinutes),
                                PeriodTable.slot(focus.course.endPeriod)?.end?.let(PeriodTable::parseMinutes),
                                clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE),
                            )
                        } else null
                        HighlightedCourse(
                            focus.course, if (ongoing) HighlightStatus.Ongoing else HighlightStatus.Upcoming,
                            todayCourseCountdown(focus.timing.remainingMinutes, ongoing), focus.overlapping.size, progress,
                        )
                    }
                    else -> null
                }
                val hasHighlight = highlight != null
                if (courses.isEmpty()) {
                    Text("还没有导入课表", color = primary, style = MaterialTheme.typography.bodyMedium)
                    if (importActions != null) importActions() else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onImport) { Text("教务导入") }
                        FilledTonalButton(onClick = onAdd) { Text("手动添加") }
                    }
                } else if (highlight != null) {
                    TodayCourseHighlight(highlight, onTap = { origin ->
                        if (focus is TodayScheduleFocus.Today && focus.overlapping.size > 1) {
                            overlapping = CourseOverlapSelection(focus.overlapping, origin)
                        } else openToday(highlight.course, origin)
                    }, onLongPress = { onLongPressCourse(highlight.course) })
                } else if (emptyState?.status != null && emptyState.finishedLabel == null) {
                    Text(emptyState.status, color = primary, style = MaterialTheme.typography.bodyMedium)
                }
                if (hasHighlight && (schedule.laterToday.isNotEmpty() || schedule.finished.isNotEmpty() ||
                        schedule.untimed.isNotEmpty() || schedule.holidayCourses.isNotEmpty())) {
                    Spacer(Modifier.height(8.dp))
                }
                TodayCourseRows(schedule.laterToday, openDetails, onLongPressCourse)
                if (schedule.finished.isNotEmpty()) {
                    val finishedLabel = emptyState?.finishedLabel
                    val topPadding = if (finishedLabel != null || (hasHighlight && schedule.laterToday.isEmpty())) 0.dp else 4.dp
                    Row(
                        Modifier.fillMaxWidth().padding(top = topPadding).heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = if (finishedExpanded) "收起已上完课程" else "展开已上完课程") {
                                finishedExpanded = !finishedExpanded
                            },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val arrow = if (finishedExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown
                        if (finishedLabel != null && emptyState.status != null) {
                            Text(emptyState.status, Modifier.weight(1f), color = primary, style = MaterialTheme.typography.bodyMedium)
                            Text(finishedLabel, color = secondary, style = MaterialTheme.typography.bodySmall)
                            Icon(arrow, null, tint = secondary, modifier = Modifier.size(16.dp))
                        } else {
                            Text("已上完 ${schedule.finished.size} 节", color = secondary, style = MaterialTheme.typography.bodySmall)
                            Icon(arrow, null, tint = secondary, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (finishedExpanded) TodayCourseRows(schedule.finished, openDetails, onLongPressCourse, alpha = .55f)
                }
                if (schedule.untimed.isNotEmpty()) {
                    Text("时间待定", color = secondary, style = MaterialTheme.typography.labelSmall)
                    TodayCourseRows(schedule.untimed, openDetails, onLongPressCourse, untimed = true)
                }
                TodayCourseRows(schedule.holidayCourses, openDetails, onLongPressCourse)
                if (emptyState != null) {
                    Spacer(Modifier.height(3.dp))
                    val next = emptyState.nextCourse
                    if (next == null) {
                        Text(emptyState.description, color = secondary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        TodayCourseHighlight(
                            HighlightedCourse(next, HighlightStatus.Next("下次课 · ${emptyState.description}"), null),
                            onTap = { openDetails(next, it) },
                            onLongPress = { onLongPressCourse(next) },
                        )
                    }
                }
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

private sealed class HighlightStatus(val label: String) {
    data object Upcoming : HighlightStatus("下一节")
    data object Ongoing : HighlightStatus("正在上课")
    data class Next(val description: String) : HighlightStatus(description)
}

private data class HighlightedCourse(
    val course: CourseDto,
    val status: HighlightStatus,
    val countdown: TodayCourseCountdown?,
    val overlappingCount: Int = 1,
    val progress: Float? = null,
) {
    val contentKey get() = course.id to status
}

// 首页切页和 LazyColumn 回收都可能重建卡片，入场只在进程内播放一次。
private var todayCourseEntrancePlayed = false
private const val entranceStaggerMillis = 60

@Composable
private fun TodayCourseHighlight(
    highlight: HighlightedCourse,
    onTap: (ContainerOrigin?) -> Unit,
    onLongPress: () -> Unit,
) {
    val motionEnabled = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor != 0f
    val entranceState = remember { MutableTransitionState(todayCourseEntrancePlayed || !motionEnabled) }
    val entrance = rememberTransition(entranceState, label = "今日课程入场")
    val firstContentKey = remember { highlight.contentKey }
    SideEffect {
        todayCourseEntrancePlayed = true
        entranceState.targetState = true
    }

    val targetFill = timetableCourseFill(highlight.course.name)
    val fill = if (motionEnabled) {
        animateColorAsState(targetFill, tween(300), label = "今日课程底色").value
    } else targetFill
    val corner = 16.dp
    val shape = RoundedCornerShape(corner)
    val origin = rememberLaunchSource(highlight.course.id, corner, fill)
    val interaction = remember { MutableInteractionSource() }
    val scale = if (motionEnabled) {
        val pressed by interaction.collectIsPressedAsState()
        animateFloatAsState(if (pressed) .97f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "今日课程按压")
    } else null

    // 缩放只作用于绘制层，展开和收回仍使用整张卡的布局边界。
    Box(
        Modifier.fillMaxWidth().launchOrigin(origin).clip(shape)
            .combinedClickable(
                interactionSource = interaction, role = Role.Button,
                onClick = { onTap(origin.capture()) }, onLongClick = onLongPress,
            )
            .graphicsLayer {
                scaleX = scale?.value ?: 1f
                scaleY = scaleX
            }
            .clip(shape).background(fill),
    ) {
        if (motionEnabled) {
            AnimatedContent(
                targetState = highlight,
                contentKey = { it.contentKey },
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 5 })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 5 })
                },
                label = "今日课程切换",
            ) { shown ->
                TodayCourseContent(
                    shown, fill, motionEnabled,
                    entrance = entrance.takeIf { shown.contentKey == firstContentKey },
                )
            }
        } else {
            TodayCourseContent(highlight, fill, motionEnabled)
        }
    }
}

@Composable
private fun TodayCourseContent(
    highlight: HighlightedCourse,
    fill: Color,
    motionEnabled: Boolean,
    entrance: Transition<Boolean>? = null,
) {
    val (course, status, countdown, overlappingCount, progress) = highlight
    val ink = highlightInk(fill)
    val capsuleTint = AppColors.OnAccent.copy(alpha = .2f)
    val capsuleInk = highlightInk(capsuleTint.compositeOver(fill))
    val periods = if (course.startPeriod == course.endPeriod) "${course.startPeriod}"
        else "${course.startPeriod}–${course.endPeriod}"
    val label = if (status == HighlightStatus.Upcoming) "${status.label} · 第 $periods 节" else status.label
    val time = course.timeText().replace('-', '–')
    val location = shortPlace(course.location) ?: "教室待定"
    val teacher = course.teacher?.trim()?.takeIf { it.isNotEmpty() }
    val place = if (teacher == null) location else "$location · $teacher"

    val next = status is HighlightStatus.Next
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (next) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (next) 2.dp else 4.dp)) {
                Row(
                    Modifier.todayEntrance(entrance, 0).background(capsuleTint, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (status == HighlightStatus.Ongoing) TodayCoursePulse(capsuleInk, motionEnabled)
                    Text(label, modifier = capsuleInk.label(), color = capsuleInk.color, style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    course.name, modifier = ink.label(Modifier.todayEntrance(entrance, 1)),
                    style = if (next) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    color = ink.color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TodayCourseInfo(Icons.Rounded.Schedule, time.ifEmpty { "时间待定" }, ink, Modifier.todayEntrance(entrance, 2))
                TodayCourseInfo(Icons.Rounded.Place, place, ink, Modifier.todayEntrance(entrance, 3))
                if (overlappingCount > 1) {
                    Text(
                        "另有 ${overlappingCount - 1} 节同时段课程",
                        modifier = ink.label(Modifier.todayEntrance(entrance, 3)), color = ink.color,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (countdown != null) {
                TodayCountdown(
                    countdown, ink, motionEnabled, entrance?.currentState == false,
                    Modifier.todayEntrance(entrance, 4),
                )
            }
        }
        if (progress != null) {
            val fraction = if (motionEnabled) {
                animateFloatAsState(progress, tween(400), label = "今日课程进度").value
            } else progress
            Box(
                Modifier.fillMaxWidth().height(3.dp).progressSemantics(progress)
                    .background(ink.color.copy(alpha = .25f), CircleShape),
            ) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(ink.color, CircleShape))
            }
        }
    }
}

@Composable
private fun highlightInk(fill: Color): TimetableInk {
    val auto = LocalTimetableAppearance.current?.settings?.textColor
        ?.let { it == cn.tonglu.app.data.theme.TimetableTextColor.Auto } ?: true
    val ink = if (auto) {
        val white = autoInkIsWhite(fill, AppColors.Surface)
        TimetableInk(if (white) Color.White else Color.Black)
    } else timetableInk(AppColors.OnAccent, fill)
    return if (fill.alpha == 1f) ink.copy(backing = timetableInkBacking(ink.color, fill)) else ink
}

@Composable
private fun Modifier.todayEntrance(transition: Transition<Boolean>?, stage: Int): Modifier {
    if (transition == null) return this
    val fraction by transition.animateFloat(
        transitionSpec = { tween(220, delayMillis = stage * entranceStaggerMillis, easing = LinearOutSlowInEasing) },
        label = "今日课程内容入场",
    ) { shown -> if (shown) 1f else 0f }
    return graphicsLayer {
        alpha = fraction
        translationY = 8.dp.toPx() * (1f - fraction)
    }
}

@Composable
private fun TodayCourseInfo(icon: ImageVector, text: String, ink: TimetableInk, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, modifier = ink.label(Modifier.size(14.dp)), tint = ink.color)
        Text(text, modifier = ink.label(), color = ink.color, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun TodayCoursePulse(ink: TimetableInk, motionEnabled: Boolean) {
    val pulse = if (motionEnabled) {
        val transition = rememberInfiniteTransition(label = "正在上课")
        transition.animateFloat(
            initialValue = 1f, targetValue = .4f,
            animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "上课圆点",
        )
    } else null
    Box(ink.label(Modifier.size(6.dp)).graphicsLayer { alpha = pulse?.value ?: 1f }.background(ink.color, CircleShape))
}

@Composable
private fun TodayCountdown(
    countdown: TodayCourseCountdown,
    ink: TimetableInk,
    motionEnabled: Boolean,
    playEntrance: Boolean,
    modifier: Modifier,
) {
    var countingIn by remember { mutableStateOf(playEntrance) }
    val initialNumber = remember { Animatable(0, Int.VectorConverter) }
    LaunchedEffect(countdown.value) {
        if (countingIn) {
            initialNumber.animateTo(
                countdown.value,
                tween(700, delayMillis = 4 * entranceStaggerMillis, easing = LinearOutSlowInEasing),
            )
            countingIn = false
        }
    }
    Column(
        modifier.clearAndSetSemantics { contentDescription = "${countdown.value}${countdown.unit.label}" },
        horizontalAlignment = Alignment.End,
    ) {
        if (countingIn) {
            TodayCountdownNumber(initialNumber.value, ink)
        } else if (motionEnabled) {
            AnimatedContent(
                targetState = countdown, contentAlignment = Alignment.CenterEnd,
                transitionSpec = {
                    val shrinking = targetState.value * targetState.unit.minutes < initialState.value * initialState.unit.minutes
                    val direction = if (shrinking) 1 else -1
                    (slideInVertically(tween(220)) { it * direction } + fadeIn(tween(220)))
                        .togetherWith(slideOutVertically(tween(220)) { -it * direction } + fadeOut(tween(180)))
                        .using(SizeTransform(clip = true))
                },
                label = "今日课程倒计时翻牌",
            ) { shown -> TodayCountdownNumber(shown.value, ink) }
        } else {
            TodayCountdownNumber(countdown.value, ink)
        }
        Text(
            countdown.unit.label, modifier = ink.label(), color = ink.color,
            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun TodayCountdownNumber(value: Int, ink: TimetableInk) {
    Text(
        value.toString(), modifier = ink.label(), color = ink.color,
        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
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
