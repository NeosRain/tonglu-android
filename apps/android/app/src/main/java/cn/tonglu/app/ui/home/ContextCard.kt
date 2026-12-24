package cn.tonglu.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.Holidays
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.exam.ExamSubjects
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.tools.ToolDestination.Page
import cn.tonglu.app.ui.rememberToolPreferences
import cn.tonglu.app.ui.tools.ToolLab
import cn.tonglu.app.ui.timetable.TodayCourseState
import kotlinx.coroutines.delay
import java.util.Calendar

internal enum class ContextKind(val label: String) {
    Exam("考试"), Ongoing("上课中"), Before("上课前"), Tomorrow("明日首节"), Classroom("空教室"),
}

internal data class ContextPage(
    val kind: ContextKind,
    val title: String,
    val hint: String = "",
    val detail: String = "",
)

internal enum class ContextDisplay { Hidden, Placeholder, Pages }

internal fun contextDisplay(pages: List<ContextPage>, editing: Boolean) = when {
    pages.isNotEmpty() -> ContextDisplay.Pages
    editing -> ContextDisplay.Placeholder
    else -> ContextDisplay.Hidden
}

private fun CourseDto.contextTitle() = listOfNotNull(name, location?.takeIf { it.isNotBlank() }).joinToString(" · ")

private fun examPage(exams: List<ExamEvent>, now: Long): ContextPage? {
    val (exam, countdown) = exams.asSequence().filter { it.preparing }.mapNotNull { event ->
        val result = ExamCountdown.of(event, now, event.category == ExamCategory.NATIONAL)
        result?.takeIf { it.days in 0..7 }?.let { event to it }
    }.minByOrNull { it.second.days } ?: return null
    val name = exam.title.ifBlank { ExamSubjects.labelOf(exam.subjectKey) }
    return ContextPage(ContextKind.Exam, "今晚刷 20 道$name", "$name ${countdown.label}",
        if (countdown.needsVerify) "考试日期待核实" else "")
}

internal fun contextPages(
    now: Long,
    courses: List<CourseDto>,
    termStart: String?,
    exams: List<ExamEvent>,
    freeRooms: Int?,
    periods: List<PeriodSlot> = PeriodTable.DEFAULT,
): List<ContextPage> = buildList {
    val clock = Calendar.getInstance().apply { timeInMillis = now }
    val hour = clock.get(Calendar.HOUR_OF_DAY)
    if (hour >= 18) examPage(exams, now)?.let { add(it) }

    val schedule = todaySchedule(courses, periods, termStart, now)
    val slots = periods.associateBy { it.period }
    fun detail(course: CourseDto): String {
        val start = slots[course.startPeriod]?.start
        val end = slots[course.endPeriod]?.end
        val time = if (start != null && end != null) "$start–$end" else null
        return listOfNotNull(time, course.teacher?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    when (val focus = schedule.focus) {
        is TodayScheduleFocus.Today -> {
            val next = if (focus.timing.state == TodayCourseState.Ongoing) {
                val course = focus.course
                val end = slots.getValue(course.endPeriod).end
                add(ContextPage(ContextKind.Ongoing, course.contextTitle(), "$end 下课", detail(course)))
                schedule.laterToday.firstOrNull()
            } else focus.course
            if (next != null) {
                val start = PeriodTable.parseMinutes(slots.getValue(next.startPeriod).start)
                val minutes = start - (hour * 60 + clock.get(Calendar.MINUTE))
                if (minutes in 1..30) {
                    add(ContextPage(ContextKind.Before, next.contextTitle(), "$minutes 分钟后", detail(next)))
                }
            }
        }
        is TodayScheduleFocus.Tomorrow -> {
            val course = focus.firstCourse
            val title = when {
                course != null -> course.contextTitle()
                Holidays.isHoliday(ScheduleText.plusDays(now, 1)) -> "明天放假"
                courses.isNotEmpty() -> "明天没有课"
                else -> null
            }
            if (title != null) add(ContextPage(ContextKind.Tomorrow, title, detail = course?.let(::detail).orEmpty()))
        }
        TodayScheduleFocus.NoCourseToday -> Unit
    }
    if (freeRooms != null) add(ContextPage(ContextKind.Classroom, "$freeRooms 间", "当前时段空闲"))
}

@Composable
internal fun rememberContextPages(
    courses: List<CourseDto>,
    termStart: String?,
    exams: List<ExamEvent>,
    freeRooms: Int?,
): List<ContextPage> {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = System.currentTimeMillis()
        }
    }
    val periods = PeriodTable.slots()
    return remember(now, courses, termStart, exams, freeRooms, periods) {
        contextPages(now, courses, termStart, exams, freeRooms, periods)
    }
}

@Composable
internal fun ContextCard(
    pages: List<ContextPage>,
    mapAvailable: Boolean,
    labEnabled: Set<String> = rememberToolPreferences().labEnabled,
    onOpen: (Page) -> Unit,
) {
    // 首要情境切换时回到首页，倒计时每分钟更新时保留用户翻到的页。
    key(pages.first().kind, pages.first().title) {
        val pager = rememberPagerState { pages.size }
        AppSurface(Modifier.fillMaxWidth()) {
            HorizontalPager(
                state = pager, modifier = Modifier.fillMaxWidth(),
                beyondViewportPageCount = pages.lastIndex, userScrollEnabled = pages.size > 1,
            ) { index ->
                ContextPanel(pages[index], index, pages.size, mapAvailable, labEnabled, onOpen)
            }
        }
    }
}

@Composable
private fun ContextPanel(
    page: ContextPage,
    index: Int,
    count: Int,
    mapAvailable: Boolean,
    labEnabled: Set<String>,
    onOpen: (Page) -> Unit,
) {
    // 固定蓝色横幅配同一套前景，避免用户的自定义强调色改变白字对比度。
    val palette = AppPalette.Alipay.colors(isDark = false)
    val ink = palette.onAccent
    val blue = palette.accentInk
    val gradient = if (page.kind == ContextKind.Exam) {
        Brush.linearGradient(listOf(lerp(blue, palette.textPrimary, .82f), lerp(blue, palette.textPrimary, .48f)))
    } else {
        Brush.linearGradient(listOf(lerp(blue, palette.textPrimary, .22f), blue))
    }
    Column(
        Modifier.fillMaxWidth().background(gradient).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("此刻 · ${page.kind.label}", color = ink, style = MaterialTheme.typography.labelMedium)
            Text(page.hint, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.labelMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Text(page.title, color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (page.detail.isNotEmpty()) Text(page.detail, color = ink, style = MaterialTheme.typography.bodyMedium)
        val notesVisible = !ToolLab.isClosed(Page.CourseNotes.id, labEnabled)
        val hasActions = when (page.kind) {
            ContextKind.Exam -> true
            ContextKind.Before -> mapAvailable || notesVisible
            ContextKind.Ongoing -> notesVisible
            ContextKind.Classroom -> true
            ContextKind.Tomorrow -> false
        }
        if (hasActions || count > 1) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable
                    fun action(text: String, destination: Page, primary: Boolean = true) {
                        Button(
                            onClick = { onOpen(destination) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (primary) ink else Color.Transparent,
                                contentColor = if (primary) blue else ink,
                            ),
                        ) { Text(text) }
                    }
                    when (page.kind) {
                        ContextKind.Exam -> action("进刷题室", Page.Questions)
                        ContextKind.Before -> {
                            if (mapAvailable) action("怎么走", Page.CampusMap)
                            if (notesVisible) action("课堂笔记", Page.CourseNotes, primary = !mapAvailable)
                        }
                        ContextKind.Ongoing -> if (notesVisible) action("课堂笔记", Page.CourseNotes)
                        ContextKind.Classroom -> action("去看看", Page.EmptyClassroom)
                        ContextKind.Tomorrow -> Unit
                    }
                }
                if (count > 1) Row(Modifier.padding(start = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(count) { dot ->
                        val selected = dot == index
                        Box(Modifier.size(if (selected) 14.dp else 5.dp, 5.dp)
                            .background(if (selected) ink else ink.copy(alpha = .5f), CircleShape))
                    }
                }
            }
        }
    }
}
