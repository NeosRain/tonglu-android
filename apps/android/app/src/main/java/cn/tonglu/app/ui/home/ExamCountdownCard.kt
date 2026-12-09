package cn.tonglu.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.exam.ExamSettings
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.data.exam.ExamSubjects
import cn.tonglu.app.ui.AppColors
import kotlinx.coroutines.delay

@Composable
internal fun ExamCountdownSection(store: ExamStore, onOpenCalendar: () -> Unit, onOpenExam: (ExamEvent) -> Unit) {
    if (!ExamSettings.enabledState) return

    val all by store.events.collectAsState()
    LaunchedEffect(Unit) { store.reload() }

    // M8 跨天刷新：每 30 秒对一次「今天」，**只有真跨天了才写状态**（写状态就会重组）。
    // 不做逐帧重绘，也不靠杀进程重开。
    var today by remember { mutableLongStateOf(ExamCountdown.todayEpochDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            val next = ExamCountdown.todayEpochDay()
            if (next != today) today = next
        }
    }

    // 只显示一项：置顶（pinned）且还没结束里**最近**的那条（homeList 已按剩余天数升序）。
    // §2.4 版式就是一行，多出来的靠「全部 ›」进日程页看。
    val upcoming = remember(all, today) { ExamCountdown.homeList(all, limit = 1) }
    val event = upcoming.firstOrNull() ?: return
    val result = ExamCountdown.of(event, fixedUtcPlus8 = event.category == ExamCategory.NATIONAL) ?: return

    HorizontalDivider(Modifier.padding(top = 6.dp), color = AppColors.Divider)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).clickable(
                role = Role.Button, onClickLabel = "查看考试详情", onClick = { onOpenExam(event) },
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Event, null, tint = AppColors.AccentInk, modifier = Modifier.size(18.dp))
            Text(
                event.title.ifBlank { ExamSubjects.labelOf(event.subjectKey) },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val countdown = result.label + if (result.needsVerify) "（待核实）" else ""
            Text(
                if (result.urgent) "临近 · $countdown" else countdown,
                color = if (result.urgent) AppColors.Danger else AppColors.AccentInk,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
        IconButton(onClick = onOpenCalendar) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "打开考试日历", tint = AppColors.TextSecondary)
        }
    }
}
