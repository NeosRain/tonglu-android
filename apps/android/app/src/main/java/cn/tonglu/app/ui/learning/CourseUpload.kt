package cn.tonglu.app.ui.learning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.ai.AiAccountSettingsDialog
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.noticeForeground
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CourseUpload(store: CourseBankStore, course: String, editing: SavedBank?,
                          close: () -> Unit, published: (String) -> Unit) {
    val key = store.draftKey(course, editing?.info?.id)
    val id = "${store.owner}:$key"
    val jobs by CourseImportJob.states.collectAsState()
    val status = jobs[id]
    val scope = rememberCoroutineScope()
    var draft by remember(key, status?.running, status?.ready) {
        mutableStateOf(if (status?.running == true) null else store.readDraft(key) ?: editing?.let {
            LocalDraft(PublishForm(course, it.info.title, it.info.description.orEmpty(), false), it.bank, it.info.id)
        })
    }
    var publishing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var discard by remember { mutableStateOf(false) }
    val active = draft
    fun saveAndClose() {
        if (publishing) return
        active?.let { store.saveDraft(key, it) }
        close()
    }

    if (active == null) {
        ImportSources(store, course, status, close)
        return
    }
    LaunchedEffect(active, publishing) {
        if (!publishing) {
            delay(350)
            val encoded = withContext(Dispatchers.Default) { store.encodeDraft(active) }
            store.writeDraft(key, encoded)
        }
    }
    CourseBankPage(if (editing == null) "校对题目" else "编辑新版本", ::saveAndClose, actions = {
        TextButton(enabled = !publishing, onClick = { discard = true }) { Text("放弃草稿") }
    }) {
        if (publishing) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = AppColors.Danger, modifier = Modifier.padding(16.dp)) }
        if (!publishing) DraftEditor(active, { draft = it }, ::saveAndClose) {
            publishing = true
            error = null
            scope.launch {
                try {
                    store.publish(key, active)
                    CourseImportJob.clear(id)
                    published(active.form.courseName)
                } catch (e: Exception) {
                    error = e.courseMessage()
                    publishing = false
                }
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("放弃这份本机草稿？") },
        text = { Text("草稿中的修改将无法恢复，已发布的内容不受影响。") },
        confirmButton = { TextButton(onClick = {
            store.discardDraft(key)
            CourseImportJob.clear(id)
            close()
        }) { Text("放弃", color = AppColors.Danger) } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("取消") } })
}

@Composable
private fun ImportSources(store: CourseBankStore, course: String, status: ImportProgress?, close: () -> Unit) {
    val context = LocalContext.current
    val ai = remember { AiAccountStore(context) }
    var config by remember { mutableStateOf(ai.load()) }
    var settings by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val pdf = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) CourseImportJob.start(store, course, config, files = listOf(uri), pdf = true)
    }
    val images = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) CourseImportJob.start(store, course, config, files = uris)
    }
    val csv = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) CourseImportJob.start(store, course, config, files = listOf(uri), csv = true)
    }
    val template = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri)) { "无法创建模板" }
                        .bufferedWriter().use { it.write("\uFEFF${CourseBankCsv.HEADER}\r\n") }
                }
                message = "模板已保存"
            } catch (e: Exception) { message = e.courseMessage() }
        }
    }
    CourseBankPage("上传复习资料", close) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("① 上传    ② 识别    ③ 校对    ④ 发布", color = AppColors.AccentInk)
            if (status?.running == true) {
                CourseBankCard {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(status.message)
                    Text("可以先离开，应用运行时会继续识别。回到本课的上传入口查看草稿。")
                    Button(onClick = close) { Text("后台继续") }
                }
                return@Column
            }
            status?.let { Text(it.message, color = AppColors.Danger) }
            CourseBankCard {
                Text("我的 AI 出题", fontWeight = FontWeight.Bold)
                Text("提取的文字会发送到你配置的模型。Word 请另存为 PDF。")
                TextButton(onClick = { settings = true }) { Text(if (config.ready()) "我的 AI 设置" else "请先配置「我的 AI」") }
                if (config.ready()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { pdf.launch(arrayOf("application/pdf")) }) { Text("选择 PDF") }
                        FilledTonalButton(onClick = { images.launch(arrayOf("image/*")) }) { Text("多选图片") }
                    }
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4, label = { Text("粘贴资料文本") })
                    Button(enabled = text.isNotBlank(), onClick = { CourseImportJob.start(store, course, config, text = text) }) {
                        Text("根据文本出题")
                    }
                }
            }
            CourseBankCard {
                Text("CSV 模板导入 · 无需 AI", fontWeight = FontWeight.Bold)
                Text(CourseBankCsv.HEADER)
                Text("UTF-8 编码。题型可填单选、多选、判断、填空、简答、论述或开放。选项用 | 分隔，多选答案如 AC，判断填对或错。填空用 ____ 标出，答案按空用 | 分隔，备选用中文分号分隔。")
                Row {
                    TextButton(onClick = { template.launch("课程题库模板.csv") }) { Text("下载模板") }
                    Button(onClick = { csv.launch(arrayOf("text/csv", "text/plain", "application/vnd.ms-excel")) }) {
                        Text("导入 CSV")
                    }
                }
                if (message.isNotBlank()) Text(message)
            }
        }
    }
    if (settings) AiAccountSettingsDialog(ai, config, { config = it }, { settings = false })
}

@Composable
private fun ColumnScope.DraftEditor(draft: LocalDraft, update: (LocalDraft) -> Unit, save: () -> Unit, publish: () -> Unit) {
    val bank = draft.bank
    val form = draft.form
    val ids = remember(bank.materials) { bank.materials.map { it.id }.toSet() }
    val rows = remember(bank) { bank.questions.map { DraftQuestion.of(it, ids) } }
    val blockers = remember(draft) { CourseBankPublish.blockers(rows, form, bank.materials) }
    var reviewIds by remember { mutableStateOf<Set<String>?>(null) }
    fun formChange(value: PublishForm) = update(draft.copy(form = value))
    fun change(index: Int, value: CourseQuestion?) {
        val questions = bank.questions.toMutableList()
        if (value == null) questions.removeAt(index) else questions[index] = value
        update(draft.copy(bank = bank.copy(questions = questions)))
    }
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            CourseBankCard {
                draft.notices.forEach { Text(it, color = AppColors.Danger) }
                Field("课程名", form.courseName) { formChange(form.copy(courseName = it)) }
                Field("题库标题", form.title) { formChange(form.copy(title = it)) }
                Field("简介", form.description) { formChange(form.copy(description = it)) }
                Text("${rows.size} 题 · ${bank.materials.size} 份材料")
                // 进入筛选时固定题号，避免补上答案的第一个字就把正在输入的题移走。
                FilterChip(reviewIds != null, {
                    reviewIds = if (reviewIds != null) null else rows.filter { it.pending }.map { it.question.id }.toSet()
                }, label = { Text("待确认 · ${rows.count { it.pending }}") })
            }
        }
        items(bank.materials.size) { i ->
            val material = bank.materials[i]
            CourseBankCard {
                Field("材料 ${material.id}", material.content) { text ->
                    val list = bank.materials.toMutableList()
                    list[i] = material.copy(content = text)
                    update(draft.copy(bank = bank.copy(materials = list)))
                }
            }
        }
        items(rows.indices.filter { reviewIds?.contains(rows[it].question.id) != false }, key = { rows[it].question.id }) { i ->
            QuestionEditor(i, rows[i], { change(i, it) }, { change(i, null) })
        }
        item {
            Row(Modifier.fillMaxWidth().clickable { formChange(form.copy(copyrightAgreed = !form.copyrightAgreed)) },
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(form.copyrightAgreed, { formChange(form.copy(copyrightAgreed = it)) })
                Text("我确认有权分享这些内容，侵权内容会被下架")
            }
        }
    }
    blockers.firstOrNull()?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = AppColors.Danger) }
    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(onClick = save) { Text("存草稿") }
        Button(enabled = blockers.isEmpty(), onClick = publish) { Text(if (draft.editingId == null) "发布题库" else "发布新版本") }
    }
}

@Composable
private fun Field(label: String, text: String, onChange: (String) -> Unit) {
    OutlinedTextField(text, onChange, Modifier.fillMaxWidth(), label = { Text(label) })
}

@Composable
private fun QuestionEditor(index: Int, row: DraftQuestion, update: (CourseQuestion) -> Unit, delete: () -> Unit) {
    val q = row.question
    var expanded by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val warning = noticeForeground(Color(0xFF8A5A00))
    val shape = RoundedCornerShape(16.dp)
    CourseBankCard(if (row.pending) Modifier.border(1.dp, warning, shape) else Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("第 ${index + 1} 题 · ${courseTypes[q.type] ?: "未知"}", Modifier.weight(1f))
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "修改") }
            TextButton(onClick = delete) { Text("删除", color = AppColors.Danger) }
        }
        if (row.pending) Text("待确认 · ${row.problems.joinToString("，")}", color = warning)
        if (!expanded) {
            Text(q.prompt)
            if (q.options.isNotEmpty()) Text(q.options.joinToString(" | "), color = AppColors.TextSecondary)
            Text("答案  ${q.answerText().ifBlank { q.points.joinToString("、") }}")
        } else {
            Box {
                TextButton(onClick = { menu = true }) { Text("${courseTypes[q.type] ?: "选择题型"} ▾") }
                DropdownMenu(menu, { menu = false }) {
                    courseTypes.forEach { entry ->
                        DropdownMenuItem(text = { Text(entry.value) }, onClick = {
                            menu = false
                            update(q.copy(type = entry.key))
                        })
                    }
                }
            }
            Field("题干", q.prompt) { update(q.copy(prompt = it)) }
            if (q.materialId != null) TextButton(onClick = { update(q.copy(materialId = null)) }) { Text("解除材料关联 · ${q.materialId}") }
            when (q.type) {
                "single", "multi" -> {
                    Text("勾选正确答案")
                    q.options.forEachIndexed { i, option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i in q.choices, { checked ->
                                val valid = q.choices.filter { it in q.options.indices && it != i }.distinct()
                                update(q.copy(choices = when {
                                    !checked -> valid
                                    q.type == "single" -> listOf(i)
                                    else -> valid + i
                                }))
                            })
                            OutlinedTextField(option, { text ->
                                update(q.copy(options = q.options.toMutableList().apply { this[i] = text }))
                            }, Modifier.weight(1f))
                            TextButton(onClick = {
                                update(q.copy(options = q.options.toMutableList().apply { removeAt(i) },
                                    choices = q.choices.filter { it != i }.map { if (it > i) it - 1 else it }))
                            }) { Text("移除") }
                        }
                    }
                    TextButton(onClick = { update(q.copy(options = q.options + "")) }) { Text("＋ 添加选项") }
                }
                "judge" -> Row {
                    listOf(true, false).forEach { value ->
                        FilterChip(q.judge == value, { update(q.copy(judge = value)) }, label = { Text(if (value) "对" else "错") })
                    }
                }
                "blank" -> {
                    q.blanks.forEachIndexed { index, group ->
                        Field("第 ${index + 1} 空，每行一个备选", group.joinToString("\n")) { text ->
                            update(q.copy(blanks = q.blanks.toMutableList().apply { this[index] = text.lines() }))
                        }
                        TextButton(onClick = {
                            update(q.copy(blanks = q.blanks.toMutableList().apply { removeAt(index) }))
                        }) { Text("移除第 ${index + 1} 空") }
                    }
                    TextButton(onClick = { update(q.copy(blanks = q.blanks + listOf(listOf("")))) }) { Text("＋ 添加一空") }
                }
                else -> {
                    Field("参考答案", q.reference.orEmpty()) { update(q.copy(reference = it)) }
                    Field("得分点，每行一个", q.points.joinToString("\n")) {
                        update(q.copy(points = if (it.isEmpty()) emptyList() else it.lines()))
                    }
                }
            }
            Field("解析", q.explanation.orEmpty()) { update(q.copy(explanation = it.ifEmpty { null })) }
            Field("章节，用 | 分隔", q.tags.joinToString("|")) { update(q.copy(tags = if (it.isEmpty()) emptyList() else it.split('|'))) }
        }
    }
}
