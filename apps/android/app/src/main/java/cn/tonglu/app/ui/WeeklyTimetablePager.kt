package cn.tonglu.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.ui.timetable.timetableInk
import cn.tonglu.app.ui.timetable.timetableTodayColumn
import cn.tonglu.app.ui.timetable.timetableWeekdayEnd
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Text as MiuixText

internal fun weekPagerHeight(
    page: Int,
    offsetFraction: Float,
    heightOf: (Int) -> Float?,
    currentHeight: Float,
): Float {
    val current = heightOf(page) ?: currentHeight
    val offset = abs(offsetFraction).coerceIn(0f, 1f)
    if (offset == 0f) return current
    val neighbor = heightOf(page + if (offsetFraction >= 0f) 1 else -1) ?: return current
    return current + (neighbor - current) * offset
}

/** 课表区域的周次手势由内层 Pager 处理，页面切换由外层 Pager 处理。 */
@Composable
internal fun WeeklyTimetablePager(
    allCourses: List<CourseDto>, selectedWeek: Int, currentWeek: Int?, termStart: String?,
    search: String, nowMinutes: Int, onWeekChange: (Int) -> Unit, expanded: Boolean,
    modifier: Modifier = Modifier, onImport: (() -> Unit)? = null,
    dateEpochDay: Long = ScheduleText.todayEpochDay(),
    onLongPressCourse: (CourseDto) -> Unit,
    onTapCourse: (CourseDto, ContainerOrigin?) -> Unit = { _, _ -> },
    onRescheduleCourse: ((CourseDto, CourseDto, (Boolean, String) -> Unit) -> Unit)? = null,
) {
    val today = remember(dateEpochDay) { ScheduleText.todayWeekday() }
    var dragging by remember { mutableStateOf(false) }
    val lastWeek = maxOf(20, selectedWeek, currentWeek ?: 0,
        allCourses.maxOfOrNull { it.weeks.maxOrNull() ?: it.endWeek } ?: 0)
    val pager = rememberPagerState(initialPage = selectedWeek, pageCount = { lastWeek + 1 })
    val pageHeights = remember { mutableStateMapOf<Int, Float>() }
    val lastHeight = remember { floatArrayOf(0f) }
    val latestOnWeekChange by rememberUpdatedState(onWeekChange)
    // 程序化跳页（点周次胶囊）的目标页。跳页途中 currentPage 会掠过中间页并翻转，
    // 中间值一旦回写 selectedWeek，下面按 key 重启的 LaunchedEffect 就会取消正在飞的
    // animateScrollToPage，且新协程 currentPage==selectedWeek 直接 no-op —— 滚动死在
    // 中间页，点「第 8 周」落在第 3 周（2026-10-06 审查发现的回归）。
    // 所以跳页期间 pager→state 方向静默；落位后 finally 清标记（已被新目标取代时不清）。
    var jumpTarget by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedWeek) {
        if (pager.currentPage != selectedWeek) {
            jumpTarget = selectedWeek
            try {
                val pageSize = pager.layoutInfo.pageSize
                val from = pager.currentPage + pager.currentPageOffsetFraction
                val distance = selectedWeek - from
                if (!expanded && pageSize > 0) {
                    // 非全屏课表跨多页跳转时，animateScrollToPage 会先 snapToItem，高度会跳变；
                    // 连续滚过去，让 currentPageOffsetFraction 逐页驱动容器高度。
                    val duration = (220 + 40 * (abs(distance) - 1f)).roundToInt().coerceIn(220, 600)
                    pager.animateScrollBy(
                        value = distance * pageSize,
                        animationSpec = tween(duration, easing = FastOutSlowInEasing),
                    )
                } else {
                    pager.animateScrollToPage(selectedWeek)
                }
            } finally {
                if (jumpTarget == selectedWeek) jumpTarget = null
            }
        }
    }
    LaunchedEffect(pager) {
        // 2026-10-06 修「滑页时周次数字滞后」：原先监听 settledPage（动画/惯性**完全停稳**才变），
        // 滑动过程中标题周数和周次胶囊全都不动、停稳了才猛跳一下，观感就是「数字跳得不快」。
        // currentPage 在页面滑过一半的瞬间就切换，数字跟着手走；drop(1) 跳过初始页，
        // 避免刚打开就回调一次把 selectedWeek 重写。
        snapshotFlow { pager.currentPage }.drop(1).distinctUntilChanged().collect { page ->
            if (jumpTarget == null) latestOnWeekChange(page)
        }
    }
    val matching = remember(allCourses, search) {
        allCourses.filter { search.isBlank() || it.name.contains(search, true) ||
            it.location.orEmpty().contains(search, true) || it.teacher.orEmpty().contains(search, true) }
    }
    val courseEnd = remember(allCourses) { allCourses.maxOfOrNull { it.weeks.maxOrNull() ?: it.endWeek } }
    val container = if (expanded) {
        modifier.fillMaxWidth()
    } else {
        modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            // 课表页要按自然高度量，才能记住每一页自己的高度；父级吸附高度再按滑动进度取值。
            val placeable = measurable.measure(
                constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
            )
            val fallback = pageHeights[pager.currentPage]
                ?: lastHeight[0].takeIf { it > 0f }
                ?: placeable.height.toFloat()
            val height = weekPagerHeight(
                page = pager.currentPage,
                offsetFraction = pager.currentPageOffsetFraction,
                heightOf = { pageHeights[it] },
                currentHeight = fallback,
            )
            lastHeight[0] = height
            val targetHeight = height.roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth), targetHeight) {
                placeable.placeRelative(0, 0)
            }
        }
    }
    Box(container) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth(),
            beyondViewportPageCount = 0, key = { it }, verticalAlignment = Alignment.Top, userScrollEnabled = !dragging && !(expanded && onRescheduleCourse != null)) { page ->
            val courses = remember(matching, page) { matching.filter { page == 0 || it.activeInWeek(page) } }
            val todayColumn = timetableTodayColumn(page, currentWeek, today)
            val finished = page > 0 && courseEnd != null && page > courseEnd
            val message = when {
                allCourses.isEmpty() -> "还没有导入课表"
                finished -> "本学期已上完"
                search.isNotBlank() -> "没搜到这门课，换个词或切到全部周次看看"
                else -> "这一周没有课"
            }
            Column(Modifier.fillMaxWidth()
                .then(if (!expanded) Modifier.onSizeChanged { pageHeights[page] = it.height.toFloat() } else Modifier)
                .then(if (expanded && onRescheduleCourse == null) Modifier.fillMaxHeight().verticalScroll(rememberScrollState())
                    else if (expanded) Modifier.fillMaxHeight() else Modifier)
                .padding(horizontal = if (expanded) 10.dp else 2.dp)
                .padding(bottom = if (expanded && currentWeek != null && selectedWeek != currentWeek) 56.dp else 0.dp)) {
                if (courses.isEmpty()) {
                    Column(Modifier.fillMaxWidth().timetableWeekdayEnd(page == pager.currentPage, empty = true)
                        .heightIn(min = 132.dp).padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        val ink = timetableInk(AppColors.TextMuted)
                        MiuixText(message, modifier = ink.label(), color = ink.color)
                        if (!finished && onImport != null) {
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onImport, colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent)) {
                                MiuixText("导入课表", color = AppColors.OnAccent)
                            }
                        }
                    }
                } else if (expanded && onRescheduleCourse != null) {
                    TimetableEditGrid(courses, allCourses, Modifier.fillMaxSize(),
                        weekStartMillis = if (page > 0) ScheduleText.weekStartOfTerm(termStart, page) else null,
                        today = todayColumn,
                        onTapCourse = onTapCourse, onDragging = { dragging = it }, onSave = onRescheduleCourse,
                        trackHeader = page == pager.currentPage)
                } else {
                    TimetableGrid(courses = courses,
                        today = todayColumn,
                        expanded = expanded, nowMinutes = nowMinutes,
                        weekStartMillis = if (page > 0) ScheduleText.weekStartOfTerm(termStart, page) else null,
                        onLongPressCourse = onLongPressCourse, onTapCourse = onTapCourse,
                        trackHeader = page == pager.currentPage)
                }
            }
        }
        if (expanded && currentWeek != null && selectedWeek != currentWeek) {
            Button(onClick = { latestOnWeekChange(currentWeek) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
                MiuixText("今", color = AppColors.OnAccent)
            }
        }
    }
}
