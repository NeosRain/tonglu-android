package cn.tonglu.app.ui.learning

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** editing 为空：导入题库（选文件 → 我的 AI 转题 → 本机题库）；否则编辑已发布题库的新版本。 */
@Composable
internal fun CourseUpload(store: CourseBankStore, course: String, editing: SavedBank?,
                          close: () -> Unit, published: (String) -> Unit) {
    if (editing == null) CourseImport(store, close, published)
    else CourseDraftPage(store, course, editing, close, published)
}

@Composable
private fun CourseDraftPage(store: CourseBankStore, course: String, editing: SavedBank?,
                            close: () -> Unit, published: (String) -> Unit) {
    val key = store.draftKey(course, editing?.info?.id)
    val scope = rememberCoroutineScope()
    var draft by remember(key) {
        mutableStateOf(store.readDraft(key) ?: editing?.let {
            LocalDraft(PublishForm(course, it.info.title, it.info.description.orEmpty(), false), it.bank, it.info.id)
        })
    }
    var publishing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var discard by remember { mutableStateOf(false) }
    val active = draft
    fun saveAndClose() {
        if (publishing) return
        active?.let { store.saveDraft(key, it); store.syncLocal(it) }
        close()
    }

    if (active == null) {
        LaunchedEffect(Unit) { close() }
        return
    }
    LaunchedEffect(active, publishing) {
        if (!publishing) {
            delay(350)
            val encoded = withContext(Dispatchers.Default) { store.encodeDraft(active) }
            store.writeDraft(key, encoded)
            withContext(Dispatchers.IO) { store.syncLocal(active) }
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
                    published(active.form.courseName)
                } catch (e: Exception) {
                    error = e.courseMessage()
                    publishing = false
                }
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("放弃这份本机草稿？") },
        text = { Text("草稿中的修改将无法恢复，本机题库和已发布的内容不受影响。") },
        confirmButton = { TextButton(onClick = {
            store.discardDraft(key)
            close()
        }) { Text("放弃", color = AppColors.Danger) } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("取消") } })
}

/** 导入页顶部：没配我的 AI 只能去配置；配好了只有一个「选择文件」。 */
@Composable
internal fun ImportPicker(ready: Boolean, running: Boolean, pick: () -> Unit, configure: () -> Unit) {
    CourseBankCard {
        Text("把题目文件交给「我的 AI」，转成题库，转完马上能刷。", fontWeight = FontWeight.Bold)
        Text("支持 Word(.docx)、TXT、Markdown，以及 zip / 7z 压缩包：压缩包里一个文件夹算一门课。" +
            "本 App 导出的 Excel 直接读，不经过 AI。文字会发送到你配置的模型，费用由你的账号承担。",
            color = AppColors.TextSecondary)
        if (!ready) Button(onClick = configure, Modifier.fillMaxWidth()) { Text("请先配置我的 AI") }
        else {
            Button(enabled = !running, onClick = pick, modifier = Modifier.fillMaxWidth()) { Text("选择文件") }
            TextButton(onClick = configure) { Text("我的 AI 设置") }
        }
    }
}

/** 一门课在导入结果里能不能一键发布：转完、没有待确认题、草稿还在。 */
internal fun publishableCourses(rows: List<CourseImportRow>) = rows.filter { it.ready && it.pending == 0 && !it.published }

@Composable
internal fun CourseImport(store: CourseBankStore, close: () -> Unit, published: (String) -> Unit) {
    val context = LocalContext.current
    val ai = remember { AiAccountStore(context) }
    var config by remember { mutableStateOf(ai.load()) }
    var settings by remember { mutableStateOf(false) }
    val jobs by CourseImportJob.states.collectAsState()
    val batch = jobs[store.owner]
    var proofing by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf<String?>(null) }
    var agreed by remember { mutableStateOf(false) }
    var publishing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) CourseImportJob.start(store, config, uris)
    }
    val export = rememberLauncherForActivityResult(CreateDocument(
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        val name = exporting
        exporting = null
        if (uri != null && name != null) scope.launch {
            message = try {
                withContext(Dispatchers.IO) {
                    val bank = store.readDraft(store.draftKey(name, null))?.bank ?: error("找不到这门课的题目")
                    checkNotNull(context.contentResolver.openOutputStream(uri)) { "无法创建文件" }
                        .use { CourseBankExcel.write(bank, it) }
                }
                "已导出「$name」"
            } catch (e: Exception) { e.courseMessage() }
        }
    }
    val rows = batch?.rows.orEmpty()
    val ready = publishableCourses(rows)
    CourseBankPage("导入题库", close) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ImportPicker(config.ready(), batch?.running == true, { pick.launch(arrayOf("*/*")) }) { settings = true }
            if (batch?.running == true) LinearProgressIndicator(Modifier.fillMaxWidth())
            batch?.notices?.forEach { Text(it, color = AppColors.TextSecondary) }
            message?.let { Text(it, color = AppColors.AccentInk) }
            rows.forEach { row ->
                CourseBankCard {
                    val editable = row.ready && !row.published && batch?.running == false && !publishing
                    Text(row.course, Modifier.clickable(enabled = editable, onClickLabel = "修改课程名") {
                        renaming = row.course
                    }, fontWeight = FontWeight.Bold)
                    Text(row.message, color = if (row.failed) AppColors.Danger else AppColors.TextSecondary)
                    if (row.ready && !row.published) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { proofing = row.course }) {
                            Text(if (row.pending > 0) "改完 ${row.pending} 题后可发布" else "校对")
                        }
                        TextButton(onClick = { exporting = row.course; export.launch("${row.course}.xlsx") }) { Text("导出 Excel") }
                    }
                }
            }
            if (batch != null && !batch.running && rows.any { it.ready }) CourseBankCard {
                Text("给同学刷", fontWeight = FontWeight.Bold)
                Text("发布后同校同学可以看到。有待确认题的课要先改完。", color = AppColors.TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(agreed, { agreed = it })
                    Text("我有权在本校分享这些题", Modifier.clickable { agreed = !agreed })
                }
                Button(enabled = agreed && ready.isNotEmpty() && !publishing, onClick = {
                    publishing = true
                    scope.launch {
                        val done = mutableListOf<String>()
                        val failed = mutableListOf<String>()
                        for (row in ready) {
                            val key = store.draftKey(row.course, null)
                            val draft = store.readDraft(key)
                            if (draft == null) { failed += row.course; continue }
                            try {
                                store.publish(key, draft.copy(form = PublishForm(row.course,
                                    draft.form.title.ifBlank { row.course }, draft.form.description, true)))
                                done += row.course
                            } catch (e: Exception) { failed += "${row.course}（${e.courseMessage()}）" }
                        }
                        message = listOfNotNull(
                            done.takeIf { it.isNotEmpty() }?.let { "已提交：${it.joinToString("、")}，审核通过后同学可见" },
                            failed.takeIf { it.isNotEmpty() }?.let { "未发布：${it.joinToString("、")}" },
                        ).joinToString("\n")
                        CourseImportJob.states.value[store.owner]?.let { b ->
                            CourseImportJob.states.value = CourseImportJob.states.value + (store.owner to b.copy(rows = b.rows.map {
                                if (it.course in done) it.copy(published = true, message = "${it.count} 题 · 已提交，审核中") else it
                            }))
                        }
                        publishing = false
                        done.lastOrNull()?.let { if (failed.isEmpty() && done.size == ready.size) published(it) }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("全部发布（${ready.size} 门）") }
            }
        }
    }
    renaming?.let { original ->
        var name by remember(original) { mutableStateOf(original) }
        var saving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(onDismissRequest = { if (!saving) renaming = null },
            title = { Text("修改课程名") },
            text = {
                Column {
                    Field("课程名", name) { name = it }
                    error?.let { Text(it, color = AppColors.Danger) }
                }
            },
            confirmButton = {
                TextButton(enabled = !saving && name.isNotBlank(), onClick = {
                    val course = name.trim()
                    saving = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { store.renameLocal(original, course) }
                            CourseImportJob.states.update { states ->
                                val current = states[store.owner] ?: return@update states
                                states + (store.owner to current.copy(rows = current.rows.map {
                                    if (it.course == original) it.copy(course = course) else it
                                }))
                            }
                            renaming = null
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.courseMessage()
                            saving = false
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { renaming = null }) { Text("取消") } })
    }
    proofing?.let { name ->
        CourseDraftPage(store, name, null, close = {
            proofing = null
            store.readDraft(store.draftKey(name, null))?.let { draft ->
                val ids = draft.bank.materials.map { it.id }.toSet()
                val pending = draft.bank.questions.count { DraftQuestion.of(it, ids).pending }
                CourseImportJob.states.value[store.owner]?.let { b ->
                    CourseImportJob.states.value = CourseImportJob.states.value + (store.owner to b.copy(rows = b.rows.map {
                        if (it.course == name) it.copy(count = draft.bank.questions.size, pending = pending,
                            message = "${draft.bank.questions.size} 题 · " + if (pending > 0) "$pending 题待确认" else "可发布") else it
                    }))
                }
            }
        }, published = { proofing = null; published(it) })
    }
    if (settings) AiAccountSettingsDialog(ai, config, { config = it }, { settings = false })
}

@Composable
private fun ColumnScope.DraftEditor(draft: LocalDraft, update: (LocalDraft) -> Unit, save: () -> Unit, publish: () -> Unit) {
    val bank = draft.bank
    val form = draft.form
    val ids = remember(bank.materials) { bank.materials.map { it.id }.toSet() }
    val rows = remember(bank) { bank.questions.map { DraftQuestion.of(it, ids) } }
    val blockers = remember(draft) { CourseBankPublish.blockers(rows, form, bank.materials, bank.concepts) }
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
