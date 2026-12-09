package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.OriginAlertDialog

import cn.tonglu.app.ui.LocalMainNavigationBottomPadding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.*
import cn.tonglu.app.ui.diary.DiaryState
import cn.tonglu.app.ui.home.widgets.*
import cn.tonglu.app.ui.tools.HomeToolShortcuts
import cn.tonglu.app.ui.tools.ToolCatalog
import cn.tonglu.app.ui.tools.ToolTile
import cn.tonglu.app.ui.tools.ToolEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Text

// 主页配色统一放 HomeCards.kt（HomeAccent / HomeMuted），这里不再重复声明。

@Composable
internal fun HomeScreen(
    state: AppUiState,
    search: String,
    onAdd: () -> Unit,
    onEditCourse: (CourseDto)->Unit,
    courseEditor: @Composable () -> Unit,
    onDeleteCourse: (CourseDeletion, (Result<() -> Unit>) -> Unit) -> Unit,
    onRescheduleCourse: (CourseDto, CourseDto, (Boolean, String) -> Unit) -> Unit,
    onImport: () -> Unit,
    showImportPrompt: Boolean,
    onDismissImportPrompt: () -> Unit,
    onImportBoth: () -> Unit,
    onSetTermStart: (String?) -> Unit,
    onEditPeriods: () -> Unit,
    shortcuts: List<ToolEntry>,
    onOpenTool: (ToolEntry) -> Unit,
    openingServiceId: String? = null,
    topInset: Dp = 0.dp,
    examStore: cn.tonglu.app.data.exam.ExamStore,
    onOpenExamCalendar: () -> Unit,
    onOpenExam: (cn.tonglu.app.data.exam.ExamEvent) -> Unit,
    // 成绩入口从学习页搬到首页（用户要求：成绩属于首页）；plan/56 §2.4 再降为周课表标题旁的「成绩 ›」。
    scoreDemo: Boolean = false,
    onOpenScores: () -> Unit = {},
    onTimetableAppearance: (() -> Unit)? = null,
    editor: HomeWidgetEditor,
    active: Boolean,
    columns: Int,
    diary: DiaryState,
    onOpenDiary: (String) -> Unit,
    communityHighlights: @Composable () -> Unit,
) {
    // 今天周几、放假横幅都得跟着跨天刷新 —— 写死成 remember{} 的话，
    // 进程活到第二天，「今天」这一列和假期横幅都还停在昨天（与周次不自动切换同源）。
    var today by remember { mutableIntStateOf(ScheduleText.todayWeekday()) }
    var holidayToday by remember { mutableStateOf(Holidays.holidayAt(System.currentTimeMillis())) }
    var epochDay by remember { mutableLongStateOf(ScheduleText.todayEpochDay()) }
    var weekFilter by rememberSaveable { mutableIntStateOf(state.currentWeek ?: 0) }
    LaunchedEffect(state.termStart, state.currentWeek, state.scheduleImportRevision) {
        // 导入完成、读到学期日期或进入新的教学周时默认看当前周。
        // 普通重组和手动切周不会触发，保留用户正在浏览的周次。
        weekFilter = state.currentWeek ?: 0
    }
    var showTermStartDialog by remember { mutableStateOf(false) }
    var fullscreenTimetable by rememberSaveable { mutableStateOf(false) }
    var timetableOrigin by remember { mutableStateOf(Rect.Zero) }
    var timetableBounds by remember { mutableStateOf(Rect.Zero) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var deleteMessage by remember { mutableStateOf<Job?>(null) }
    val deleteCourse: (CourseDeletion) -> Unit = { deletion ->
        onDeleteCourse(deletion) { result ->
            deleteMessage?.cancel()
            deleteMessage = scope.launch {
                result.fold(
                    onSuccess = { undo ->
                        val action = withTimeoutOrNull(5_000L) {
                            snackbar.showSnackbar("已删除", actionLabel = "撤销", duration = SnackbarDuration.Indefinite)
                        }
                        if (action == SnackbarResult.ActionPerformed) undo()
                    },
                    onFailure = { snackbar.showSnackbar(it.toFriendlyMessage()) },
                )
            }
        }
    }
    // 分钟心跳由今日卡片和时间线自行持有；首页只在日期变化时更新。
    val nowMinutes = remember(epochDay) { ScheduleText.nowMinutes() }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
            // 跨天：把"今天周几"和假期横幅一起换过来。
            // 周次不在这里重算 —— 它在 AppViewModel 里（TongluApp 的心跳调 refreshWeek()），
            // 因为首页离屏两页就会被销毁，靠首页兜不住。
            val day = ScheduleText.todayEpochDay()
            if (day != epochDay) {
                epochDay = day
                today = ScheduleText.todayWeekday()
                holidayToday = Holidays.holidayAt(System.currentTimeMillis())
            }
        }
    }
    val week = weekFilter.takeIf { it > 0 }
    val todayForGrid = if (week != null && week == state.currentWeek) today else null
    // 列头日期/「休」标跟随所选周（此前锚死本周，切到别的周日期不动）
    val gridWeekStart = remember(weekFilter, state.termStart) {
        week?.let { ScheduleText.weekStartOfTerm(state.termStart, it) }
    }

    val visible = remember(state.courses, weekFilter, search) {
        state.courses
            .filter { week == null || it.activeInWeek(week) }
            .filter {
                search.isBlank() || it.name.contains(search, true) ||
                    it.location.orEmpty().contains(search, true) ||
                    it.teacher.orEmpty().contains(search, true)
            }
    }
    val lastCourseWeek = remember(state.courses) {
        state.courses.maxOfOrNull { it.weeks.maxOrNull() ?: it.endWeek }
    }
    val semesterFinished = week != null && lastCourseWeek != null && week > lastCourseWeek
    val emptyMessage = when {
        state.courses.isEmpty() -> "还没有导入课表"
        semesterFinished -> "本学期已上完"
        search.isNotBlank() -> "没搜到这门课，换个词或切到全部周次看看"
        else -> "这一周没有课"
    }
    val weekLabel = when {
        week == null -> if (state.termStart.isNullOrBlank()) "未设置开学日期" else "全部周次"
        week == state.currentWeek -> "第 $week 周"
        else -> "第 $week 周"
    }

    if (showTermStartDialog) {
        TermStartDialog(
            initial = state.termStart,
            onDismiss = { OverlayDismissGuard.arm(); showTermStartDialog = false },
            onConfirm = { value -> OverlayDismissGuard.arm(); onSetTermStart(value); showTermStartDialog = false },
        )
    }

    if (fullscreenTimetable) {
        FullscreenTimetableDialog(
            originBounds = timetableOrigin,
            returnBounds = timetableBounds,
            courses = visible,
            allCourses = state.courses, termStart = state.termStart, search = search,
            emptyMessage = emptyMessage,
            weekFilter = weekFilter,
            currentWeek = state.currentWeek,
            weekLabel = weekLabel,
            onWeekChange = { weekFilter = it },
            nowMinutes = nowMinutes,
            today = todayForGrid,
            weekStartMillis = gridWeekStart,
            onSetTermStart = { showTermStartDialog = true },
            onEditPeriods = onEditPeriods,
            onAdd = onAdd,
            onImport = onImport,
            onEditCourse = onEditCourse,
            courseEditor = courseEditor,
            onRescheduleCourse = onRescheduleCourse,
            // AnimatedTimetableWindow.close 内部已 arm（BACK / 下拉 / 关闭按钮共用），
            // 这里再包一层防御未来新增的关闭路径 —— 重复 arm 无害（只是重置冷却起点）。
            onDismiss = { OverlayDismissGuard.arm(); fullscreenTimetable = false },
            onDeleteCourse = deleteCourse,
            snackbar = snackbar,
        )
    } else courseEditor()

    var showWeeklyPreview by rememberSaveable { mutableStateOf(false) }
    val searchingCourses = search.isNotBlank()
    val layout = editor.layout
    val hasClassroom = layout.items.any { it.type == HomeWidgetType.CLASSROOM }
    val calendar = layout.items.firstOrNull { it.type == HomeWidgetType.CALENDAR }
    val hasExam = layout.items.any { it.type == HomeWidgetType.EXAM }
    val calendarHasExam = calendar?.size == HomeWidgetSize.MEDIUM
    val now = rememberHomeMinute()
    val loadWidgets = active && editor.loaded
    val meta = if (loadWidgets && (hasClassroom || calendar != null)) rememberHomeClassroomMeta(now) else null
    val classroom = if (loadWidgets && hasClassroom) rememberHomeClassroomSummary(now, meta?.value) else null
    if (active && (hasExam || calendarHasExam)) {
        LaunchedEffect(examStore) { examStore.reload() }
    }
    val recentExam = if (calendarHasExam) rememberHomeExam(examStore, now, pinnedOnly = false) else null
    val pinnedExam = if (hasExam) rememberHomeExam(examStore, now, pinnedOnly = true) else null
    val weeklyPreview: @Composable () -> Unit = {
        TimetableCard(
            courses = visible,
            allCourses = state.courses, termStart = state.termStart, search = search,
            emptyMessage = emptyMessage,
            semesterFinished = semesterFinished,
            weekLabel = weekLabel,
            weekFilter = weekFilter,
            currentWeek = state.currentWeek,
            onWeekChange = { weekFilter = it },
            onSetTermStart = { showTermStartDialog = true },
            onExpand = { bounds -> timetableOrigin = bounds; fullscreenTimetable = true },
            onBoundsChanged = { timetableBounds = it },
            nowMinutes = nowMinutes,
            onImport = onImport,
            onAdd = onAdd,
            onEditCourse = onEditCourse,
            today = todayForGrid,
            weekStartMillis = gridWeekStart,
            onEditPeriods = onEditPeriods,
            onDeleteCourse = deleteCourse,
            onAppearance = onTimetableAppearance,
            onOpenScores = onOpenScores.takeIf { searchingCourses },
            scoreDemo = scoreDemo,
        )
    }
    Box(modifier = Modifier.fillMaxSize()) {
        HomeWidgetGrid(
            editor = editor, active = active, columns = columns, topInset = topInset,
            beforeWidgets = {
                if (ToolCatalog.classroomMatch(search)) item(key = "classroom_search_result", span = { GridItemSpan(2) }) {
                    ToolTile(ToolCatalog.classroom, onOpenTool, Modifier.fillMaxWidth())
                }
                holidayToday?.let { span -> item(key = "holiday", span = { GridItemSpan(maxLineSpan) }) { HolidayBanner(span) } }
                if (showImportPrompt) item(key = "academic_import_prompt", span = { GridItemSpan(maxLineSpan) }) {
                    ImportPromptCard(onImportBoth, onDismissImportPrompt)
                }
                if (searchingCourses) item(key = "weekly_search", span = { GridItemSpan(maxLineSpan) }) { weeklyPreview() }
            },
            afterWidgets = {
                if (!searchingCourses) {
                    item(key = "course_entries", span = { GridItemSpan(maxLineSpan) }) {
                        Row {
                            TextButton(onClick = { showWeeklyPreview = !showWeeklyPreview }) {
                                Text(if (showWeeklyPreview) "收起周课表" else "周课表")
                            }
                            TextButton(onClick = onOpenScores) { TimetableScoreLabel(scoreDemo) }
                        }
                    }
                    if (showWeeklyPreview) item(key = "weekly_preview", span = { GridItemSpan(maxLineSpan) }) { weeklyPreview() }
                }
            },
        ) { item ->
            when (item.type) {
                HomeWidgetType.SCHEDULE -> TodayClassesCard(
                    courses = state.courses,
                    semesterFinished = state.currentWeek != null && lastCourseWeek != null && state.currentWeek > lastCourseWeek,
                    termStart = state.termStart,
                    busy = state.busy,
                    onImport = onImport,
                    onAdd = onAdd,
                    onEditCourse = onEditCourse,
                    deletionWeek = state.currentWeek,
                    onDeleteCourse = deleteCourse,
                    onOpenWeek = {
                        timetableOrigin = Rect.Zero
                        timetableBounds = Rect.Zero
                        fullscreenTimetable = true
                    },
                )
                HomeWidgetType.CLASSROOM -> ClassroomWidget(classroom) { onOpenTool(ToolCatalog.classroom) }
                HomeWidgetType.CALENDAR -> CalendarWidget(
                    now, meta, item.size, recentExam, onOpenExamCalendar, onOpenExam,
                )
                HomeWidgetType.EXAM -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    HomeExamSummary(pinnedExam, onOpenExamCalendar, onOpenExam)
                }
                HomeWidgetType.COMMUNITY -> communityHighlights()
                HomeWidgetType.TOOLS -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    HomeToolShortcuts(shortcuts, onOpenTool, openingServiceId)
                }
                HomeWidgetType.DIARY -> {
                    val data = diary.data
                    if (data != null) DiaryHomeCard(data, diary.now, item.size == HomeWidgetSize.MEDIUM, onOpenDiary)
                    else Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
                        WidgetCaption("日记／习惯")
                        WidgetCaption(diary.error ?: "正在读取…",
                            if (diary.error == null) AppColors.TextSecondary else AppColors.Danger)
                    }
                }
            }
        }
        if (!fullscreenTimetable) {
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                .padding(bottom = LocalMainNavigationBottomPadding.current))
        }
    }
}

@Composable
private fun TermStartDialog(initial: String?, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var value by remember { mutableStateOf(initial.orEmpty()) }
    OriginAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置开学日期") },
        text = {
            Column {
                Text("填本学期第 1 周周一的日期，用来算现在是第几周。例如：2026-09-01", style = MaterialTheme.typography.bodySmall, color = HomeMuted)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.take(10) },
                    singleLine = true,
                    label = { Text("开学日期") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = { TextButton(onClick = { closeWith { onConfirm(value.trim().ifBlank { null }) } }) { Text("保存") } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )
}

