package cn.tonglu.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.CreateCourseRequest
import cn.tonglu.app.data.PeriodSlot
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.WeekSpec
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.timetable.CourseRecognitionActions
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

internal val PeriodSelectionSaver: Saver<PeriodSelection, Any> = listSaver(
    save = { listOf(it.weekday, it.periods.first, it.periods.last) },
    restore = { PeriodSelection(it[0], it[1]..it[2]) },
)

@Composable
internal fun AddCourseScreen(
    slots: List<PeriodSlot>,
    saving: Boolean,
    saveError: String?,
    onBack: () -> Unit,
    onEditPeriods: () -> Unit,
    onSave: (CreateCourseRequest, onSaved: () -> Unit) -> Unit,
    onDirtyChange: (Boolean) -> Unit = {},
    discardRequest: Int = 0,
) {
    val maxPeriod = slots.last().period.coerceAtMost(30)
    var name by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var teacher by rememberSaveable { mutableStateOf("") }
    var selection by rememberSaveable(stateSaver = PeriodSelectionSaver) {
        mutableStateOf(PeriodSelection(ScheduleText.todayWeekday(), 1..minOf(2, maxPeriod)))
    }
    var weeks by rememberSaveable { mutableStateOf(WeekPreset.ALL.weeks) }
    var dirty by rememberSaveable { mutableStateOf(false) }
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    fun markDirty(value: Boolean = true) {
        dirty = value
        onDirtyChange(value)
    }
    LaunchedEffect(dirty) { onDirtyChange(dirty) }
    LaunchedEffect(discardRequest) { if (discardRequest > 0) showDiscard = true }
    val requestBack = { if (dirty) showDiscard = true else onBack() }
    BackHandler(enabled = dirty && !saving && !showDiscard) { requestBack() }
    val scroll = rememberScrollState()
    val backdrop = rememberLayerBackdrop()
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + GlassTokens.TopBarInsetDp.dp
    val periods = selection.periods
    val validPeriods = !periods.isEmpty() && periods.last <= 30

    Box(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).imePadding()) {
        Column(
            Modifier.fillMaxSize().layerBackdrop(backdrop).verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 12.dp).padding(top = top + 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiuixTextField(name, { name = it.take(40); markDirty() }, Modifier.fillMaxWidth(), label = "课程名称（必填）", singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiuixTextField(location, { location = it.take(30); markDirty() }, Modifier.weight(1f), label = "教室", singleLine = true)
                MiuixTextField(teacher, { teacher = it.take(20); markDirty() }, Modifier.weight(1f), label = "老师", singleLine = true)
            }
            saveError?.let { Text(it, color = AppColors.Danger) }
            PickerCard {
                val day = ScheduleText.shortWeekday(selection.weekday)
                val range = if (periods.first == periods.last) "${periods.first}" else "${periods.first}-${periods.last}"
                val time = PeriodTable.timeText(periods.first, periods.last)
                val detail = if (time.isEmpty()) "" else "（$time）"
                PickerHeading("节次网格拖选", if (validPeriods) "已选：$day $range 节$detail" else "请重新选择节次")
                PeriodGrid(maxOf(maxPeriod, periods.last.coerceAtMost(30)), selection) { selection = it; markDirty() }
            }
            PickerCard {
                WeekPicker(weeks) { weeks = it; markDirty() }
            }
            Surface(
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = AppColors.SurfaceOpaque,
            ) {
                Row(
                    Modifier.clickable(onClick = onEditPeriods).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("作息时间表", Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.Medium)
                    Text("设置上下课时间", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = AppColors.TextSecondary)
                }
            }
            PickerCard {
                CourseRecognitionActions { draft ->
                    draft.name?.let { name = it }
                    draft.teacher?.let { teacher = it }
                    draft.location?.let { location = it }
                    val start = draft.startPeriod ?: selection.periods.first
                    val end = draft.endPeriod ?: draft.startPeriod ?: selection.periods.last
                    selection = PeriodSelection(draft.weekday ?: selection.weekday, start..end)
                    if (draft.startWeek != null || draft.endWeek != null || draft.weekMode != null) {
                        val from = draft.startWeek ?: 1
                        val to = draft.endWeek ?: maxOf(from, 20)
                        val mode = draft.weekMode ?: WeekSpec.EVERY
                        weeks = if (mode == WeekSpec.EVERY) (from..to).toList() else WeekSpec.build(mode, from, to)
                    }
                    markDirty()
                }
            }
        }
        GlassTopBar(backdrop = backdrop, scrollOffsetPx = { scroll.value.toFloat() }) {
            BackButton(onClick = requestBack, enabled = !saving)
            Text("添加课程", Modifier.weight(1f).padding(start = 8.dp), color = AppColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(
                onClick = {
                    onSave(selection.request(name, location, teacher, weeks)) {
                        showDiscard = false
                        markDirty(false)
                        onBack()
                    }
                },
                enabled = !saving && validPeriods && canSaveCourse(name, weeks),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) { Text(if (saving) "保存中…" else "保存") }
        }
    }
    if (showDiscard) OriginAlertDialog(
        onDismissRequest = { if (!saving) showDiscard = false },
        title = { Text("放弃这门课？") },
        text = { Text("已填写的内容不会保存") },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    showDiscard = false
                    markDirty(false)
                    onBack()
                },
            ) { Text("放弃", color = AppColors.Danger) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = { showDiscard = false }) { Text("继续填写") }
        },
    )
}

@Composable
private fun PickerCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = AppColors.SurfaceOpaque) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun PickerHeading(title: String, summary: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = AppColors.TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        Text(summary, Modifier.weight(1f).padding(start = 6.dp), color = AppColors.AccentInk,
            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
    }
}

@Composable
private fun PeriodGrid(count: Int, selection: PeriodSelection, onSelect: (PeriodSelection) -> Unit) {
    val rowHeight = maxOf(28.dp, with(LocalDensity.current) { 20.sp.toDp() })
    val days = "一二三四五六日"
    Row {
        Text("节", Modifier.width(rowHeight), color = AppColors.TextSecondary, textAlign = TextAlign.Center, fontSize = 12.sp)
        days.forEach { day ->
            Text(day.toString(), Modifier.weight(1f), color = AppColors.TextSecondary, textAlign = TextAlign.Center, fontSize = 12.sp)
        }
    }
    Row {
        // 节号列留给页面滚动，只有七列课格接管拖动。
        Column(Modifier.width(rowHeight)) {
            for (period in 1..count) {
                Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                    Text("$period", color = AppColors.TextSecondary, fontSize = 12.sp)
                }
            }
        }
        Column(Modifier.weight(1f).pointerInput(count) {
            awaitEachGesture {
                fun cell(position: Offset) = CourseCell(
                    (position.x * 7 / size.width).toInt().coerceIn(0, 6) + 1,
                    (position.y * count / size.height).toInt().coerceIn(0, count - 1) + 1,
                )
                val down = awaitFirstDown()
                down.consume()
                val anchor = cell(down.position)
                onSelect(anchor.dragTo(anchor))
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    change.consume()
                    onSelect(anchor.dragTo(cell(change.position)))
                    if (!change.pressed) break
                }
            }
        }) {
            for (period in 1..count) {
                Row(Modifier.height(rowHeight)) {
                    for (day in 1..7) {
                        val active = day == selection.weekday && period in selection.periods
                        Box(
                            Modifier.weight(1f).fillMaxHeight().padding(1.5.dp)
                                .background(if (active) AppColors.Accent else AppColors.ChipIdle, RoundedCornerShape(5.dp))
                                .semantics {
                                    contentDescription = "${ScheduleText.shortWeekday(day)}第${period}节"
                                    selected = active
                                    onClick { onSelect(PeriodSelection(day, period..period)); true }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (active) Text("$period", color = AppColors.OnAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekPicker(weeks: List<Int>, onSelect: (List<Int>) -> Unit) {
    val lastWeek = maxOf(20, weeks.lastOrNull() ?: 0)
    PickerHeading("周次点选（1–$lastWeek 周）", if (weeks.isEmpty()) "已选 0 周" else "已选 ${weekSummary(weeks)}")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        WeekPreset.entries.forEach { preset ->
            val active = weeks == preset.weeks
            Surface(
                Modifier.semantics { selected = active }.clickable { onSelect(preset.weeks) },
                shape = RoundedCornerShape(8.dp), color = AppColors.ChipIdle,
            ) {
                Text(preset.label, Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                    color = if (active) AppColors.AccentInk else AppColors.TextSecondary,
                    fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= with(LocalDensity.current) { 280.sp.toDp() }) 10 else 5
        Column {
            (1..lastWeek).chunked(columns).forEach { row ->
                Row {
                    row.forEach { week ->
                        val active = week in weeks
                        Surface(
                            Modifier.weight(1f).padding(1.5.dp).semantics { selected = active }
                                .clickable { onSelect(if (active) weeks - week else (weeks + week).sorted()) },
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) AppColors.Accent else AppColors.ChipIdle,
                        ) {
                            Text("$week", Modifier.padding(vertical = 7.dp), textAlign = TextAlign.Center,
                                color = if (active) AppColors.OnAccent else AppColors.TextSecondary,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                }
            }
        }
    }
}
