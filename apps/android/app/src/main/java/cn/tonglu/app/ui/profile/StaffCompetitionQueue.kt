package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.PageGutter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.competition.CompetitionYearHeader
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card as MiuixCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StaffCompetitionQueue(
    viewModel: AppViewModel,
    sessionId: String,
    revision: Int,
    refresh: Int,
    modifier: Modifier,
) {
    var page by remember { mutableStateOf<StaffCompetitionPage?>(null) }
    var expandedYears by remember(sessionId) { mutableStateOf(emptySet<Int>()) }
    var attempt by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf("") }
    var failures by remember { mutableStateOf(emptyList<String>()) }
    var busy by remember { mutableStateOf(false) }
    val picks = remember { mutableStateMapOf<String, StaffCompetitionDates>() }
    var checked by remember { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(sessionId, revision, refresh, attempt) {
        val previous = page?.items.orEmpty().associateBy { it.id }
        page = null
        loadError = null
        staffResult { viewModel.communityAuthorized(sessionId) { staffCompetitionQueue(it) } }
            .onSuccess { result ->
                val updatedPicks = result.items.associate { row ->
                    val old = previous[row.id]
                    val sameVersion = old != null && old.updatedAt == row.updatedAt && old.evidenceId == row.evidenceId
                    row.id to (picks[row.id]?.takeIf { sameVersion }
                        ?: StaffCompetitionDates(row.defaultRegistration, row.defaultEnd))
                }
                picks.clear()
                picks.putAll(updatedPicks)
                checked = emptySet()
                page = result
            }
            .onFailure { loadError = it.staffMessage() }
    }

    fun decide(rows: List<StaffCompetition>, publish: Boolean) {
        busy = true
        notice = ""
        failures = emptyList()
        val decisions = rows.associate { it.id to picks.getValue(it.id) }
        scope.launch {
            val rejected = mutableListOf<String>()
            try {
                for (row in rows) {
                    val dates = decisions.getValue(row.id)
                    val request = StaffCompetitionDecision(
                        if (publish) "PUBLISH" else "IGNORE", row.updatedAt, row.evidenceId,
                        dates.registration, dates.competitionEnd,
                    )
                    staffResult { viewModel.communityAuthorized(sessionId) { staffCompetitionDecision(it, row.id, request) } }
                        .onFailure { rejected += "${row.title}：${it.staffMessage()}" }
                }
                val done = rows.size - rejected.size
                if (done > 0) {
                    notice = if (publish) "已发布 $done 场竞赛" else "已忽略"
                    viewModel.staff.refreshStaffCounts(sessionId)
                }
                failures = rejected
                attempt++
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(PageGutter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (notice.isNotEmpty()) item { Text(notice, color = AppColors.TextSecondary) }
        items(failures) { Text(it, color = AppColors.Danger) }
        val result = page
        val error = loadError
        when {
            error != null -> item { StaffLoadError(error) { attempt++ } }
            result == null -> item { CircularProgressIndicator(color = AppColors.Accent, modifier = Modifier.size(24.dp)) }
            else -> {
                result.summary?.let { summary ->
                    item {
                        val expired = summary.addedExpired?.let { "（其中已过期 $it）" }.orEmpty()
                        Text(
                            "${summary.timeLabel} 同步 · 新增 ${summary.added}$expired / 变化 ${summary.changed} / 下架 ${summary.removed}",
                            color = AppColors.TextSecondary,
                        )
                    }
                }
                val selected = result.items.filter { it.id in checked }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                        Text(if (result.total == 0) "暂无待发布竞赛" else "共 ${result.total} 条", color = AppColors.TextPrimary)
                        if (result.items.isNotEmpty()) {
                            TextButton(
                                enabled = !busy && selected.isNotEmpty() && selected.all { picks.getValue(it.id).canPublish(it) },
                                onClick = { decide(selected, publish = true) },
                            ) { Text("核实并发布所选（${selected.size}）") }
                        }
                    }
                }
                fun LazyListScope.competitions(rows: List<StaffCompetition>) {
                    items(rows, key = { it.id }) { row ->
                        val dates = picks.getValue(row.id)
                        StaffCompetitionCard(
                            row, dates, row.id in checked, busy,
                            onDates = {
                                picks[row.id] = it
                                if (!it.canPublish(row)) checked = checked - row.id
                            },
                            onChecked = { checked = if (it) checked + row.id else checked - row.id },
                            onPublish = { decide(listOf(row), publish = true) },
                            onIgnore = { decide(listOf(row), publish = false) },
                        )
                    }
                }

                competitions(result.active)
                if (result.expiredByYear.isNotEmpty()) item { Text("已过期赛事", color = AppColors.TextPrimary) }
                result.expiredByYear.forEach { group ->
                    val expanded = group.year in expandedYears
                    item(key = "year-${group.year}") {
                        CompetitionYearHeader(group.year, group.count, expanded) {
                            expandedYears = if (expanded) expandedYears - group.year else expandedYears + group.year
                            if (expanded) checked = checked - group.items.map { it.id }.toSet()
                        }
                    }
                    if (expanded) competitions(group.items)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffCompetitionCard(
    row: StaffCompetition,
    dates: StaffCompetitionDates,
    checked: Boolean,
    busy: Boolean,
    onDates: (StaffCompetitionDates) -> Unit,
    onChecked: (Boolean) -> Unit,
    onPublish: () -> Unit,
    onIgnore: () -> Unit,
) {
    MiuixCard(insideMargin = PaddingValues(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(row.title, style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary)
            val status = when {
                row.removed -> "来源已下架"
                row.sourceChanged -> "源已变化，待复核"
                else -> "草稿"
            }
            Text(status, color = if (row.removed) AppColors.Danger else AppColors.TextSecondary)
            row.organizer?.let { Text(it, color = AppColors.TextSecondary) }
            row.publishedAt?.let { Text("来源发布时间 $it", color = AppColors.TextSecondary) }
            row.period?.let { Text("抓取的比赛时间 $it", color = AppColors.TextSecondary) }
            row.sourceExcerpt?.let { excerpt ->
                var show by remember(excerpt) { mutableStateOf(false) }
                TextButton(onClick = { show = !show }) { Text(if (show) "收起原文摘录" else "查看原文摘录") }
                if (show) Text(excerpt, color = AppColors.TextPrimary)
            }
            if (row.needsTitle && !row.removed) {
                Text("请先在管理台竞赛目录补录标题。", color = AppColors.TextSecondary)
            } else if (!row.removed && row.candidates.any { !it.sourceExcerpt.isNullOrBlank() }) {
                DateMenu("报名截止", row.candidates, dates.registration, !busy) { onDates(dates.copy(registration = it)) }
                DateMenu("比赛结束", row.candidates, dates.competitionEnd, !busy) { onDates(dates.copy(competitionEnd = it)) }
            } else if (!row.removed) {
                Text("暂无带原文摘录的日期，可在管理台竞赛目录补录。", color = AppColors.TextSecondary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!row.removed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = onChecked, enabled = !busy && dates.canPublish(row))
                        Text("加入批量发布", color = AppColors.TextPrimary)
                    }
                    TextButton(onClick = onPublish, enabled = !busy && dates.canPublish(row)) { Text("核实并发布") }
                }
                TextButton(onClick = onIgnore, enabled = !busy) { Text("忽略") }
            }
        }
    }
}

@Composable
private fun DateMenu(
    label: String,
    candidates: List<StaffCompetitionCandidate>,
    selected: Int?,
    enabled: Boolean,
    onSelected: (Int?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val candidate = selected?.let { candidates[it] }
    Column {
        Box {
            TextButton(onClick = { expanded = true }, enabled = enabled) {
                Text("$label · ${candidate?.label ?: "未核实"}")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("未核实") }, onClick = { onSelected(null); expanded = false })
                candidates.forEachIndexed { index, item ->
                    DropdownMenuItem(
                        text = { Text("${item.label}\n${item.sourceExcerpt.orEmpty()}", maxLines = 3) },
                        onClick = { onSelected(index); expanded = false },
                        enabled = !item.sourceExcerpt.isNullOrBlank(),
                    )
                }
            }
        }
        candidate?.sourceExcerpt?.let { Text(it, color = AppColors.TextSecondary) }
    }
}
