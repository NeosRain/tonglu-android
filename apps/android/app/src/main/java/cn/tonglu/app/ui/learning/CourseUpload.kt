package cn.tonglu.app.ui.learning

import cn.tonglu.app.ui.components.AppTextField
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.ai.AiAccountSettingsDialog
import cn.tonglu.app.ui.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** editing 为空：导入题库（选文件 → 我的 AI 转题 → 本机题库）；否则编辑已发布题库的新版本。 */
@Composable
internal fun CourseUpload(store: CourseBankStore, course: String, editing: SavedBank?,
                          close: () -> Unit, onPracticeChanged: () -> Unit = {}, published: (String) -> Unit) {
    if (editing == null) CourseImport(store, close, onPracticeChanged, published)
    else CourseDraftPage(store, course, editing, close, published = published)
}

@Composable
internal fun CourseDraftPage(store: CourseBankStore, course: String, editing: SavedBank?,
                            close: () -> Unit, focus: String? = null, published: (String) -> Unit) {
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
        if (!publishing) DraftEditor(active, { draft = it }, ::saveAndClose, focus) {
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
        Text("选择文件导入", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
internal fun CourseImport(store: CourseBankStore, close: () -> Unit, onPracticeChanged: () -> Unit, published: (String) -> Unit) {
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
                            val ids = draft.bank.materials.map { it.id }.toSet()
                            val pending = draft.bank.questions.count { DraftQuestion.of(it, ids).pending || it.id in draft.doubts }
                            if (pending > 0) { failed += "${row.course}（还有 $pending 题待确认）"; continue }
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
            // 课表推荐在最前，文件导入排在它后面、课程搜索前面。
            CourseBankEntry(store.owner, store.api,
                if (store.owner == SessionStore.LOCAL_OWNER) null else store.bearer, {
                    ImportPicker(config.ready(), batch?.running == true, { pick.launch(arrayOf("*/*")) }) { settings = true }
                }, onPracticeChanged = onPracticeChanged)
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
                val pending = draft.bank.questions.count { DraftQuestion.of(it, ids).pending || it.id in draft.doubts }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnScope.DraftEditor(draft: LocalDraft, update: (LocalDraft) -> Unit, save: () -> Unit,
                                    focus: String?, publish: () -> Unit) {
    val bank = draft.bank
    val form = draft.form
    val ids = remember(bank.materials) { bank.materials.map { it.id }.toSet() }
    val rows = remember(bank) { bank.questions.map { DraftQuestion.of(it, ids) } }
    val blockers = remember(draft) { CourseBankPublish.blockers(rows, form, bank.materials, bank.concepts, draft.doubts) }
    // 从刷题页「改这道题」进来时直接看全部，停在那一题上。
    val target = remember { focus?.let { id -> rows.indexOfFirst { it.question.id == id } }?.takeIf { it >= 0 } }
    var review by remember {
        mutableStateOf(ReviewFilter.of(rows, draft.doubts).let { if (target == null) it else it.copy(pendingOnly = false) })
    }
    var undo by remember { mutableStateOf<SourceSwap?>(null) }
    var rename by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val pending = review.pending.size
    val invalid = rows.count { it.pending }
    val listState = rememberLazyListState(if (target == null) 0 else target + 1)
    val swaps = remember(draft) { SourceSwap.available(draft) }
    val visible = remember(rows, review) { review.indices(rows) }
    fun formChange(value: PublishForm) = update(draft.copy(form = value))
    fun confirm(id: String) {
        review = review.confirm(id)
        if (id in draft.doubts) update(draft.copy(doubts = draft.doubts - id))
    }
    /** 换成原文就算确认；答案还缺别的内容时仍留在待确认里。 */
    fun useSource(ids: Set<String>) {
        val swap = SourceSwap.of(draft, ids)
        val next = swap.apply(draft)
        val broken = next.bank.questions.filter { it.id in ids }.map { DraftQuestion.of(it, bank.materials.map { m -> m.id }.toSet()) }
            .filter { it.pending }.map { it.question.id }.toSet()
        (ids - broken).forEach { review = review.confirm(it) }
        undo = swap
        update(next)
    }
    fun change(index: Int, value: CourseQuestion?) {
        val questions = bank.questions.toMutableList()
        if (value == null) {
            val removed = questions.removeAt(index).id
            review = review.confirm(removed)
            update(draft.copy(bank = bank.copy(questions = questions), doubts = draft.doubts - removed))
        } else {
            questions[index] = value
            review = review.edited(DraftQuestion.of(value, ids))
            update(draft.copy(bank = bank.copy(questions = questions)))
        }
    }

    LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            CourseBankCard(Modifier.clickable { rename = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f)) {
                        Text(form.courseName.ifBlank { "课程名" }, Modifier.weight(1f, fill = false),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(" · ${rows.size} 题")
                    }
                    Text("改名称 ›", color = AppColors.AccentInk)
                }
            }
            draft.notices.forEach { notice ->
                val target = noticeTarget(notice, rows)
                val plain = notice.startsWith("原文重复的 ") || (notice.startsWith("有 ") && "读不出来" in notice)
                if (target != null) Text("$notice，去补 ›", Modifier.fillMaxWidth().clickable {
                    review = review.copy(pendingOnly = false, type = null)
                    listState.requestScrollToItem(1 + target)
                }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 4.dp), color = AppColors.Danger)
                else if (lostHead(notice) == null) Text(notice, color = if (plain) AppColors.TextSecondary else AppColors.Danger)
            }
            val color = if (pending == 0 && invalid == 0) AppColors.AccentInk else AppColors.Warning
            val message = when {
                pending > 0 -> "$pending 题待确认：没把握或和原文对不上的题。逐题看一眼，对就点「没问题」，不对点「修改」。"
                invalid > 0 -> "已核对，仍有 $invalid 题需要补全。请按题目提示修改后发布。"
                else -> "全部确认完，可以发布"
            }
            Text(message, Modifier.fillMaxWidth().padding(top = 10.dp)
                .background(color.copy(alpha = .14f), RoundedCornerShape(16.dp)).padding(14.dp, 12.dp),
                color = color, fontSize = 13.sp, lineHeight = 20.sp)
            val done = undo
            if (done != null) TextButton(onClick = {
                undo = null
                val next = done.revert(draft)
                review = review.copy(pending = review.pending + done.before.keys, pendingOnly = true)
                update(next)
            }) { Text("已换成原文 ${done.before.size} 题 · 撤销", color = AppColors.AccentInk) }
            else if (swaps.size > 1) FilledTonalButton(onClick = { useSource(swaps) }, Modifier.fillMaxWidth()) {
                Text("${swaps.size} 题全部用原文")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuizFilterPill("待确认 $pending", review.pendingOnly) { review = review.copy(pendingOnly = true) }
                QuizFilterPill("全部 ${rows.size}", !review.pendingOnly) { review = review.copy(pendingOnly = false) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { picking = true }) { Text("题目列表 ›", color = AppColors.AccentInk) }
            }
            val types = remember(rows, review) { review.typeCounts(rows) }
            if (types.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuizFilterPill("全部题型", review.type == null) { review = review.copy(type = null) }
                types.forEach { (type, count) ->
                    QuizFilterPill("${courseKinds[type]} $count", review.type == type) { review = review.copy(type = type) }
                }
            }
            if (visible.isEmpty()) Text("这里没有题目，换个题型或点「全部」看看", Modifier.padding(16.dp), color = AppColors.TextSecondary)
        }
        items(visible, key = { rows[it].question.id }) { i ->
            val row = rows[i]
            val material = bank.materials.find { it.id == row.question.materialId }
            QuestionEditor(i, row, material, row.question.id in review.pending, draft.doubts[row.question.id],
                confirm = { confirm(row.question.id) },
                useSource = if (row.question.id in swaps) ({ useSource(setOf(row.question.id)) }) else null,
                open = row.question.id == focus,
                update = { change(i, it) }, delete = { change(i, null) },
                editMaterial = { edited ->
                    val materials = bank.materials.map { if (it.id == edited.id) edited else it }
                    update(draft.copy(bank = bank.copy(materials = materials)))
                })
        }
    }
    Surface(color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(form.copyrightAgreed, { formChange(form.copy(copyrightAgreed = it)) })
                Text("我确认有权分享这些内容，侵权内容会被下架",
                    Modifier.weight(1f).clickable { formChange(form.copy(copyrightAgreed = !form.copyrightAgreed)) },
                    fontSize = 12.sp, lineHeight = 16.sp)
                TextButton(onClick = save) { Text("存草稿") }
            }
            if (invalid > 0) {
                Text("有 $invalid 题需要补全，点此修改 ›", Modifier.clickable {
                    review = review.copy(pendingOnly = false, type = null)
                    listState.requestScrollToItem(1 + rows.indexOfFirst { it.pending })
                }.padding(vertical = 4.dp), color = AppColors.Danger, fontSize = 12.sp)
            } else blockers.firstOrNull()?.let { Text(it, color = AppColors.Danger, fontSize = 12.sp) }
            Button(enabled = review.canPublish(blockers), onClick = publish, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
                Text(review.publishLabel(if (draft.editingId == null) "发布题库" else "发布新版本"))
            }
        }
    }
    if (picking) ModalBottomSheet(onDismissRequest = { picking = false }, containerColor = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text("选一题查看", Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontWeight = FontWeight.Bold)
        LazyColumn(Modifier.fillMaxHeight(.8f)) {
            itemsIndexed(visible) { position, i ->
                Row(Modifier.fillMaxWidth().clickable {
                    picking = false
                    listState.requestScrollToItem(1 + position)
                }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${i + 1}", Modifier.widthIn(min = 30.dp), color = AppColors.TextSecondary, fontSize = 13.sp)
                    Text(courseKinds[rows[i].question.kind] ?: "未知", color = AppColors.TextSecondary, fontSize = 12.sp)
                    Text(rows[i].question.prompt, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                }
                HorizontalDivider(color = AppColors.Divider)
            }
        }
    }
    if (rename) ModalBottomSheet(onDismissRequest = { rename = false }, containerColor = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("基本信息", fontWeight = FontWeight.Bold)
            Field("课程名", form.courseName) { formChange(form.copy(courseName = it)) }
            Field("题库标题", form.title) { formChange(form.copy(title = it)) }
            Field("简介", form.description) { formChange(form.copy(description = it)) }
            Button(onClick = { rename = false }, Modifier.fillMaxWidth()) { Text("完成") }
        }
    }
}

@Composable
private fun Field(label: String, text: String, onChange: (String) -> Unit) {
    AppTextField(text, onChange, Modifier.fillMaxWidth(), label = { Text(label) })
}

@Composable
private fun QuestionEditor(index: Int, row: DraftQuestion, material: CourseMaterial?, pending: Boolean, doubt: Doubt?,
                           confirm: () -> Unit, useSource: (() -> Unit)?, open: Boolean,
                           update: (CourseQuestion) -> Unit, delete: () -> Unit,
                           editMaterial: (CourseMaterial) -> Unit) {
    val q = row.question
    var expanded by remember { mutableStateOf(open) }
    var showMaterial by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    CourseBankCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("第 ${index + 1} 题 · ${courseKinds[q.kind] ?: "未知"}", Modifier.weight(1f),
                color = AppColors.TextSecondary, fontSize = 13.sp)
            if (pending) Text("待确认", color = AppColors.Warning, fontSize = 12.sp)
        }
        if (row.pending) Text(row.problems.joinToString("，"), color = AppColors.Warning, fontSize = 13.sp)
        doubt?.let { Text(it.reason, color = AppColors.Warning, fontSize = 13.sp) }
        if (!expanded) {
            Text(q.prompt)
            q.options.forEachIndexed { i, option ->
                Text("${if (i < 26) 'A' + i else i + 1}  $option", color = AppColors.TextSecondary, fontSize = 13.sp)
            }
            Text("答案  ${q.answerText().ifBlank { q.points.joinToString("、") }}", color = AppColors.AccentInk)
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
                            AppTextField(option, { text ->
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
        if (material != null || doubt != null) {
            TextButton(onClick = { showMaterial = !showMaterial }) {
                Text(if (showMaterial) "对照原文 ▾" else "对照原文 ▸", color = AppColors.AccentInk)
            }
            if (showMaterial) {
                doubt?.let { Text(it.replacement ?: it.excerpt, color = AppColors.TextSecondary) }
                if (material != null) {
                    if (expanded) Field("材料 ${material.id}", material.content) { editMaterial(material.copy(content = it)) }
                    else Text(material.content, color = AppColors.TextSecondary)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { expanded = false; confirm() }, enabled = pending, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
                Text(if (pending) "没问题" else "已确认")
            }
            if (pending && useSource != null) FilledTonalButton(onClick = { expanded = false; useSource() },
                modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("用原文") }
            FilledTonalButton(onClick = {
                if (expanded && !row.pending) confirm()
                expanded = !expanded
            }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(if (expanded) "完成" else "修改")
            }
            TextButton(onClick = delete, colors = ButtonDefaults.textButtonColors(
                containerColor = AppColors.Danger.copy(alpha = .16f), contentColor = AppColors.Danger)) { Text("删") }
        }
    }
}
