package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.components.AppTextField
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolVisitorBanner

import android.animation.ValueAnimator
import android.os.Build
import android.util.Log
import cn.tonglu.app.ui.OriginAlertDialog

import cn.tonglu.app.ui.LocalMainNavigationBottomPadding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.topEdgeFade
import cn.tonglu.app.ui.glass.topBarScrollPx
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.tonglu.app.data.*
import cn.tonglu.app.data.schedule.ScheduleController
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.TimetableStart
import cn.tonglu.app.data.school.timetableEmptyGuide
import cn.tonglu.app.data.school.usesLiaodongData
import cn.tonglu.app.data.diary.DiaryData
import cn.tonglu.app.data.diary.DiaryDates
import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamSettings
import cn.tonglu.app.data.exam.ExamSubjects
import cn.tonglu.app.ui.*
import cn.tonglu.app.ui.community.CommunityResource
import cn.tonglu.app.ui.learning.FloorHint
import cn.tonglu.app.ui.learning.FloorOverview
import cn.tonglu.app.ui.learning.HomeFloorState
import cn.tonglu.app.ui.learning.rememberFloorOverview
import cn.tonglu.app.ui.tools.HomeToolShortcuts
import cn.tonglu.app.ui.tools.ToolCatalog
import cn.tonglu.app.ui.tools.ToolTile
import cn.tonglu.app.ui.tools.ToolEntry
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import top.yukonga.miuix.kmp.basic.Text
import java.io.IOException

// 主页配色统一放 HomeCards.kt（HomeAccent / HomeMuted），这里不再重复声明。

@Composable
internal fun HomeScreen(
    scheduleController: ScheduleController,
    busy: Boolean,
    search: String,
    onAdd: () -> Unit,
    onEditCourse: (CourseDto)->Unit,
    courseEditor: @Composable () -> Unit,
    onDeleteCourse: (CourseDeletion, (Result<() -> Unit>) -> Unit) -> Unit,
    onRescheduleCourse: (CourseDto, CourseDto, (Boolean, String) -> Unit) -> Unit,
    onImport: () -> Unit,
    onFileImport: () -> Unit,
    onRequestJw: () -> Unit,
    showImportPrompt: Boolean,
    onDismissImportPrompt: () -> Unit,
    onFinishImportPrompt: () -> Unit,
    onImportBoth: () -> Unit,
    onSetTermStart: (String?) -> Unit,
    onEditPeriods: () -> Unit,
    shortcuts: List<ToolEntry>,
    labEnabled: Set<String> = emptySet(),
    onOpenTool: (ToolEntry) -> Unit,
    openingServiceId: String? = null,
    topInset: Dp = 0.dp,
    safeTop: Dp = 0.dp,
    headerHidden: () -> Float = { 0f },
    backdrop: LayerBackdrop? = null,
    active: Boolean = true,
    examStore: cn.tonglu.app.data.exam.ExamStore,
    quizOwner: String,
    quizHomeVisible: Boolean,
    openQuizFloor: (Boolean) -> Unit,
    floorState: HomeFloorState,
    // 成绩入口从学习页搬到首页（用户要求：成绩属于首页）；plan/56 §2.4 再降为周课表标题旁的「成绩 ›」。
    onOpenScores: () -> Unit = {},
    onTimetableAppearance: (() -> Unit)? = null,
    highlights: CommunityResource<List<PostDto>>?,
    onOpenPost: (PostDto) -> Unit,
    onOpenCommunity: () -> Unit,
    diaryData: DiaryData?,
    diaryNow: Long,
    onOpenDiary: (String) -> Unit,
    editingWidgets: Boolean,
    onWidgetEditingChange: (Boolean) -> Unit,
    widgetShopOpen: Boolean,
    onWidgetShopChange: (Boolean) -> Unit,
    timetableRequest: Int = 0,
    timetableCourseId: String? = null,
) {
    val schools = LocalSchoolNavigation.current
    val school = schools?.school
    val jwAccess = schools?.access(SchoolFeature.JW)
    val scoreAccess = schools?.access(SchoolFeature.SCORE)
    val jointImport = school.usesLiaodongData() && jwAccess?.canOpen != false && scoreAccess?.canOpen != false
    // 账号的学校还没查到时先不显示，免得「选好学校」闪一下。
    val showStart = showImportPrompt && schools != null && (school != null || schools.assignmentReady) && schools.postRestriction == null
    val startTimetable: (TimetableStart) -> Unit = { start ->
        when (start) {
            TimetableStart.PICK_SCHOOL -> schools?.sheetOpen = true
            TimetableStart.JW -> onImport()
            TimetableStart.FILE -> onFileImport()
            TimetableStart.MANUAL -> onAdd()
            TimetableStart.REQUEST -> onRequestJw()
        }
    }
    val scheduleState = scheduleController.state.collectAsStateWithLifecycle().value
    // 今天周几、放假横幅都得跟着跨天刷新 —— 写死成 remember{} 的话，
    // 进程活到第二天，「今天」这一列和假期横幅都还停在昨天（与周次不自动切换同源）。
    var today by remember { mutableIntStateOf(ScheduleText.todayWeekday()) }
    var holidayToday by remember { mutableStateOf(Holidays.holidayAt(System.currentTimeMillis())) }
    var epochDay by remember { mutableLongStateOf(ScheduleText.todayEpochDay()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var weekFilter by rememberSaveable { mutableIntStateOf(scheduleState.currentWeek ?: 0) }
    LaunchedEffect(scheduleState.termStart, scheduleState.currentWeek, scheduleState.scheduleImportRevision) {
        // 导入完成、读到学期日期或进入新的教学周时默认看当前周。
        // 普通重组和手动切周不会触发，保留用户正在浏览的周次。
        weekFilter = scheduleState.currentWeek ?: 0
    }
    var showTermStartDialog by remember { mutableStateOf(false) }
    var fullscreenTimetable by rememberSaveable { mutableStateOf(false) }
    var locatedCourse by rememberSaveable { mutableStateOf<String?>(null) }
    var openedRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(active, timetableRequest) {
        if (active && openedRequest != timetableRequest) {
            openedRequest = timetableRequest
            val target = scheduleState.courses.find { it.id == timetableCourseId }
            locatedCourse = target?.name
            weekFilter = scheduleState.currentWeek?.takeIf { target == null || target.activeInWeek(it) }
                ?: target?.weeks?.minOrNull() ?: target?.startWeek ?: 0
            fullscreenTimetable = true
        }
    }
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
    val todayForGrid = if (week != null && week == scheduleState.currentWeek) today else null
    // 列头日期/「休」标跟随所选周（此前锚死本周，切到别的周日期不动）
    val gridWeekStart = remember(weekFilter, scheduleState.termStart) {
        week?.let { ScheduleText.weekStartOfTerm(scheduleState.termStart, it) }
    }

    val visible = remember(scheduleState.courses, weekFilter, search) {
        scheduleState.courses
            .filter { week == null || it.activeInWeek(week) }
            .filter {
                search.isBlank() || it.name.contains(search, true) ||
                    it.location.orEmpty().contains(search, true) ||
                    it.teacher.orEmpty().contains(search, true)
            }
    }
    val lastCourseWeek = remember(scheduleState.courses) {
        scheduleState.courses.maxOfOrNull { it.weeks.maxOrNull() ?: it.endWeek }
    }
    val semesterFinished = week != null && lastCourseWeek != null && week > lastCourseWeek
    val emptyMessage = when {
        scheduleState.courses.isEmpty() -> "还没有导入课表"
        semesterFinished -> "本学期已上完"
        search.isNotBlank() -> "没搜到这门课，换个词或切到全部周次看看"
        else -> "这一周没有课"
    }
    val beforeTerm = ScheduleText.teachingWeek(scheduleState.termStart, System.currentTimeMillis()) == 0
    val weekLabel = when {
        week != null -> "第 $week 周"
        scheduleState.termStart.isNullOrBlank() -> "未设置开学日期"
        beforeTerm -> "还没开学"
        else -> "全部周次"
    }

    if (showTermStartDialog) {
        TermStartDialog(
            initial = scheduleState.termStart,
            onDismiss = { OverlayDismissGuard.arm(); showTermStartDialog = false },
            onConfirm = { value -> OverlayDismissGuard.arm(); onSetTermStart(value); showTermStartDialog = false },
        )
    }

    if (fullscreenTimetable) {
        FullscreenTimetableDialog(
            originBounds = timetableOrigin,
            returnBounds = timetableBounds,
            courses = locatedCourse?.let { name -> visible.filter { it.name == name } } ?: visible,
            allCourses = scheduleState.courses, termStart = scheduleState.termStart, search = locatedCourse ?: search,
            emptyMessage = emptyMessage,
            weekFilter = weekFilter,
            currentWeek = scheduleState.currentWeek,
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
            onDismiss = { OverlayDismissGuard.arm(); locatedCourse = null; fullscreenTimetable = false },
            onDeleteCourse = deleteCourse,
            snackbar = snackbar,
        )
    } else courseEditor()

    val widgetStore = remember(context) { HomeWidgetStore(context) }
    var savedLayout by remember { mutableStateOf<HomeWidgetLayout?>(null) }
    LaunchedEffect(widgetStore) {
        widgetStore.layouts.catch { error ->
            if (error !is IOException) throw error
            Log.w("HomeWidgets", "小组件布局读取失败", error)
            snackbar.showSnackbar("暂时无法读取小组件布局")
        }.collect { savedLayout = it }
    }
    var draft by remember { mutableStateOf<HomeWidgetLayout?>(null) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var savingOrder by remember { mutableStateOf(false) }
    var shopDragging by remember { mutableStateOf(false) }
    val dragSession = remember { Any() }
    val persisted = savedLayout ?: HomeWidgetLayout.Default
    val layout = draft ?: persisted
    val ready = savedLayout != null && !savingOrder && !shopDragging
    val motion = scope.coroutineContext[MotionDurationScale]?.scaleFactor != 0f &&
        (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())
    val listState = rememberLazyListState()
    var showUpgradeHint by rememberSaveable(editingWidgets) { mutableStateOf(false) }
    LaunchedEffect(editingWidgets, savedLayout != null) {
        if (editingWidgets && savedLayout != null && !showUpgradeHint) {
            try {
                if (widgetStore.consumeUpgradeHint()) {
                    showUpgradeHint = true
                    listState.requestScrollToItem(0)
                }
            } catch (error: IOException) {
                Log.w("HomeWidgets", "小组件升级提示读取失败", error)
                snackbar.showSnackbar("暂时无法读取小组件升级提示")
            }
        }
    }
    val classroomVisible by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo.any { it.key == HomeWidgetId.Classroom.key }
        }
    }
    val classroomStatus = schools?.access(SchoolFeature.CLASSROOM)?.label ?: "暂无可用数据".takeUnless { school.usesLiaodongData() }
    // 空教室可能是唯一一页，不能等空卡进入视口后才发起查询。
    val contextEnabled = savedLayout != null && HomeWidgetId.Context.key !in layout.hidden
    val classroomActive = active && classroomStatus == null && (contextEnabled || classroomVisible || widgetShopOpen)
    val freeRoomsState = rememberHomeFreeRooms(classroomActive)
    val freeRooms = freeRoomsState.count.takeIf { classroomStatus == null }
    val quote = rememberPullRefreshQuote()
    val exam = rememberHomeExam(examStore)
    val events by examStore.events.collectAsStateWithLifecycle()
    val contextExams = if (ExamSettings.enabledState) events else emptyList()
    val pages = rememberContextPages(scheduleState.courses, scheduleState.termStart, contextExams, freeRooms)
    val display = contextDisplay(pages, editingWidgets)
    val canMap = schools?.access(SchoolFeature.MAP)?.canOpen == true
    val renderedKeys = layout.visibleKeys.filterNot {
        (it == HomeWidgetId.Context.key && display == ContextDisplay.Hidden) ||
            (it == HomeWidgetId.Exams.key && !ExamSettings.enabledState && !editingWidgets) ||
            (it == HomeWidgetId.Classroom.key && classroomStatus != null)
    }
    val closeShop = { onWidgetShopChange(false) }
    BackHandler(active && (widgetShopOpen || editingWidgets)) {
        if (widgetShopOpen) closeShop() else onWidgetEditingChange(false)
    }
    fun updateLayout(change: (HomeWidgetLayout) -> HomeWidgetLayout) {
        scope.launch {
            try {
                widgetStore.update(change)
            } catch (error: IOException) {
                Log.w("HomeWidgets", "小组件布局保存失败", error)
                snackbar.showSnackbar("小组件布局未保存，请重试")
            }
        }
    }

    fun openWidgetTool(id: HomeWidgetId) {
        val destination = id.tool
        onOpenTool(ToolCatalog.entries.first { it.destination == destination })
    }

    val timetable: @Composable (LaunchSource) -> Unit = {
        DisposableEffect(Unit) {
            onDispose { timetableBounds = Rect.Zero }
        }
        TimetableCard(
            courses = visible,
            allCourses = scheduleState.courses, termStart = scheduleState.termStart, search = search,
            emptyMessage = emptyMessage,
            semesterFinished = semesterFinished,
            weekLabel = weekLabel,
            weekFilter = weekFilter,
            currentWeek = scheduleState.currentWeek,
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
            // 成绩入口：§2.4 从首页独立卡片降为「周课表」标题旁的「成绩 ›」（功能保留）。
            onOpenScores = onOpenScores,
            scoreDemo = scheduleState.scoreSource == "demo",
            onAppearance = onTimetableAppearance,
            scoreStatus = scoreAccess?.label,
            epochDay = epochDay,
            emptyPanel = { TimetableEmptyPanel(school.timetableEmptyGuide(), startTimetable) },
        )
    }
    val widgets = listOf(
        HomeWidget(HomeWidgetId.Context, preview = {
            val first = pages.firstOrNull()
            WidgetPreview(first?.title ?: "此刻暂无提醒", first?.hint, first?.let { "此刻 · ${it.kind.label}" })
        }) { source ->
            if (display == ContextDisplay.Placeholder) {
                HomeWidgetPanel { WidgetPreview("此刻暂无提醒") }
            } else {
                ContextCard(pages, canMap, labEnabled) { destination ->
                    source.launch { onOpenTool(ToolCatalog.entries.first { it.destination == destination }) }
                }
            }
        },
        HomeWidget(HomeWidgetId.Exams, preview = {
            val countdown = exam?.let { ExamCountdown.of(it, fixedUtcPlus8 = it.category == ExamCategory.NATIONAL) }
            WidgetPreview(exam?.title?.ifBlank { ExamSubjects.labelOf(exam.subjectKey) }
                ?: if (ExamSettings.enabledState) "暂无置顶考试" else "考试倒计时已关闭", countdown?.label)
        }) { source ->
            HomeWidgetPanel(onClick = { source.launch { openWidgetTool(HomeWidgetId.Exams) } }) {
                MaterialText("考试倒计时", style = MaterialTheme.typography.titleMedium)
                if (exam != null) ExamCountdownSection(exam)
                else {
                    MaterialText(if (ExamSettings.enabledState) "暂无置顶考试" else "考试倒计时已关闭",
                        color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    MaterialText("打开考试日历", color = AppColors.AccentInk)
                }
            }
        },
        HomeWidget(HomeWidgetId.Classroom, preview = {
            WidgetPreview(freeRooms?.let { "当前空闲 $it 间" } ?: "空教室 · ${classroomStatus ?: "现在"}")
        }) { source ->
            EmptyClassroomCard(Modifier.fillMaxWidth().heightIn(min = 92.dp), freeRooms, classroomStatus) {
                source.launch { openWidgetTool(HomeWidgetId.Classroom) }
            }
        },
        HomeWidget(HomeWidgetId.Tomorrow, preview = {
            val first = remember(scheduleState.courses, scheduleState.termStart, epochDay) {
                tomorrowFirstLesson(scheduleState.courses, scheduleState.termStart, System.currentTimeMillis())
            }
            WidgetPreview(first.course?.name
                ?: if (first.holiday) "明天放假" else "明天暂无课程")
        }) {
            TomorrowFirstCard(Modifier.fillMaxWidth().heightIn(min = 92.dp),
                scheduleState.courses, scheduleState.termStart, epochDay)
        },
        HomeWidget(HomeWidgetId.Community, preview = {
            WidgetPreview(highlightsPreview(highlights))
        }) { source ->
            HomeCommunityHighlights(highlights, { post -> source.launch { onOpenPost(post) } }, onOpenCommunity)
        },
        HomeWidget(HomeWidgetId.Tools, preview = {
            WidgetPreview((shortcuts + ToolCatalog.allTools).joinToString(" · ") { it.title })
        }) { source ->
            HomeToolShortcuts(shortcuts, { tool ->
                openHomeShortcut(tool.destination, LaunchOrigin, source.capture()) { onOpenTool(tool) }
            }, openingServiceId)
        },
        HomeWidget(HomeWidgetId.Quote, preview = {
            WidgetPreview(quote.current?.text ?: "暂无一言", quote.current?.credit())
        }) {
            HomeWidgetPanel {
                MaterialText("一言", style = MaterialTheme.typography.titleMedium)
                MaterialText(quote.current?.text ?: "暂无一言，下拉首页重试", color = AppColors.TextPrimary)
                quote.current?.credit()?.let { MaterialText(it, color = AppColors.TextSecondary) }
            }
        },
        HomeWidget(HomeWidgetId.Diary, preview = {
            val plans = diaryData?.plans?.filter { it.day == DiaryDates.dayAt(diaryNow) }
            WidgetPreview(when {
                diaryData?.example == true -> "示例计划"
                plans == null -> "计划读取中"
                plans.isEmpty() -> "今天暂无计划"
                else -> "已完成 ${plans.count { it.done }} / ${plans.size}"
            })
        }) { source ->
            if (diaryData != null) DiaryHomeCard(diaryData, diaryNow) { route -> source.launch { onOpenDiary(route) } }
            else HomeWidgetPanel { HomeWidgetPlaceholder("灵感与计划", "计划读取中") }
        },
    ).filterNot { it.id == HomeWidgetId.Classroom && classroomStatus != null }.associateBy { it.id.key }

    // 首页下拉刷新只重查实时数据；课表本身仍读本机状态。
    val navigationPadding = LocalMainNavigationBottomPadding.current
    val reorder = rememberReorderableLazyListState(
        listState, scrollThresholdPadding = PaddingValues(top = topInset, bottom = navigationPadding),
    ) { source, target ->
        draft = (draft ?: persisted).move(source.key as String, target.key as String)
    }
    BindMainTopBarScroll { listState.topBarScrollPx() }
    val dropTarget = homeWidgetDropModifier(listState, dragSession, renderedKeys, dragged, topInset, navigationPadding,
        motion, AppColors.AccentInk, enabled = active && widgetShopOpen,
        onDrag = { shopDragging = it },
        onInsert = { id, before ->
            updateLayout { it.add(id, before) }
            closeShop()
        },
    )
    val floor = rememberFloorOverview(quizOwner, examStore, epochDay, active && quizHomeVisible)
    val shopExamDays = if (widgetShopOpen) remember(contextExams, epochDay) {
        val now = System.currentTimeMillis()
        contextExams.asSequence().filter { it.preparing }.mapNotNull {
            ExamCountdown.of(it, now, it.category == ExamCategory.NATIONAL)?.days
        }.filter { it >= 0 }.minOrNull()
    } else null
    HomeWidgetShopHost(widgetShopOpen, shopDragging, widgets.values.toList(), layout, dragSession,
        examDays = shopExamDays, freeRooms = freeRooms,
        onAdd = { id -> updateLayout { it.add(id) } }, onClose = closeShop,
    ) {
        PullRefreshQuote(onRefresh = { if (classroomActive) freeRoomsState.refresh() }, quoteState = quote,
            enabled = !editingWidgets, onFloor = {
                floorState.heldFrame = it
                openQuizFloor(true)
            },
            showFloorGuide = active && quizHomeVisible && !widgetShopOpen,
            heldFrame = floorState.heldFrame,
            onFloorFrame = { floorState.update(it, floor) },
            topInset = topInset, modifier = Modifier.fillMaxSize()
                .topEdgeFade(topInset)) {
            val schoolVisitor = schools?.postRestriction != null
            HomeWidgetList(
                modifier = Modifier.fillMaxSize().drawWithContent {
                    val top = homeClipTop(safeTop.toPx(), topInset.toPx(), headerHidden())
                    clipRect(top = top) { this@drawWithContent.drawContent() }
                }
                    // 先记录完整列表给玻璃取样，外层仍裁掉顶栏下面的原始文字。
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                    .then(dropTarget)
                    .then(if (showUpgradeHint) Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) showUpgradeHint = false
                        }
                    } else Modifier),
                state = listState, topInset = topInset, editingWidgets = editingWidgets,
                floor = floor, openQuizFloor = openQuizFloor,
            ) {
                if (showUpgradeHint) item(key = "widget_upgrade_hint") {
                    Surface(
                        onClick = { showUpgradeHint = false },
                        shape = MaterialTheme.shapes.medium,
                        color = noticeBackground(Color(0xFFFFF7E6)),
                    ) {
                        MaterialText(
                            "升级后已帮你收起：空教室、明日首节、考试倒计时（情境卡里都有）。想单独放，在「添加组件」里加回。",
                            Modifier.fillMaxWidth().padding(12.dp),
                            color = noticeForeground(Color(0xFF8A5A00)),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (schoolVisitor) item(key = "school_visitor") { SchoolVisitorBanner() }
                if (classroomStatus == null && ToolCatalog.classroomMatch(search)) item(key = "classroom_search_result") {
                    ToolTile(ToolCatalog.classroom, onOpenTool, Modifier.widthIn(min = 72.dp))
                }
                holidayToday?.let { span -> item { HolidayBanner(span) } }
                if (showStart) item(key = "start_card") {
                    val names = remember(scheduleState.courses) { scheduleState.courses.map { it.name }.distinct() }
                    StartCard(quizOwner, school != null, names, canImport = jwAccess?.canOpen == true, StartActions(
                        pickSchool = { startTimetable(TimetableStart.PICK_SCHOOL) },
                        importTimetable = when {
                            jointImport -> onImportBoth
                            jwAccess?.canOpen == true -> onImport
                            else -> onFileImport
                        },
                        login = { schools?.login?.invoke() },
                        dismiss = onDismissImportPrompt,
                        finish = {
                            onFinishImportPrompt()
                            scope.launch { snackbar.showSnackbar("都准备好了，首页往下拉就能刷题") }
                        },
                    ))
                }
                items(renderedKeys, key = { it }, contentType = { it }) { key ->
                    val widget = if (key == HomeTimetableKey) null else widgets.getValue(key)
                    val index = renderedKeys.indexOf(key)
                    val canChange = ready && dragged == null
                    ReorderableItem(
                        reorder, key, enabled = editingWidgets,
                        // 只在整理小组件时缓动归位；平时上面的卡片变高变矮，下面要紧跟着走（issue #178）。
                        animateItemModifier = if (motion && editingWidgets) Modifier.animateItem(
                            fadeInSpec = null,
                            placementSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow),
                            fadeOutSpec = null,
                        ) else Modifier,
                    ) { isDragging ->
                        HomeWidgetFrame(
                            key, widget?.id?.title ?: "课表", editingWidgets, ready, isDragging, motion,
                            onEdit = { onWidgetEditingChange(true) },
                            onGrab = { dragged = key },
                            onRelease = {
                                dragged = null
                                val reordered = draft
                                if (reordered != null) {
                                    savingOrder = true
                                    scope.launch {
                                        try {
                                            savedLayout = widgetStore.update {
                                                HomeWidgetLayout.restore(reordered.order, it.hidden)
                                            }
                                        } catch (error: IOException) {
                                            Log.w("HomeWidgets", "小组件顺序保存失败", error)
                                            snackbar.showSnackbar("小组件顺序未保存，请重试")
                                        } finally {
                                            draft = null
                                            savingOrder = false
                                        }
                                    }
                                }
                            },
                            onUp = renderedKeys.getOrNull(index - 1)?.takeIf { canChange }?.let { to ->
                                { updateLayout { it.move(key, to) } }
                            },
                            onDown = renderedKeys.getOrNull(index + 1)?.takeIf { canChange }?.let { to ->
                                { updateLayout { it.move(key, to) } }
                            },
                            onHide = widget?.id?.let { id ->
                                { if (canChange) updateLayout { it.hide(id) } }
                            },
                            content = widget?.content ?: timetable,
                        )
                    }
                }
                item(key = AddHomeWidgetKey) {
                    val outline = AppColors.AccentInk.copy(alpha = 0.6f)
                    TextButton(
                        onClick = { onWidgetShopChange(true) },
                        enabled = ready && dragged == null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).then(
                            if (editingWidgets) Modifier.drawBehind { widgetOutline(outline) } else Modifier,
                        ),
                    ) {
                        MaterialText(if (editingWidgets) "＋ 添加组件" else "小组件商店", color = AppColors.AccentInk)
                    }
                }
            }
            if (!fullscreenTimetable) {
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = LocalMainNavigationBottomPadding.current))
            }
        }
    }
}

@Composable
internal fun HomeWidgetList(
    modifier: Modifier, state: LazyListState, topInset: Dp, editingWidgets: Boolean,
    floor: FloorOverview, openQuizFloor: (Boolean) -> Unit, content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp + topInset,
            bottom = LocalMainNavigationBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!editingWidgets) item(key = "quiz_floor_hint") {
            FloorHint(floor, Modifier.fillMaxWidth().height(34.dp)
                .launchClickable("quiz-floor", 12.dp) { openQuizFloor(false) })
        }
        content()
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
                AppTextField(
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
