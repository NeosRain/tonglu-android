package cn.tonglu.app.ui.learning

import cn.tonglu.app.ui.components.AppTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.listening.QuestionAttempt
import cn.tonglu.app.ui.AppColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MockExamScreen(store: CourseBankStore, saved: SavedBank, changed: () -> Unit, close: () -> Unit) {
    val info = saved.info
    val bank = saved.bank
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var exam by remember { mutableStateOf((store.mockExam(info) ?: MockExam.start(bank.questions, now)).tick(now)) }
    val questions = remember {
        val all = bank.questions.associateBy { it.id }
        exam.ids.map(all::getValue)
    }
    fun save(next: MockExam) {
        exam = next
        store.saveExam(info, next)
    }
    var confirm by remember { mutableStateOf(false) }
    var recorded by remember { mutableStateOf(false) }
    val written = remember { questions.filter { it.type in listOf("short", "essay", "open") } }
    val pending = exam.submitted && written.any { exam.answers[it.id]?.rating == null }
    LaunchedEffect(Unit) {
        save(exam)
        while (!exam.submitted) {
            now = System.currentTimeMillis()
            val next = exam.tick(now)
            if (next.submitted) {
                save(next)
                break
            }
            delay(minOf(1000L, exam.remaining(now)))
        }
    }
    fun leave() {
        if (recorded) store.saveExam(info, null)
        close()
    }
    val seconds = (exam.remaining(now) + 999) / 1000
    val title = when {
        !exam.submitted -> "${info.courseName}模拟考"
        pending -> "已交卷 · 主观题自评"
        else -> "模拟考成绩单"
    }
    CourseBankPage(title, ::leave, actions = {
        if (!exam.submitted) Text(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
            color = if (seconds < 300) AppColors.Danger else AppColors.TextPrimary)
    }) {
        when {
            !exam.submitted -> ExamPaper(bank, questions, exam, { id, answer ->
                save(exam.answer(id, answer, System.currentTimeMillis()))
            }, { confirm = true })
            pending -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text("对照参考答案自评，会了 1 分，模糊 0.5 分，不会 0 分。评完自动出成绩。") }
                items(written, key = { it.id }) { q ->
                    val answer = exam.answers[q.id]
                    CourseBankCard {
                        visibleMaterial(bank, q)?.let { QuizPrompt(it.content) }
                        QuizPrompt(q.prompt, style = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold))
                        ReciteFigure(q.materialId)
                        Text("我的答案  ${answer?.text?.ifBlank { "未答" } ?: "未答"}")
                        AnswerReference(q)
                        RatingButtons(true, answer?.rating) { save(exam.rate(q.id, it)) }
                    }
                }
            }
            else -> ExamReport(store, info, questions, exam, recorded, {
                recorded = true
                changed()
            }, ::leave)
        }
        if (confirm && !exam.submitted) AlertDialog(onDismissRequest = { confirm = false },
            title = { Text("确认交卷？") },
            text = { Text("已答 ${exam.answers.size}/${questions.size} 题，交卷后不能再修改答案。") },
            confirmButton = { TextButton(onClick = { save(exam.submit()) }) { Text("交卷") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("继续作答") } })
    }
}

@Composable
private fun ColumnScope.ExamPaper(bank: CourseBank, questions: List<CourseQuestion>, exam: MockExam,
                                  update: (String, ExamAnswer) -> Unit, submit: () -> Unit) {
    val scope = rememberCoroutineScope()
    val initial = remember { questions.indexOfFirst { it.id !in exam.answers }.takeIf { it >= 0 } ?: questions.lastIndex }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    var active by remember { mutableIntStateOf(initial) }
    // 作答题仍在屏幕上时保持关联；滚出屏幕后取最靠近视口中心的题。
    val current by remember {
        derivedStateOf {
            val layout = list.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            val visible = layout.visibleItemsInfo
            if (visible.any { it.index == active }) active
            else visible.minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - center) }?.index ?: active
        }
    }
    val material = remember(current) { visibleMaterial(bank, questions[current]) }
    var sheet by remember { mutableStateOf(false) }
    material?.let { source ->
        var expanded by remember(source.id) { mutableStateOf(true) }
        CourseBankCard(Modifier.clickable { expanded = !expanded }) {
            Text(if (expanded) "材料  ▴" else "展开材料  ▾", color = AppColors.AccentInk)
            if (expanded) QuizPrompt(source.content, Modifier.heightIn(max = 132.dp).verticalScroll(rememberScrollState()))
        }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(questions, key = { _, q -> q.id }) { i, q ->
            val input = exam.answers[q.id] ?: ExamAnswer(blanks = List(q.blanks.size) { "" })
            CourseBankCard(Modifier.clickable { active = i }) {
                Text("${i + 1} · ${courseKinds[q.kind]}题", color = AppColors.TextSecondary)
                QuizPrompt(q.prompt, style = LocalTextStyle.current.copy(fontWeight = FontWeight.Medium))
                ReciteFigure(q.materialId)
                when (q.type) {
                    "single", "multi", "judge" -> {
                        q.choiceRows().forEach { (index, option) ->
                            val checked = index in input.selected
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                active = i
                                val choices = if (q.type != "multi") setOf(index)
                                    else if (checked) input.selected - index else input.selected + index
                                update(q.id, input.copy(selected = choices))
                            }, verticalAlignment = Alignment.CenterVertically) {
                                if (q.type == "multi") Checkbox(checked, onCheckedChange = null)
                                else RadioButton(checked, onClick = null)
                                Text(option, Modifier.padding(start = 10.dp))
                            }
                        }
                    }
                    "blank" -> input.blanks.forEachIndexed { index, text ->
                        AppTextField(text, { value ->
                            active = i
                            update(q.id, input.copy(blanks = input.blanks.toMutableList().apply { this[index] = value }))
                        }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) active = i }, label = { Text("第 ${index + 1} 空") })
                    }
                    else -> AppTextField(input.text, {
                        active = i
                        update(q.id, input.copy(text = it))
                    }, Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) active = i },
                        minLines = 3, label = { Text("写下你的答案") })
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalButton(onClick = { sheet = true }, modifier = Modifier.weight(1f)) {
            Text("答题卡 ${exam.answers.size}/${questions.size}")
        }
        Button(onClick = submit, modifier = Modifier.weight(1f)) { Text("交卷") }
    }
    if (sheet) AlertDialog(onDismissRequest = { sheet = false }, title = { Text("答题卡") }, text = {
        LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.heightIn(max = 400.dp)) {
            items(questions.size) { index ->
                TextButton(onClick = { sheet = false; active = index; scope.launch { list.scrollToItem(index) } }) {
                    Text("${index + 1}" + if (questions[index].id in exam.answers) "✓" else "")
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { sheet = false }) { Text("返回试卷") } })
}

@Composable
private fun ExamReport(store: CourseBankStore, info: CourseBankInfo, questions: List<CourseQuestion>, exam: MockExam,
                       recorded: Boolean, onRecorded: () -> Unit, leave: () -> Unit) {
    val result = remember(exam) { exam.grade(questions) }
    var retry by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(retry) {
        if (recorded) return@LaunchedEffect
        error = null
        try {
            withContext(Dispatchers.IO) {
                store.practice.recordExam(questions.map { q ->
                    val grade = result.grades.getValue(q.id)
                    QuestionAttempt(exam.attemptIds.getValue(q.id), q.id, "${info.id}:${q.id}", info.id, info.title,
                        mode = "mock", chosen = grade.chosen, correct = grade.correct)
                })
            }
            onRecorded()
        } catch (e: Exception) {
            error = "作答保存失败 · ${e.courseMessage()}"
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            CourseBankCard {
                Text(String.format(Locale.CHINA, "%.1f 分", result.score), style = MaterialTheme.typography.headlineLarge,
                    color = AppColors.AccentInk, fontWeight = FontWeight.Bold)
                result.byType.forEach { (type, stats) ->
                    Text("${courseKinds[type]}   ${stats.correct}/${stats.total}    正确率 ${stats.percent}%")
                }
                error?.let {
                    Text(it, color = AppColors.Danger)
                    TextButton(onClick = { retry++ }) { Text("重试保存") }
                }
                Button(onClick = leave, enabled = recorded) { Text(if (recorded) "返回刷题室" else "等待保存") }
            }
        }
        item { Text("错题 · ${result.wrong.size}", fontWeight = FontWeight.Bold) }
        items(questions.filter { it.id in result.wrong }) { q ->
            CourseBankCard {
                QuizPrompt(q.prompt)
                ReciteFigure(q.materialId)
                q.options.forEachIndexed { i, option -> Text("${if (i < 26) 'A' + i else i + 1}   $option") }
                AnswerReference(q)
            }
        }
    }
}
