package cn.tonglu.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.diary.DiaryData
import cn.tonglu.app.data.diary.DiaryDates
import cn.tonglu.app.data.diary.DiaryReminders
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.diary.DiaryPage
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.home.widgets.WidgetCaption

@Composable
internal fun DiaryHomeCard(data: DiaryData, now: Long, compact: Boolean, open: (String) -> Unit) {
    val today = DiaryDates.dayAt(now)
    val plans = data.plans.filter { it.day == today }
    val summaryDue = DiaryReminders.summaryDue(data, now)
    val survey = DiaryReminders.pendingSurveyWeek(data, now)
    val quickColors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)
    val quickOrigin = rememberLaunchSource(DiaryPage.WRITE, 24.dp, surfaceColor = quickColors.containerColor)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
        val summary: @Composable () -> Unit = {
            Text(if (data.example) "灵感与计划（示例）" else "灵感与计划",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            WidgetCaption(if (plans.isEmpty()) "暂无计划" else "已完成 ${plans.count { it.done }} / ${plans.size}")
        }
        val write: @Composable () -> Unit = {
            TextButton(
                onClick = { quickOrigin.launch { open(DiaryPage.WRITE.name) } },
                modifier = Modifier.launchOrigin(quickOrigin).heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = AppColors.AccentInk),
            ) { Text(if (data.example) "记一下（示例）" else "记一下") }
        }
        if (compact) {
            summary()
            write()
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) { summary() }
                write()
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { open(DiaryPage.HABITS.name) }, modifier = Modifier.launchOrigin()) { Text("不做清单") }
            if (summaryDue) TextButton(onClick = { open(DiaryPage.SUMMARY.name) }, modifier = Modifier.launchOrigin()) {
                Text("待写小结")
            }
            if (survey != null) TextButton(onClick = { open(DiaryPage.SURVEY.route(survey)) }, modifier = Modifier.launchOrigin()) {
                Text(if (survey == DiaryDates.week(today)) "本周问卷" else "上周问卷")
            }
        }
    }
}
