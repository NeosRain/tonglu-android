package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.edgeSwipeBack
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.glass.blurredScrim
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.rememberOverlayMotionImpl
import cn.tonglu.app.ui.books.CourseBooksLink
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.rememberToolPreferences
import cn.tonglu.app.ui.tools.ToolDestination
import cn.tonglu.app.ui.tools.ToolLab
import kotlinx.coroutines.launch

internal data class CourseSelection(
    val course: CourseDto,
    val origin: ContainerOrigin? = null,
    val startsWithDelete: Boolean = false,
)

internal val LocalCourseScrimUnderlay = staticCompositionLocalOf<ScrimUnderlay?> { null }

@Composable
internal fun CoursePopup(
    origin: ContainerOrigin?,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean = true,
    courseHeader: Color? = null,
    foreground: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val motion = rememberOverlayMotionImpl(
        onClose = onDismiss, predictive = OverlayMotion.enabledState, selfDrag = true,
        backEnabled = dismissEnabled, origin = origin, takePending = false,
    )
    val canDismiss = dismissEnabled && motion.canHandleBack
    val preview = OverlayMotion.enabledState && !motion.reducedMotion && canDismiss
    val underlay = LocalCourseScrimUnderlay.current
    Dialog(onDismissRequest = { if (canDismiss) motion.requestClose() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = remember(view) { checkNotNull(view.dialogWindow()) }
        DisposableEffect(window) {
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            window.clearFlags(FLAG_DIM_BEHIND)
            window.setWindowAnimations(0)
            onDispose { }
        }
        RecordDialogLaunchTouches(window)
        // 模糊施加在实际的课表底层。笔记窗口进退期间，这个宿主和它的遮罩仍保持组合。
        Box(
            Modifier.fillMaxSize().blurredScrim(.32f, window.takeIf { underlay == null }, underlay) {
                motion.shadeOpacity(includeReduced = true)
            }.edgeSwipeBack(motion.edge, enabled = OverlayMotion.enabledState && canDismiss,
                backEnabled = canDismiss, preview = preview),
        ) {
            Box(Modifier.matchParentSize().clickable(enabled = canDismiss) {
                    if (!motion.blocksInput) motion.requestClose()
                })
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp),
                contentAlignment = Alignment.Center) {
                val background = AppColors.SurfaceOpaque
                val style = coursePopupStyle(courseHeader, background)
                Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 640.dp)
                    .overlayMotion(motion, fade = false, containerColor = style.fill, destinationCorner = 24.dp,
                        // 实际格子带有截图时交叉淡入课程详情；纯坐标来源保留标题底色。
                        showOriginSnapshot = style.showSnapshot || origin != null,
                        dimBehind = false, handleGestures = false),
                    shape = RoundedCornerShape(24.dp), color = background, contentColor = AppColors.TextPrimary,
                    shadowElevation = 12.dp) {
                    Column(Modifier.fillMaxWidth()) { content(motion::requestClose) }
                }
            }
        }
    }
    foreground?.invoke()
}

@Composable
internal fun CourseDetailDialog(
    selection: CourseSelection,
    relatedCourses: List<CourseDto>,
    deletionWeek: Int?,
    onDelete: ((CourseDeletion) -> Unit)?,
    onEdit: ((CourseDto) -> Unit)? = null,
    labEnabled: Set<String> = rememberToolPreferences().labEnabled,
    onDismiss: () -> Unit,
) {
    val course = selection.course
    var afterClose by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showClassNotes by remember { mutableStateOf(false) }
    var showBanks by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(selection.startsWithDelete) }
    val week = deletionWeek?.takeIf(course::activeInWeek)
    var deleteScope by remember(week) { mutableStateOf(
        if (week == null) CourseDeleteScope.AllWeeks else CourseDeleteScope.SelectedWeek,
    ) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val accent = courseColor(course.name)
    val courseInk = headerForeground(accent)
    val foreground: (@Composable () -> Unit)? = if (showClassNotes) {
        { ClassNotesDialog(course, relatedCourses) { showClassNotes = false } }
    } else null
    CoursePopup(selection.origin, onDismiss = { onDismiss(); afterClose?.invoke() },
        courseHeader = accent, dismissEnabled = !showClassNotes && !showBanks, foreground = foreground) { close ->
        Column(Modifier.fillMaxWidth().background(accent).padding(22.dp)) {
            Text(course.name, color = courseInk, fontSize = 22.sp, lineHeight = 29.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 4,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text("${ScheduleText.weekdayLabel(course.weekday)} · 第 ${course.startPeriod}–${course.endPeriod} 节",
                color = courseInk, fontSize = 14.sp, lineHeight = 22.sp,
                modifier = Modifier.padding(top = 10.dp))
            Text(course.timeText(), color = courseInk, fontSize = 16.sp, lineHeight = 24.sp)
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (onDelete != null) AnimatedVisibility(
                visible = showDelete,
                enter = expandVertically(tween(OverlayMotion.CONTAINER_ENTER_MS, easing = ContainerEnterEasing),
                    expandFrom = Alignment.Top) +
                    fadeIn(tween(OverlayMotion.CONTAINER_ENTER_MS, easing = ContainerEnterEasing)),
                exit = shrinkVertically(tween(OverlayMotion.CONTAINER_EXIT_MS, easing = ContainerExitEasing),
                    shrinkTowards = Alignment.Top) +
                    fadeOut(tween(OverlayMotion.CONTAINER_EXIT_MS, easing = ContainerExitEasing)),
            ) {
                Column {
                    Text("删除范围", style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        CourseDeleteScope.entries.forEach { option ->
                            val enabled = showDelete && (week != null || option == CourseDeleteScope.AllWeeks)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                    selected = deleteScope == option, enabled = enabled, role = Role.RadioButton,
                                    onClick = { deleteScope = option },
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RadioButton(selected = deleteScope == option, onClick = null, enabled = enabled)
                                Text(option.label, color = if (enabled) AppColors.TextPrimary else AppColors.TextMuted)
                            }
                        }
                    }
                    if (week != null) {
                        Text("按第 ${week} 周计算", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        TextButton(onClick = { showDelete = false }) { Text("取消") }
                        Button(
                            enabled = showDelete,
                            onClick = {
                                val deletion = course.deletion(deleteScope, week)
                                afterClose = { onDelete(deletion) }
                                close()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Danger,
                                contentColor = if (AppTheme.darkState) AppColors.CanvasOpaque else AppColors.OnAccent,
                            ),
                        ) { Text("确认删除") }
                    }
                }
            }
            CourseDetailField("上课地点", course.location?.takeIf(String::isNotBlank) ?: "未填写地点")
            CourseDetailField("任课老师", course.teacher?.takeIf(String::isNotBlank) ?: "未填写老师")
            CourseDetailField("上课周次", if (course.weeks.isNotEmpty()) WeekSpec.describe(course.weeks)
                else "${course.startWeek}–${course.endWeek} 周")
            CourseBooksLink(course.name)
            TextButton(onClick = { showBanks = true }) { Text("刷题", color = AppColors.Accent) }
        }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) TextButton(enabled = !showDelete, onClick = {
                showDelete = true
                scope.launch { scroll.scrollTo(0) }
            }) {
                Text("删除课程", color = AppColors.Danger)
            }
            if (!ToolLab.isClosed(ToolDestination.Page.CourseNotes.id, labEnabled)) {
                val origin = rememberLaunchSource(course.id, 20.dp)
                TextButton(onClick = { origin.launch { showClassNotes = true } }, modifier = Modifier.launchOrigin(origin)) {
                    Text("课堂笔记", color = AppColors.Accent)
                }
            }
            if (onEdit != null) TextButton(onClick={afterClose={onEdit(course)};close()}) { Text("编辑",color=AppColors.Accent) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = close) { Text("完成", color = AppColors.Accent) }
        }
    }
    if (showBanks) {
        val model = androidx.lifecycle.viewmodel.compose.viewModel<cn.tonglu.app.data.AppViewModel>()
        val owner = cn.tonglu.app.data.SessionStore.currentOwner(androidx.compose.ui.platform.LocalContext.current)
        cn.tonglu.app.ui.learning.CourseBankScreen(owner, course.name, model.learning::schedulePracticeSync) {
            showBanks = false
        }
    }
}

@Composable
private fun CourseDetailField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = AppColors.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
        Text(value, color = AppColors.TextPrimary, fontSize = 16.sp, lineHeight = 24.sp)
    }
}


internal data class CourseOverlapSelection(val courses: List<CourseDto>, val origin: ContainerOrigin?)

/** The compact overlap chooser uses the same motion, colors and detail entry as a single course. */
@Composable
internal fun CourseOverlapDialog(selection: CourseOverlapSelection,
    onSelect: (CourseDto, ContainerOrigin?) -> Unit, onDismiss: () -> Unit) {
    CoursePopup(selection.origin, onDismiss = onDismiss) { close ->
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Text("同一时段 · ${selection.courses.size} 门课", fontSize = 20.sp, lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
            Text("课程时间有重叠，请核对学校安排。点选课程查看完整详情。",
                fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.TextSecondary,
                modifier = Modifier.padding(top = 8.dp))
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            selection.courses.forEach { course ->
                val origin = rememberLaunchSource(course.id, 18.dp)
                val fill = courseColor(course.name)
                Surface(Modifier.fillMaxWidth().launchOrigin(origin)
                    .clickable { onSelect(course, origin.capture()) },
                    shape = RoundedCornerShape(18.dp), color = fill,
                    contentColor = headerForeground(fill)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(course.name, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("${course.startPeriod}–${course.endPeriod} 节 · ${course.weekLabel()}", fontSize = 13.sp, lineHeight = 20.sp)
                        Text(course.location?.takeIf(String::isNotBlank) ?: "未填写地点", fontSize = 13.sp, lineHeight = 20.sp)
                        Text("查看详情 ›", fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = close) { Text("关闭", color = AppColors.Accent) }
        }
    }
}
