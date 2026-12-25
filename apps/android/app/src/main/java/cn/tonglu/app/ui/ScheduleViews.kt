package cn.tonglu.app.ui

import cn.tonglu.app.ui.components.AppTextField
import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassActionPanel
import cn.tonglu.app.ui.timetable.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import cn.tonglu.app.data.CourseDeletion
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.glass.blurScrimUnderlay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.Holidays
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.ScheduleBoard
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.WeekSpec
import cn.tonglu.app.ui.home.backToWeek
import cn.tonglu.app.data.theme.TimetableAppearance
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.Text as MiuixText

/* ------------------------------- 配色 / 小工具 ------------------------------- */

internal val SvAccent get() = AppColors.Accent
internal val SvMuted get() = AppColors.TextMuted
internal val SvInk get() = AppColors.TextPrimary

/**
 * 课程配色：Open Color（开源色库 https://yeun.github.io/open-color/）的 shade 8~9。
 *
 * 🔴 **原注释写「白字对比 ≥4.5」是没核对过的**（2026-10-10 实测：那个说法对下面 4 个色是假的 ——
 * 白字只有 3.95~4.37）。四个**偏亮的**已按「同色相 + 同饱和度、只压明度」压到达标：
 *   orange `#D9480F`(4.30) → `#C7420E`(4.98)
 *   teal   `#099268`(3.95) → `#08805C`(4.94)
 *   green  `#2B8A3E`(4.37) → `#288039`(4.96)
 *   cyan   `#0C8599`(4.35) → `#0B798C`(5.09)
 * **这两个数字（写死的色值、它的白字对比度）由 `ScheduleCourseColorTest` 钉住** ——
 * 改任何一格都会因「白字对课程色 < 4.5」变红。加色时先算对比度再加。
 */
internal val coursePalette: List<Color> = listOf(
    Color(0xFF1971C2), // blue-8
    Color(0xFFC7420E), // orange（9 压暗：白字 4.98）
    Color(0xFF08805C), // teal（8 压暗：白字 4.94）
    Color(0xFF9C36B5), // grape-8
    Color(0xFF288039), // green（9 压暗：白字 4.96）
    Color(0xFFA61E4D), // pink-9
    Color(0xFF0B798C), // cyan（8 压暗：白字 5.09）
    Color(0xFFC92A2A), // red-9
    Color(0xFF3B5BDB), // indigo-8
    Color(0xFF6741D9), // violet-8
)

/**
 * 课程色板用尽（**同一学期超过 10 门不同名课程**）后的兜底生成色。
 *
 * 原来是写死的 `Color.hsv(hue, 0.72f, 0.68f)` —— 明度 0.68 在**黄绿段**白字只剩 **2.39:1**
 * （浅底白字，基本读不出）。这里按色相查「白字仍 ≥4.6:1 的最亮明度」，在类初始化时算一次
 * （360 个色相 × 二分 20 次，启动开销可忽略），运行期只查表。
 */
private val fallbackMaxValue: FloatArray = FloatArray(360) { deg ->
    var lo = 0.15f
    var hi = 0.68f
    repeat(20) {
        val mid = (lo + hi) / 2f
        if (whiteContrastOf(Color.hsv(deg.toFloat(), 0.72f, mid)) >= 4.6f) lo = mid else hi = mid
    }
    lo
}

/** 白字压在该色上的 WCAG 对比度（= `(1.05) / (L + 0.05)`）。 */
internal fun whiteContrastOf(color: Color): Float = 1.05f / (color.luminance() + 0.05f)

/** 兜底课程色：按黄金角散开色相，明度查 [fallbackMaxValue]，保证白字可读。 */
internal fun courseFallbackColor(order: Int): Color {
    val hue = (((order * 137.508f) % 360f) + 360f) % 360f
    return Color.hsv(hue, 0.72f, fallbackMaxValue[hue.toInt().coerceIn(0, 359)])
}

internal val LocalCourseColors = staticCompositionLocalOf<Map<String, Color>> { emptyMap() }

/** 按完整课表分配颜色，同一课程在各周保持一致；先消除有限调色板的哈希碰撞。 */
internal fun buildCourseColors(courses: List<CourseDto>): Map<String, Color> {
    val used = mutableSetOf<Int>()
    return courses.map { it.name.trim() }.distinct().sorted().mapIndexed { order, name ->
        val preferred = (name.hashCode().toLong() and 0x7fffffff).rem(coursePalette.size).toInt()
        val slot = (0 until coursePalette.size).map { (preferred + it) % coursePalette.size }
            .firstOrNull { it !in used }
        val color = if (slot != null) {
            used += slot
            coursePalette[slot]
        } else {
            courseFallbackColor(order)
        }
        name to color
    }.toMap()
}

@Composable
internal fun courseColor(name: String): Color = themedCourseColor(
    LocalCourseColors.current[name.trim()] ?: defaultCourseColor(name), AppColors.Accent,
)

/** 保留可区分的课程底色，同时用当前强调色着色并维持白字对比度。 */
internal fun themedCourseColor(base: Color, accent: Color): Color =
    cn.tonglu.app.ui.theme.ThemeAccent.safeAccent(lerp(base, accent, .12f), dark = false)

private fun defaultCourseColor(name: String): Color {
    // 加一层混合，避免相邻 hash 都撞到同一色
    var h = name.hashCode()
    h = h xor (h ushr 16)
    h *= 0x45D9F3B
    h = h xor (h ushr 16)
    val index = ((if (h < 0) -(h + 1) else h) % coursePalette.size)
    return coursePalette[index]
}

/** 把教务的长教室名压短：13#楼_307(制图实验室)(金山校区) → 13#楼307 */
internal fun shortPlace(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    val head = text.substringBefore("(").substringBefore("（")
    return head.replace("_", "").trim().ifBlank { text.take(12) }
}

private fun periodMinutes(period: Int, start: Boolean): Int? {
    val slot = PeriodTable.slot(period) ?: return null
    return PeriodTable.parseMinutes(if (start) slot.start else slot.end)
}

/** 这节课是否已经上完 */
internal fun hasFinished(course: CourseDto, nowMinutes: Int): Boolean =
    periodMinutes(course.endPeriod, start = false)?.let { it < nowMinutes } ?: false

/** 这节课此刻是否正在上 */
internal fun isOngoing(course: CourseDto, nowMinutes: Int): Boolean {
    val start = periodMinutes(course.startPeriod, start = true) ?: return false
    val end = periodMinutes(course.endPeriod, start = false) ?: return false
    return nowMinutes in start..end
}

internal fun periodLabel(course: CourseDto): String = "${course.startPeriod}-${course.endPeriod}节"

/* ------------------------------- 周课表（可伸缩） ------------------------------- */

@Composable
private fun TimetablePill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val glass = LocalTimetableGlass.current
    val shape = RoundedCornerShape(19.dp)
    val size = modifier.height(38.dp)
    if (glass == null) {
        Box(size.background(AppColors.ChipIdle, shape), contentAlignment = Alignment.Center) { content() }
    } else {
        GlassActionPanel(glass.backdrop, style = glass.style, shape = shape) {
            Box(size, contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
internal fun TimetableActions(
    onSetTermStart: () -> Unit,
    onEditPeriods: () -> Unit,
    onAdd: (() -> Unit)? = null,
    onImport: (() -> Unit)? = null,
    onManage: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    onAppearance: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp)) {
            if (compact) {
                TimetablePill(Modifier.width(38.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, "课表设置与操作", tint = AppColors.TextPrimary)
                }
            } else {
                Icon(Icons.Outlined.MoreHoriz, "课表设置与操作", tint = timetableHeadingInk(SvMuted).color)
            }
        }
        if (expanded) {
            val offset = with(LocalDensity.current) { 52.dp.roundToPx() }
            val actions = buildList<Pair<String, () -> Unit>> {
                onExpand?.let { add("打开完整课表" to it) }
                onAppearance?.let { add("课表外观" to it) }
                onManage?.let { add("管理课程" to it) }
                onAdd?.let { add("添加课程" to it) }
                onImport?.let { add("更新课表" to it) }
                add("查看作息" to onEditPeriods)
                add("开学日期" to onSetTermStart)
            }
            Popup(alignment = Alignment.TopEnd, offset = IntOffset(0, offset),
                onDismissRequest = { expanded = false }, properties = PopupProperties(focusable = true)) {
                Surface(shape = RoundedCornerShape(22.dp), color = AppColors.SurfaceOpaque,
                    contentColor = AppColors.TextPrimary, shadowElevation = 12.dp) {
                    Column(Modifier.width(220.dp).padding(6.dp)) {
                        actions.forEach { (label, action) ->
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .clickable { expanded = false; action() }.heightIn(min = 48.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                                MiuixText(label, color = AppColors.TextPrimary, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeekChips(selected: Int, currentWeek: Int?, onSelect: ((Int) -> Unit)?, modifier: Modifier = Modifier) {
    val lastWeek = maxOf(20, selected, currentWeek ?: 0)
    val scrollState = rememberLazyListState()
    LaunchedEffect(selected, currentWeek) {
        // 导入后把当前周移到可见区域，同时留出前一周方便切换。
        scrollState.animateScrollToItem((selected - 1).coerceAtLeast(0))
    }
    LazyRow(
        modifier.fillMaxWidth(),
        state = scrollState,
    ) {
        items((0..lastWeek).toList(), key = { it }) { index ->
            val isSelected = selected == index
            val shape = RoundedCornerShape(10.dp)
            val fill = if (isSelected) SvAccent else AppColors.SurfaceOpaque.copy(alpha = .6f)
            val ink = timetableAxisInk(if (isSelected) AppColors.OnAccent else SvMuted, fill, underScrim = true)
            Box(
                Modifier
                    .then(if (onSelect != null) Modifier.clickable(role = Role.Button) { onSelect(index) } else Modifier)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                TimetableLabel(
                    when {
                        index == 0 -> "周课表"
                        index == currentWeek -> "$index · 当前周"
                        else -> "$index"
                    },
                    ink = ink,
                    fontSize = 11.sp,
                    modifier = Modifier.clip(shape).background(fill)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
internal fun TimetableCardHeading(heading: CompactHeading, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().timetableHeadingEnd().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            TimetablePill {
                Text(heading.title, modifier = Modifier.padding(horizontal = 12.dp), color = AppColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

@Composable
internal fun TimetableScoreLabel(scoreDemo: Boolean = false) {
    TimetableLabel(
        if (scoreDemo) "成绩 · 示例" else "成绩",
        timetableHeadingInk(AppColors.AccentInk), style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
internal fun CompactTimetableFrame(
    settings: TimetableAppearance,
    photo: TimetablePhoto?,
    weekLabel: String,
    selectedWeek: Int,
    currentWeek: Int?,
    onWeekChange: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    onSizeChanged: (IntSize) -> Unit = {},
    showWeeks: Boolean = true,
    epochDay: Long = ScheduleText.todayEpochDay(),
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val heading = remember(showWeeks, weekLabel, epochDay) { compactHeading(showWeeks, weekLabel, epochDay) }
    MiuixCard(
        modifier = modifier.clip(RoundedCornerShape(22.dp)),
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(0.dp),
        colors = MiuixCardDefaults.defaultColors(color = AppColors.Surface, contentColor = AppColors.TextPrimary),
    ) {
        TimetableBackdrop(
            settings.forSurface(homeCard = true), photo, AppColors.Surface,
            Modifier.fillMaxWidth().onSizeChanged(onSizeChanged), courseGlass = AppColors.CourseGlass,
            showHeaderScrim = heading.showScrim,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
                TimetableCardHeading(heading) {
                    backToWeek(selectedWeek, currentWeek, onWeekChange)?.takeIf { showWeeks }?.let { select ->
                        TextButton(onClick = select) {
                            TimetableLabel("回到本周", timetableHeadingInk(AppColors.AccentInk),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    actions()
                }
                Spacer(Modifier.height(4.dp))
                if (showWeeks) {
                    WeekChips(selectedWeek, currentWeek, onWeekChange, Modifier.padding(horizontal = 6.dp))
                    Spacer(Modifier.height(6.dp))
                }
                content()
            }
        }
    }
}

/**
 * 嵌入主页的周课表卡：底部把手**按住上下拖**（跟手动画 + 卡片放大），拖够展开成满屏课表；点一下也展开。
 *
 * 2026-10-05 曾以「竖向拖拽会和首页滚动抢事件」为由删过拖拽（8ab4de0），10-06 用户点名要回
 * 「摁住小红块上下有动画然后放大」的原效果 —— **完整恢复**。抢事件的问题靠手势作用域解决：
 * 拖拽只认把手区域（不占满卡片），首页的滚动从把手外的地方起手不受影响；
 * 从把手上竖滑时 `detectVerticalDragGestures` 会先消费事件，滚动列表拿不到。
 */
@Composable
internal fun TimetableCard(
    courses: List<CourseDto>,
    emptyMessage: String,
    semesterFinished: Boolean,
    weekLabel: String,
    weekFilter: Int,
    currentWeek: Int?,
    onWeekChange: (Int) -> Unit,
    onSetTermStart: () -> Unit,
    onExpand: (Rect) -> Unit,
    nowMinutes: Int,
    onImport: () -> Unit,
    onAdd: () -> Unit,
    onEditCourse: ((CourseDto)->Unit)? = null,
    today: Int?,
    weekStartMillis: Long?,
    onEditPeriods: () -> Unit,
    onDeleteCourse: ((CourseDeletion) -> Unit)?,
    allCourses: List<CourseDto> = courses,
    termStart: String? = null,
    search: String = "",
    onBoundsChanged: (Rect) -> Unit = {},
    // 成绩入口（plan/56 §2.4）：从首页独立卡片降为周课表标题旁的「成绩 ›」。
    // **功能保留、只是降权** —— 规划验收明写「不删除成绩/导入入口」。
    onOpenScores: (() -> Unit)? = null,
    // 示例成绩必须在入口上就看得出来（示例数据三处打标的红线之一），降权不能把标记弄丢。
    scoreDemo: Boolean = false,
    onAppearance: (() -> Unit)? = null,
    scoreStatus: String? = null,
    epochDay: Long = ScheduleText.todayEpochDay(),
    /** 一门课都没有时，用它代替课表网格、周次和把手。 */
    emptyPanel: @Composable () -> Unit,
) {
    var dragAcc by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    // 长按直接展开详情里的删除确认。
    var selectedCourse by remember { mutableStateOf<CourseSelection?>(null) }
    val density = LocalDensity.current
    val threshold = with(density) { 48.dp.toPx() }
    // 拖动中 1:1 跟手（16ms 近似无插值），松手后弹簧回位/放大。
    val dragMotion by animateFloatAsState(
        targetValue = dragAcc,
        animationSpec = if (dragging) tween(16, easing = LinearEasing)
            else spring(dampingRatio = 0.75f, stiffness = 450f),
        label = "timetableHandleStretch",
    )
    val expand: () -> Unit = {
        val stretch = (abs(dragMotion) / threshold).coerceAtMost(2f)
        val sx = 1f + stretch * 0.008f
        val sy = 1f + stretch * 0.025f
        // 传递拉伸后的位置，弹层第一帧从手指松开的卡片接续。
        val width = cardBounds.width * sx
        val height = cardBounds.height * sy
        val left = cardBounds.center.x - width / 2f
        val top = cardBounds.center.y - height / 2f + dragMotion * 0.12f
        onExpand(Rect(left, top, left + width, top + height))
    }

    val appearance = LocalTimetableAppearance.current
    val empty = allCourses.isEmpty()
    CompactTimetableFrame(
        settings = appearance?.settings ?: TimetableAppearance(),
        photo = appearance?.photo,
        showWeeks = !empty,
        weekLabel = weekLabel,
        epochDay = epochDay,
        selectedWeek = weekFilter,
        currentWeek = currentWeek,
        onWeekChange = onWeekChange,
        modifier = Modifier.onGloballyPositioned {
            cardBounds = Rect(it.positionInWindow(), it.size.toSize())
            onBoundsChanged(cardBounds)
        }.graphicsLayer {
            // 拖动时轻微放大（宽 0.8%/档、高 2.5%/档）+ 位移，跟手动画的核心。
            val stretch = (abs(dragMotion) / threshold).coerceAtMost(2f)
            scaleX = 1f + stretch * 0.008f
            scaleY = 1f + stretch * 0.025f
            translationY = dragMotion * 0.12f
        },
        onSizeChanged = { appearance?.compactViewport = it },
        actions = {
            onOpenScores?.takeIf { !empty || scoreStatus == null }?.let { open ->
                TextButton(onClick = open) {
                    if (scoreStatus == null) TimetableScoreLabel(scoreDemo)
                    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        TimetableLabel("成绩", timetableHeadingInk(AppColors.TextSecondary), style = MaterialTheme.typography.bodySmall)
                        TimetableLabel(scoreStatus, timetableHeadingInk(AppColors.TextSecondary), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            TimetableActions(
                onSetTermStart = onSetTermStart, onEditPeriods = onEditPeriods,
                onAdd = onAdd, onImport = onImport, onExpand = expand,
                onAppearance = onAppearance,
                compact = true,
            )
        },
    ) {
        if (empty) {
            emptyPanel()
            return@CompactTimetableFrame
        }
        WeeklyTimetablePager(
            allCourses = allCourses, selectedWeek = weekFilter, currentWeek = currentWeek,
            termStart = termStart, search = search, nowMinutes = nowMinutes,
            onWeekChange = onWeekChange, expanded = false, onImport = onImport,
            onLongPressCourse = {
                if (onDeleteCourse != null) selectedCourse = CourseSelection(it, startsWithDelete = true)
            },
            onTapCourse = { course: CourseDto, origin: ContainerOrigin? -> selectedCourse = CourseSelection(course, origin) },
        )
        selectedCourse?.let {
            CourseDetailDialog(it, allCourses, weekFilter.takeIf { week -> week > 0 } ?: currentWeek,
                onDeleteCourse, onEditCourse) { selectedCourse = null }
        }
        Spacer(Modifier.height(6.dp))
        // 拖拽把手：手势只认小横条周围的 48dp 点击区，
        // 横条左右两侧不响应 —— 2026-10-10 用户反馈：之前挂在 fillMaxWidth 的 Column 上，
        // 「小横条所在一整条都能拖」，从卡片底部任何位置起手都会把卡片拖变形。
        // 点一下展开同样只在小横条上（与拖拽同区，意图最明确）。
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .semantics { contentDescription = "展开课表" }
                    .clickable(role = Role.Button, onClick = expand)
                    .pointerInput(threshold) {
                        detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragAcc = 0f },
                            onDragEnd = {
                                if (abs(dragAcc) >= threshold) expand()
                                dragging = false
                                dragAcc = 0f
                            },
                            onDragCancel = { dragging = false; dragAcc = 0f },
                        ) { change, dragAmount ->
                            change.consume()
                            dragAcc = (dragAcc + dragAmount).coerceIn(-threshold * 3f, threshold * 3f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(themeColor(Color(0xFFD9DDE5), AppColors.TextMuted)),
                )
            }
        }
    }
}

/** 满屏课表（全屏弹层） */
@Composable
internal fun FullscreenTimetableDialog(
    courses: List<CourseDto>,
    emptyMessage: String,
    weekFilter: Int,
    currentWeek: Int?,
    weekLabel: String,
    onWeekChange: (Int) -> Unit,
    nowMinutes: Int,
    onSetTermStart: () -> Unit,
    onDismiss: () -> Unit,
    today: Int?,
    weekStartMillis: Long?,
    onEditPeriods: () -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    onEditCourse: (CourseDto)->Unit,
    courseEditor: @Composable () -> Unit,
    onDeleteCourse: ((CourseDeletion) -> Unit)?,
    snackbar: SnackbarHostState,
    allCourses: List<CourseDto> = courses,
    termStart: String? = null,
    search: String = "",
    originBounds: Rect = Rect.Zero,
    returnBounds: Rect = originBounds,
    onRescheduleCourse: (CourseDto, CourseDto, (Boolean, String) -> Unit) -> Unit = { _, _, done -> done(false, "暂不可调整") },
) {
    // 满屏课表里点课格子的详情弹层
    var selectedCourse by remember { mutableStateOf<CourseSelection?>(null) }
    val courseUnderlay = remember { ScrimUnderlay() }
    var managing by remember { mutableStateOf(false) }
    var appearanceOpen by rememberSaveable { mutableStateOf(false) }
    val appearance = LocalTimetableAppearance.current
    var afterClose by remember { mutableStateOf<(() -> Unit)?>(null) }
    val appearancePage: (@Composable () -> Unit)? = if (appearanceOpen && appearance != null) {
        { TimetableAppearanceScreen(appearance, allCourses, termStart, currentWeek,
            onClose = { appearanceOpen = false }) }
    } else null
    AnimatedTimetableWindow(originBounds = originBounds, returnBounds = returnBounds,
        onDismiss = { onDismiss(); afterClose?.invoke() }, foreground = appearancePage) { close, dragHandle ->
        TimetableBackdrop(
            (appearance?.settings ?: TimetableAppearance()).forSurface(homeCard = false),
            photo = null, themeSurface = AppColors.CanvasOpaque,
            modifier = Modifier.fillMaxSize().blurScrimUnderlay(courseUnderlay::progress)
                .background(AppColors.CanvasOpaque),
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                // 顶部灰色把手：**唯一**响应拖拽的地方 —— 往下拖收起，点一下也收起。
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        .semantics { contentDescription = "收起课表" }
                        .clickable(role = Role.Button, onClick = close)
                        .then(dragHandle)
                        .heightIn(min = 48.dp)
                        .padding(top = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .width(44.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(themeColor(Color(0xFFD9DDE5), AppColors.TextMuted)),
                    )
                }

                Row(
                    Modifier.fillMaxWidth().timetableHeadingEnd().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val titleInk = timetableHeadingInk(SvInk)
                    val subtitleInk = timetableHeadingInk(SvMuted)
                    val addInk = timetableHeadingInk(SvAccent)
                    Column(Modifier.weight(1f)) {
                        TimetableLabel("完整课表", titleInk, style = MaterialTheme.typography.titleMedium)
                        TimetableLabel(weekLabel, subtitleInk, style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick=onAdd) { Icon(Icons.Outlined.Add,"添加课程", tint = addInk.color) }
                    TimetableActions(onSetTermStart = onSetTermStart, onEditPeriods = onEditPeriods,onAdd=onAdd,
                        onImport={afterClose=onImport;close()},onManage={managing=true},
                        onAppearance = appearance?.let { { appearanceOpen = true } })
                    IconButton(onClick = close) { Icon(Icons.Outlined.Close, "收起", tint = subtitleInk.color) }
                }
                Box(Modifier.padding(horizontal = 16.dp)) {
                    WeekChips(selected = weekFilter, currentWeek = currentWeek, onSelect = onWeekChange)
                }
                Spacer(Modifier.height(10.dp))
                WeeklyTimetablePager(
                    allCourses = allCourses, selectedWeek = weekFilter, currentWeek = currentWeek,
                    termStart = termStart, search = search, nowMinutes = nowMinutes,
                    onWeekChange = onWeekChange, expanded = true,
                    onLongPressCourse = {
                        if (onDeleteCourse != null) selectedCourse = CourseSelection(it, startsWithDelete = true)
                    },
                    modifier = Modifier.weight(1f),
                    onTapCourse = { course: CourseDto, origin: ContainerOrigin? -> selectedCourse = CourseSelection(course, origin) },
                    onRescheduleCourse = onRescheduleCourse,
                )
                // 底部提示条：只留点击收起。
                // 2026-10-05 起不再挂 dragHandle —— 用户点名「只有顶部灰色把手响应拖拽，
                // 其下区域不响应」。这里原本也能下拖，结果是从正文区域往下拉会被误判成收起。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = close)
                        .navigationBarsPadding()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val ink = timetableInk(SvMuted)
                    MiuixText("点击收起", color = ink.color, modifier = ink.label(), fontSize = 11.sp)
                }
            }
            if (!managing) {
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp))
            }
        }
        if (managing) {
            CourseManagementDialog(allCourses, onAdd, onEditCourse, currentWeek, onDeleteCourse, snackbar,
                onClose = { managing = false }, courseEditor = courseEditor)
        }
        selectedCourse?.let {
            CompositionLocalProvider(LocalCourseScrimUnderlay provides courseUnderlay) {
                CourseDetailDialog(it, allCourses, weekFilter.takeIf { week -> week > 0 } ?: currentWeek,
                    onDeleteCourse, onEditCourse) { selectedCourse = null }
            }
        }
        if (!managing) courseEditor()
    }
}

/** Full course list stays accessible even when overlapping grid cells are too narrow to label. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseManagementDialog(courses:List<CourseDto>,onAdd:()->Unit,onEdit:(CourseDto)->Unit,
    deletionWeek: Int?, onDelete: ((CourseDeletion) -> Unit)?, snackbar: SnackbarHostState, onClose: () -> Unit,
    courseEditor: @Composable () -> Unit) {
    var query by remember { mutableStateOf("") }
    var selectedCourse by remember { mutableStateOf<CourseSelection?>(null) }
    val courseUnderlay = remember { ScrimUnderlay() }
    val motion=rememberOverlayMotion(onClose=onClose,predictive=OverlayMotion.enabledState,selfDrag=true)
    val rows=remember(courses,query) { courses.filter { query.isBlank()||it.name.contains(query,true)||it.teacher.orEmpty().contains(query,true)||it.location.orEmpty().contains(query,true) }
        .sortedWith(compareBy<CourseDto> { it.weekday }.thenBy { it.startPeriod }.thenBy { it.name }) }
    Dialog(onDismissRequest={motion.requestClose()},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Surface(Modifier.fillMaxSize().overlayMotion(motion,fade=false).blurScrimUnderlay(courseUnderlay::progress),
            color=AppColors.CanvasOpaque,contentColor=AppColors.TextPrimary) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                GlassTopBar(Modifier.padding(horizontal=12.dp)) {
                    Text("课程管理",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onClick=onAdd) { Icon(Icons.Outlined.Add,"添加课程", modifier = Modifier.size(18.dp)) }
                    BackButton(onClick = { motion.requestClose() }, contentDescription = "关闭课程管理")
                }
                TextField(query,onValueChange={query=it},label={Text("搜索课程、老师或教室")},singleLine=true,
                    shape = OutlinedTextFieldDefaults.shape, colors = filledSearchFieldColors(),
                    modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp))
                Text("共 ${rows.size} 门课程 · 包含全部周次",Modifier.padding(horizontal=20.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if(rows.isEmpty()) item { Text(if(courses.isEmpty()) "还没有课程，点右上角添加。" else "没有匹配的课程。") }
                    items(rows,key={it.id}) { course ->
                        val origin = rememberLaunchSource(course.id, 18.dp)
                        Surface(modifier=Modifier.launchOrigin(origin), shape=RoundedCornerShape(18.dp),color=AppColors.SurfaceOpaque) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(course.name,style=MaterialTheme.typography.titleMedium)
                                Text("${ScheduleText.weekdayLabel(course.weekday)} · ${periodLabel(course)} · ${course.weekLabel()}",
                                    style=MaterialTheme.typography.bodySmall,color=AppColors.TextSecondary)
                                course.location?.takeIf { it.isNotBlank() }?.let { Text(it,style=MaterialTheme.typography.bodySmall,color=AppColors.TextSecondary) }
                                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick={selectedCourse=CourseSelection(course, origin.capture())}) { Text("详情") }
                                    TextButton(onClick={onEdit(course)}) { Text("编辑") }
                                    if (onDelete != null) TextButton(onClick={selectedCourse=CourseSelection(course, startsWithDelete=true)}) {
                                        Text("删除",color=AppColors.Danger)
                                    }
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar)
            }
        }
        selectedCourse?.let {
            CompositionLocalProvider(LocalCourseScrimUnderlay provides courseUnderlay) {
                CourseDetailDialog(it, courses, deletionWeek, onDelete, onEdit) { selectedCourse = null }
            }
        }
        courseEditor()
    }
}

/* ------------------------------- 课表网格 ------------------------------- */

@Composable
internal fun TimetableGrid(
    courses: List<CourseDto>,
    today: Int?,
    expanded: Boolean,
    nowMinutes: Int,
    weekStartMillis: Long?,
    modifier: Modifier = Modifier,
    onLongPressCourse: (CourseDto) -> Unit = {},
    onTapCourse: (CourseDto, ContainerOrigin?) -> Unit = { _, _ -> },
    interactive: Boolean = true,
    trackHeader: Boolean = true,
    preview: Boolean = false,
) {
    val maxPeriod = maxOf(PeriodTable.maxPeriod(), courses.maxOfOrNull { it.endPeriod } ?: 8).coerceIn(8, 30)
    val segmentsByDay = remember(courses) { courses.groupBy { it.weekday }.mapValues { (_, items) -> timetableSegments(items) } }
    var overlapping by remember(courses) { mutableStateOf<CourseOverlapSelection?>(null) }
    val paint = LocalTimetablePaint.current
    val rowHeight = timetableRowHeight(paint?.cellHeight ?: 56, expanded).dp
    val slots = PeriodTable.slots()
    val breaks = timetableBreaks(slots).filter { it.afterPeriod < maxPeriod }
    val gridHeight = courseGridHeight(1, maxPeriod, rowHeight.value, breaks, 22f).dp
    // 紧凑网格也保留上下课时间，不能只依赖课程弹窗。
    val timeColumnWidth = if (expanded) 48.dp else 42.dp
    val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")
    // 列头日期与法定节假日都按「所选周」的周一算（此前锚死本周，切周后日期/休标不动）
    val weekStart = weekStartMillis
    val holidays = remember(weekStart) {
        (1..7).associateWith { day -> weekStart?.let { Holidays.holidayAt(ScheduleText.plusDays(it, day - 1)) } }
    }

    Column(modifier.fillMaxWidth()) {
        val customBackdrop = LocalTimetablePaint.current?.legacyBackdrop == false
        // 表头：星期 + 日期 + 放假「休」标
        Row(Modifier.fillMaxWidth().timetableWeekdayEnd(trackHeader)) {
            Spacer(Modifier.width(timeColumnWidth))
            dayNames.forEachIndexed { index, name ->
                val day = index + 1
                val holiday = holidays[day]
                val marker = if (day == today && !customBackdrop) SvAccent.copy(alpha = .06f) else Color.Transparent
                val dayInk = timetableAxisInk(if (day == today) SvAccent else SvMuted, marker, underScrim = true)
                val dateInk = timetableAxisInk(if (day == today) SvAccent else SvMuted.copy(alpha = .75f), marker, underScrim = true)
                Column(Modifier.weight(1f).background(marker), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimetableLabel(
                        if (day == today) "今天" else name,
                        ink = dayInk,
                        fontSize = if (expanded) 12.sp else 11.sp,
                        fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                    )
                    if (weekStart != null) TimetableLabel(
                        ScheduleText.dateLabelAt(ScheduleText.plusDays(weekStart, day - 1)).removeSuffix("日").replace("月", "/"),
                        ink = dateInk,
                        fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 8.sp,
                    )
                    if (holiday != null) {
                        Spacer(Modifier.height(1.dp))
                        val badge = if (customBackdrop) Modifier else
                            Modifier.background(themeColor(Color(0xFFEBEDF1), AppColors.ChipIdle), RoundedCornerShape(6.dp))
                        TimetableLabel("假", dayInk, modifier = badge.padding(horizontal = 4.dp, vertical = 0.5.dp),
                            fontSize = 7.5.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val previewEnd = if (preview) Modifier.layout { measurable, constraints ->
            val grid = measurable.measure(constraints)
            val fourthPeriodBottom = courseGridHeight(1, 4, rowHeight.value, breaks, 22f).dp.roundToPx()
            layout(grid.width, grid.height, mapOf(TimetablePreviewBottom to fourthPeriodBottom)) {
                grid.placeRelative(0, 0)
            }
        } else Modifier
        BoxWithConstraints(Modifier.fillMaxWidth().then(previewEnd).height(gridHeight)) {
            val dayWidth = (maxWidth - timeColumnWidth) / 7
            val timeInk = timetableAxisInk(SvMuted)
            val endInk = timetableAxisInk(SvMuted.copy(alpha = .8f))
            // 节次、课程和时间线共用含休息的纵坐标。
            if (today != null) Box(Modifier.offset(x = timeColumnWidth + dayWidth * (today - 1))
                .width(dayWidth).height(gridHeight).background(SvAccent.copy(alpha = .06f)))
            TimetableGridLines(timeColumnWidth, dayWidth, maxPeriod, rowHeight, breaks)
            breaks.forEach { rest ->
                val covered = (1..7).filter { day -> segmentsByDay[day].orEmpty().any {
                    it.startPeriod <= rest.afterPeriod && it.endPeriod > rest.afterPeriod
                } }.map { day -> (day - 1) / 7f to day / 7f }
                TimetableBreakPill(rest.label, Modifier.offset(x = timeColumnWidth,
                    y = (periodTop(rest.afterPeriod, rowHeight.value, breaks, 22f) + rowHeight.value).dp)
                    .width(dayWidth * 7).maskTimetableBreak(covered))
            }
            (1..maxPeriod).forEach { period ->
                val slot = PeriodTable.slot(period)
                Column(Modifier.offset(y = periodTop(period, rowHeight.value, breaks, 22f).dp)
                    .width(timeColumnWidth).height(rowHeight),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    TimetableLabel("$period", timeInk, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium)
                    if (slot != null) {
                        TimetableLabel(slot.start, timeInk, fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1)
                        TimetableLabel(slot.end, endInk, fontSize = 8.sp, lineHeight = 10.sp, maxLines = 1)
                    }
                }
            }
            (1..7).forEach { day ->
                segmentsByDay[day].orEmpty().forEach { segment -> key(day, segment.startPeriod) {
                    val height = courseGridHeight(segment.startPeriod, segment.endPeriod.coerceAtMost(maxPeriod),
                        rowHeight.value, breaks, 22f).dp
                    TimetableSegmentRow(segment, Modifier.offset(x = timeColumnWidth + dayWidth * (day - 1),
                        y = periodTop(segment.startPeriod, rowHeight.value, breaks, 22f).dp).width(dayWidth)
                        .padding(horizontal = courseColumnInsetDp.dp)) { course, cell, hiddenCount ->
                        ReadOnlyCourseTile(course, hiddenCount, cell.height(height).padding(vertical = 2.dp),
                            onTap = { origin ->
                                if (hiddenCount > 0) overlapping = CourseOverlapSelection(segment.courses, origin)
                                else onTapCourse(course, origin)
                            },
                            onLongPress = if (hiddenCount == 0) ({ onLongPressCourse(course) }) else null,
                            interactive = interactive,
                        ) {
                            if (segment.courses.size > 1) OverlapCardContent(course, hiddenCount > 0)
                            else CourseCardContent(course,
                                singlePeriod = segment.startPeriod == segment.endPeriod)
                        }
                    }
                } }
            }
            TimetableNowLine(slots.filter { it.period <= maxPeriod }, breaks, rowHeight, today, timeColumnWidth, dayWidth,
                segmentsByDay[today].orEmpty(), maxPeriod)
        }
    }

    overlapping?.let { selection ->
        CourseOverlapDialog(selection, onSelect = onTapCourse, onDismiss = { overlapping = null })
    }
}

/* ------------------------------- 放假横幅 ------------------------------- */

/** 今天放假时主页顶部的「放假中」横幅 */
@Composable
internal fun HolidayBanner(span: Holidays.HolidaySpan) {
    cn.tonglu.app.ui.glass.AppSurface {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                MiuixText(
                    "放假中 · ${span.name}",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                )
                MiuixText(
                    "${span.rangeLabel()} · 法定假期，上课安排以学校通知为准",
                    color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/**
 * 课表离线问答：关键词匹配 + 本地课表计算（下节课 / 还剩几节 / 明天 / 放假 / 哪天最忙）。
 *
 * 暂时没有 UI 入口：主页那张「AI 助手」卡已按需求撤掉（放主页没规划好）。
 * 这段逻辑特意保留 —— 以后接进顶部搜索框（直接在搜索框里问课表问题）时直接复用。
 */
internal fun aiAnswer(
    question: String,
    courses: List<CourseDto>,
    week: Int?,
    today: Int,
    nowMinutes: Int,
): String {
    val q = question.replace(" ", "")
    val holidayNow = Holidays.holidayAt(System.currentTimeMillis())

    if (q.contains("放假") || q.contains("假期")) {
        holidayNow?.let { return "现在是${it.name}（${it.rangeLabel()}），上课和调课安排以学校通知为准。" }
        val next = Holidays.daysToNextHoliday()
        return next?.let { (span, days) -> "距离${span.name}（${span.rangeLabel()}）放假还有 $days 天" }
            ?: "暂无假期安排"
    }
    if (q.contains("下节") || q.contains("接下来") || q.contains("下一")) {
        // 假期里「下节课」必须先报放假，再说假期后的下次课（nextInDays 会跳过假期日）
        if (holidayNow != null) {
            val later = ScheduleBoard.nextInDays(courses, today, week, nowMinutes)
            return later?.let { (course, gap) ->
                "现在是${holidayNow.name}。下次课：${ScheduleText.shortWeekday(course.weekday)} ${course.name} " +
                    "${periodLabel(course)}（${ScheduleBoard.gapText(gap)}上课）"
            } ?: "现在是${holidayNow.name}，最近没有课"
        }
        val rest = ScheduleBoard.ofDay(courses, today, week).filter { !hasFinished(it, nowMinutes) }
        val next = rest.firstOrNull { (periodMinutes(it.startPeriod, true) ?: 0) > nowMinutes }
        if (next != null) {
            return "下节课：${next.name} · ${periodLabel(next)} ${next.timeText()} · " +
                (shortPlace(next.location) ?: "教室待定") + (next.teacher?.let { " · $it" } ?: "")
        }
        val later = ScheduleBoard.nextInDays(courses, today, week, nowMinutes)
        return later?.let { (course, gap) ->
            "今天没课了。下次课：${ScheduleText.shortWeekday(course.weekday)} ${course.name} " +
                "${periodLabel(course)}（${ScheduleBoard.gapText(gap)}上课）"
        } ?: "最近没有课"
    }
    if (q.contains("明天")) {
        // 明天还在假期里就说放假，别拿课表骗人
        val tomorrow = ScheduleText.plusDays(ScheduleText.startOfDay(System.currentTimeMillis()), 1)
        val tomorrowHoliday = Holidays.holidayAt(tomorrow)
        if (tomorrowHoliday != null) return "明天还在${tomorrowHoliday.name}假期里，没有课"
        val list = ScheduleBoard.ofDay(courses, today % 7 + 1, week)
        return if (list.isEmpty()) "明天没有课"
        else "明天 ${list.size} 节课：" + list.joinToString("、") { "${it.name}（${periodLabel(it)}）" }
    }
    if (q.contains("今天") || q.contains("还剩") || q.contains("几节")) {
        // 假期当天一律「不上课」，不数「还剩 N 节」（2026-10-05 用户报告）
        if (holidayNow != null) {
            return "现在是${holidayNow.name}（${holidayNow.rangeLabel()}），当天课程不上，调课安排以学校通知为准。"
        }
        val all = ScheduleBoard.ofDay(courses, today, week)
        val rest = all.filter { !hasFinished(it, nowMinutes) }
        val current = rest.firstOrNull { isOngoing(it, nowMinutes) }
        return when {
            all.isEmpty() -> "今天没有课"
            rest.isEmpty() -> "今天 ${all.size} 节课都已上完"
            current != null -> "正在上「${current.name}」，之后还有 ${rest.size - 1} 节"
            else -> "今天还剩 ${rest.size} 节：" + rest.joinToString("、") { "${it.name}（${periodLabel(it)}）" }
        }
    }
    if (q.contains("最多") || q.contains("最累") || q.contains("最忙")) {
        val counts = (1..7).map { ScheduleBoard.ofDay(courses, it, week).size }
        val max = counts.maxOrNull() ?: 0
        if (max == 0) return "这周没有课"
        val days = (1..7).filter { ScheduleBoard.ofDay(courses, it, week).size == max }
        return "这周" + days.joinToString("、") { ScheduleText.shortWeekday(it) } + "课最多（$max 节）"
    }
    return "我可以回答：下节课是什么 / 今天还剩几节 / 明天有课吗 / 什么时候放假 / 这周哪天课最多"
}

/* ------------------------------- 作息时间表 ------------------------------- */

/** 删改作息后上课时间会发生变化的课程门数；只在节数变少时用于保存前确认。 */
internal fun affectedPeriodCourseCount(
    courses: List<CourseDto>,
    oldSlots: List<PeriodSlot>,
    newSlots: List<PeriodSlot>,
): Int {
    if (newSlots.size >= oldSlots.size) return 0
    val oldByPeriod = oldSlots.associateBy { it.period }
    val newByPeriod = newSlots.associateBy { it.period }
    return courses.asSequence()
        .filter { course ->
            oldByPeriod[course.startPeriod]?.start != newByPeriod[course.startPeriod]?.start ||
                oldByPeriod[course.endPeriod]?.end != newByPeriod[course.endPeriod]?.end
        }
        .map { it.name.trim() }
        .distinct()
        .count()
}

/**
 * 作息时间表：改每节的上下课时间。
 * 保存后只在本机生效 —— 课表格子里的时间、正在上课/已上完的判断、课前提醒都跟着变；
 * 传 null 给 onSave 表示恢复教务默认作息。
 */
@Composable
internal fun PeriodEditorDialog(
    onDismiss: () -> Unit,
    onSave: (List<PeriodSlot>?) -> Unit,
    courses: List<CourseDto> = emptyList(),
) {
    val initial = remember { PeriodTable.slots() }
    val periodSource = cn.tonglu.app.data.ScheduleStore(androidx.compose.ui.platform.LocalContext.current).periodTableSource
    val rows = remember {
        mutableStateListOf<Pair<String, String>>().apply { initial.forEach { add(it.start to it.end) } }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<List<PeriodSlot>?>(null) }
    val outerScope = remember { arrayOfNulls<OriginDialogScope>(1) }

    OriginDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        outerScope[0] = this
        Surface(
            color = AppColors.SurfaceOpaque,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth(0.92f).padding(vertical = 20.dp),
        ) {
            Column(Modifier.padding(18.dp)) {
                MiuixText("作息时间表", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                MiuixText(
                    "现在用的是${periodSource ?: "默认作息"}。学校临时调整时间时，可以在这里改。",
                    color = SvMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 5.dp),
                )
                Column(
                    // 键盘弹出时先压缩列表，下面的按钮保持完整。
                    Modifier.weight(1f, fill = false).heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rows.forEachIndexed { index, row ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MiuixText("第 ${index + 1} 节", fontSize = 12.sp, modifier = Modifier.width(56.dp))
                            TimeField(row.first) { rows[index] = it to rows[index].second }
                            MiuixText("至", color = SvMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
                            TimeField(row.second) { rows[index] = rows[index].first to it }
                            Spacer(Modifier.weight(1f))
                            if (rows.size > 1) {
                                IconButton(onClick = { rows.removeAt(index) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Outlined.Close, "删除第 ${index + 1} 节", Modifier.size(15.dp), tint = SvMuted)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = rows.size < 30, onClick = { if (rows.size < 30) rows.add("00:00" to "00:00") }) {
                        MiuixText("＋ 加一节", color = SvAccent, fontSize = 12.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        rows.clear()
                        PeriodTable.DEFAULT.forEach { rows.add(it.start to it.end) }
                    }) { MiuixText("填入教务默认", color = SvMuted, fontSize = 12.sp) }
                }
                error?.let {
                    MiuixText(it, color = themeColor(Color(0xFFC92A2A), AppColors.Danger), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { closeWith { onSave(null) } }) { MiuixText("恢复默认", color = SvMuted) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = this@OriginDialog::dismiss) { MiuixText("取消") }
                    Button(
                        onClick = {
                            val normalized = rows.mapIndexed { index, row ->
                                (index + 1) to (PeriodTable.normalizeHhmm(row.first) to PeriodTable.normalizeHhmm(row.second))
                            }
                            val badFormat = normalized.firstOrNull { it.second.first == null || it.second.second == null }
                            if (badFormat != null) {
                                error = "第 ${badFormat.first} 节时间要写成 08:00 这样"
                                return@Button
                            }
                            val parsed = normalized.map { (period, times) -> PeriodSlot(period, times.first!!, times.second!!) }
                            val badOrder = parsed.firstOrNull {
                                PeriodTable.parseMinutes(it.start) >= PeriodTable.parseMinutes(it.end)
                            }
                            if (badOrder != null) {
                                error = "第 ${badOrder.period} 节的下课时间要晚于上课时间"
                                return@Button
                            }
                            val affected = affectedPeriodCourseCount(courses, initial, parsed)
                            if (affected > 0) pendingSave = parsed
                            else closeWith { onSave(parsed) }
                        },
                    ) { MiuixText("保存", color = AppColors.OnAccent) }
                }
            }
        }
    }
    pendingSave?.let { parsed ->
        val affected = affectedPeriodCourseCount(courses, initial, parsed)
        OriginAlertDialog(
            onDismissRequest = { pendingSave = null },
            title = { Text("后面的节次会前移") },
            text = { Text("后面的节次会前移，$affected 门课的上课时间会跟着变") },
            confirmButton = {
                TextButton(onClick = {
                    pendingSave = null
                    outerScope[0]?.closeWith { onSave(parsed) }
                }) { Text("继续保存") }
            },
            dismissButton = { TextButton(onClick = { pendingSave = null }) { Text("取消") } },
        )
    }
}

/** HH:mm 输入框：只吃数字，打满 3 位自动补冒号（800 → 8:00，1230 → 12:30） */
@Composable
internal fun TimeField(value: String, onChange: (String) -> Unit) {
    AppTextField(
        // 输入框里只放数字，冒号只在显示时补上，光标才不会错位。
        value = value.filter { it.isDigit() },
        onValueChange = { raw -> onChange(timeWithColon(raw.filter { it.isDigit() }.take(4))) },
        singleLine = true,
        modifier = Modifier.width(82.dp),
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = TimeColonTransformation,
    )
}

private fun timeWithColon(digits: String): String =
    if (digits.length <= 2) digits else digits.dropLast(2) + ":" + digits.takeLast(2)

private val TimeColonTransformation = VisualTransformation { text ->
    val digits = text.text.length
    val colon = digits - 2
    TransformedText(AnnotatedString(timeWithColon(text.text)), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = if (digits > 2 && offset > colon) offset + 1 else offset
        override fun transformedToOriginal(offset: Int) = if (digits > 2 && offset > colon) offset - 1 else offset
    })
}
