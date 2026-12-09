package cn.tonglu.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.exam.ExamSettings
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.data.exam.ExamSubjects
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.home.widgets.WidgetCaption

internal data class HomeExamCountdown(val event: ExamEvent, val countdown: ExamCountdown.Result)

@Composable
internal fun rememberHomeExam(store: ExamStore, now: Long, pinnedOnly: Boolean): HomeExamCountdown? {
    val events by store.events.collectAsState()
    return remember(events, now, pinnedOnly) {
        val candidates = if (pinnedOnly) events else events.map { if (it.pinned) it else it.copy(pinned = true) }
        ExamCountdown.homeList(candidates, nowMillis = now, limit = 1).firstOrNull()?.let { event ->
            val original = events.first { it.id == event.id }
            ExamCountdown.of(original, now, fixedUtcPlus8 = original.category == ExamCategory.NATIONAL)?.let {
                HomeExamCountdown(original, it)
            }
        }
    }
}

@Composable
internal fun HomeExamSummary(
    exam: HomeExamCountdown?,
    onOpenCalendar: () -> Unit,
    onOpenExam: (ExamEvent) -> Unit,
    showHeading: Boolean = true,
) {
    val activeExam = exam?.takeIf { ExamSettings.enabledState }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
            if (activeExam != null) onOpenExam(activeExam.event) else onOpenCalendar()
        },
        verticalArrangement = Arrangement.Center,
    ) {
        if (showHeading) WidgetCaption("考试倒计时")
        if (activeExam == null) {
            WidgetCaption(if (!ExamSettings.enabledState) "考试倒计时已关闭" else if (showHeading) "暂无置顶考试" else "暂无近期考试")
        } else {
            val event = activeExam.event
            Text(event.title.ifBlank { ExamSubjects.labelOf(event.subjectKey) },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val countdown = activeExam.countdown
            val label = countdown.label + if (countdown.needsVerify) "（待核实）" else ""
            Text(if (countdown.urgent) "临近 · $label" else label,
                color = if (countdown.urgent) AppColors.Danger else AppColors.AccentInk,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
