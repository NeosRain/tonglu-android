package cn.tonglu.app.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.ai.*
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ai.AiAccountSettingsDialog
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.glass.appSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ReciteScreen(store: CourseBankStore, saved: SavedBank, changed: () -> Unit, close: () -> Unit) {
    val id = saved.info.id
    val scope = rememberCoroutineScope()
    var extra by remember { mutableStateOf<List<CourseConcept>?>(null) }
    var ratings by remember { mutableStateOf(emptyMap<String, SelfRating>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(store, id) {
        ratings = withContext(Dispatchers.IO) {
            // attempts 按时间倒序，保留每道题最近一次背诵，不能让练习和模拟考覆盖自评。
            store.practice.attempts().asSequence()
                .filter { it.mode == "flashcard" && it.materialId == id && it.questionKey == "$id:${it.questionId}" }
                .distinctBy { it.questionKey }
                .associate { row -> row.questionId to SelfRating.entries.first { it.chosen == row.chosen } }
        }
        try {
            extra = withContext(Dispatchers.IO) { store.extracted(id) }
        } catch (e: Exception) {
            error = "读取本机概念失败 · ${e.courseMessage()}"
            extra = emptyList()
        }
    }
    if (extra == null) {
        CourseBankPage("背诵", close) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        return
    }
    val groups = remember(saved, extra) { Recite.items(saved.bank, extra.orEmpty()) }
    var selected by rememberSaveable { mutableStateOf<ReciteKind?>(null) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var onlyMissed by rememberSaveable { mutableStateOf(false) }
    var previous by rememberSaveable { mutableStateOf(hashSetOf<String>()) }
    var opened by rememberSaveable { mutableStateOf(hashMapOf<String, Int>()) }
    val lists = rememberSaveableStateHolder()
    fun toggle() {
        testing = !testing
        previous = if (testing) HashSet(Recite.missed(ratings)) else hashSetOf()
        onlyMissed = false
        opened = hashMapOf()
        groups.keys.forEach { lists.removeState(it.name) }
    }
    fun rate(item: ReciteItem, rating: SelfRating) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    store.practice.record(item.id, id, saved.info.title, rating.chosen,
                        rating == SelfRating.KNOWN, "$id:${item.id}", mode = "flashcard")
                }
                ratings = ratings + (item.id to rating)
                opened = HashMap(opened).apply { remove(item.id) }
                error = null
                changed()
            } catch (e: Exception) {
                error = "作答保存失败 · ${e.courseMessage()}"
            } finally {
                busy = false
            }
        }
    }
    CourseBankPage("背诵 · ${saved.info.title}", { if (!busy) close() }, actions = {
        if (groups.isNotEmpty()) TextButton(onClick = ::toggle, enabled = !busy) {
            Text(if (testing) "显示答案" else "遮住答案", color = AppColors.AccentInk)
        }
    }) {
        error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = AppColors.Danger) }
        val kind = selected?.takeIf { it in groups } ?: groups.keys.firstOrNull()
        if (kind == null) {
            ExtractConcepts(store, saved, busy, setBusy = { busy = it }, savedConcepts = { extra = it })
            return@CourseBankPage
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().appSurface(AppSurfaceCapsule).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                groups.forEach { (type, rows) ->
                    val active = kind == type
                    Text("${type.title} ${rows.size}", Modifier.weight(1f)
                        .then(if (active) Modifier.background(AppColors.Accent, AppSurfaceCapsule) else Modifier)
                        .clickable { selected = type }.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = if (active) AppColors.OnAccent else AppColors.TextPrimary)
                }
            }
            val rows = groups.getValue(kind)
            lists.SaveableStateProvider(kind.name) {
                var chapter by rememberSaveable { mutableStateOf<String?>(null) }
                val chapters = remember(rows) { rows.map { it.chapter }.distinct() }
                val filtered = remember(rows, chapter) { rows.filter { chapter == null || it.chapter == chapter } }
                val list = rememberLazyListState()
                if (chapters.size > 1) ChapterPicker(chapters, chapter) {
                    chapter = it
                    scope.launch { list.scrollToItem(0) }
                }
                if (testing) ReciteStats(filtered, ratings, onlyMissed) {
                    onlyMissed = !onlyMissed
                    scope.launch { list.scrollToItem(0) }
                }
                val sections = remember(filtered, previous, ratings, onlyMissed) {
                    Recite.sections(filtered, previous, ratings, onlyMissed)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                    contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (sections.isEmpty()) item { Text("这里的题都背会了", color = AppColors.TextSecondary) }
                    sections.forEach { section ->
                        item {
                            Text("${section.title} · ${section.items.size}", color = AppColors.AccentInk,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        items(section.items, key = { it.id }) { item ->
                            val shown = if (testing) opened[item.id] ?: 0 else item.points.size
                            ReciteCard(item, kind, testing, shown, ratings[item.id], busy, reveal = { count ->
                                opened = HashMap(opened).apply { put(item.id, count) }
                            }, rate = { rate(item, it) })
                        }
                    }
                }
            }
            if (!testing) Button(onClick = ::toggle, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
                Text("过完了，遮住背")
            }
        }
    }
}

@Composable
private fun ChapterPicker(chapters: List<String>, selected: String?, select: (String?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { menu = true }) { Text("${selected ?: "全部章节"} ▾", color = AppColors.AccentInk) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("全部章节") }, onClick = { select(null); menu = false })
            chapters.forEach { chapter ->
                DropdownMenuItem(text = { Text(chapter) }, onClick = { select(chapter); menu = false })
            }
        }
    }
}

private fun SelfRating.ink() = when (this) {
    SelfRating.KNOWN -> AppColors.AccentInk
    SelfRating.FUZZY -> AppColors.Warning
    SelfRating.UNKNOWN -> AppColors.Danger
}

@Composable
private fun ReciteStats(rows: List<ReciteItem>, ratings: Map<String, SelfRating>, onlyMissed: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SelfRating.entries.reversed().forEach { rating ->
            Text("${rating.label} ${rows.count { ratings[it.id] == rating }}", Modifier.padding(end = 8.dp),
                fontSize = 13.sp, color = rating.ink())
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = toggle, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(if (onlyMissed) "查看全部" else "只看没背会的", fontSize = 13.sp, color = AppColors.AccentInk)
        }
    }
}

@Composable
private fun ReciteCard(
    item: ReciteItem, kind: ReciteKind, testing: Boolean, shown: Int, rating: SelfRating?, busy: Boolean,
    reveal: (Int) -> Unit, rate: (SelfRating) -> Unit,
) {
    val total = item.points.size
    val hidden = testing && shown == 0 && total > 0
    val border = if (testing && shown > 0) Modifier.border(1.dp, AppColors.Accent, AppSurfaceShape) else Modifier
    AppSurface(Modifier.fillMaxWidth().then(border),
        onClick = if (hidden) {
            { reveal(if (kind == ReciteKind.Term) total else 1) }
        } else null) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                QuizPrompt(item.prompt, Modifier.weight(1f),
                    LocalTextStyle.current.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp))
                if (item.extracted) Text("AI 整理", Modifier.padding(start = 6.dp), color = AppColors.TextSecondary, fontSize = 12.sp)
                if (hidden && rating != null) Text(rating.label, Modifier.padding(start = 8.dp), color = rating.ink())
            }
            when {
                total == 0 -> Text("题库里没有答案", color = AppColors.TextSecondary)
                hidden -> if (rating == null) Text("先想一想，点开对照", Modifier.fillMaxWidth()
                    .border(1.dp, AppColors.Divider, AppSurfaceShape).padding(8.dp),
                    textAlign = TextAlign.Center, fontSize = 13.sp, color = AppColors.AccentInk)
                else -> {
                    item.points.take(shown).forEach {
                        QuizAnswer(it, style = LocalTextStyle.current.copy(fontSize = 15.sp, lineHeight = 23.sp))
                    }
                    if (shown < total) {
                        Text("已显示 $shown / $total 点", color = AppColors.TextSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { reveal(total) }, modifier = Modifier.weight(1f)) { Text("全部显示") }
                            Button(onClick = { reveal(shown + 1) }, modifier = Modifier.weight(1f)) { Text("提示下一点") }
                        }
                    } else if (testing) RatingButtons(!busy, rate = rate)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ExtractConcepts(
    store: CourseBankStore, saved: SavedBank, busy: Boolean, setBusy: (Boolean) -> Unit,
    savedConcepts: (List<CourseConcept>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ai = remember { lazy { AiAccountStore(store.app) } }
    var settings by remember { mutableStateOf<AiAccountConfig?>(null) }
    var task by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<ConceptPreview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun extract() {
        val config = ai.value.load()
        if (!config.ready()) {
            settings = config
            return
        }
        error = null
        task = scope.launch {
            try {
                preview = ConceptExtract.generate(saved.bank.questions, progress = { progress = it }) { message ->
                    AiChat.chat(config, listOf(AiTurn("system", ConceptExtract.instruction), AiTurn("user", message)),
                        maxTokens = 4096, temperature = 0.2, jsonMode = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "提炼失败 · ${e.courseMessage()}"
            } finally {
                if (task == coroutineContext[Job]) task = null
            }
        }
    }

    val draft = preview
    if (draft == null) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("这份题库没有名词解释、简答或论述", fontWeight = FontWeight.Bold)
            Text("用「我的 AI」分批阅读选择、判断和填空题的题干、选项、答案和解析，整理成名词解释。你可以先核对，保存后只在本机背诵。",
                color = AppColors.TextSecondary)
            error?.let { Text(it, color = AppColors.Danger) }
            if (task == null) {
                Button(onClick = ::extract) { Text("提炼概念") }
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(progress)
                TextButton(onClick = { task?.cancel(); task = null }) { Text("取消") }
            }
        }
    } else {
        ConceptReview(draft, busy, error, remove = { drop ->
            preview = draft.copy(concepts = draft.concepts - drop)
        }, cancel = {
            preview = null
            error = null
        }, save = {
            setBusy(true)
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { store.saveExtracted(saved.info.id, draft.concepts) }
                    savedConcepts(draft.concepts)
                } catch (e: Exception) {
                    error = "保存失败 · ${e.courseMessage()}"
                } finally {
                    setBusy(false)
                }
            }
        })
    }
    settings?.let { config ->
        AiAccountSettingsDialog(ai.value, config, {}, { settings = null })
    }
}

@Composable
private fun ColumnScope.ConceptReview(
    draft: ConceptPreview, busy: Boolean, error: String?, remove: (CourseConcept) -> Unit,
    cancel: () -> Unit, save: () -> Unit,
) {
    Text("AI 整理 · ${draft.concepts.size} 条，保存前请核对", Modifier.padding(16.dp), fontWeight = FontWeight.Bold)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(draft.failures) { Text(it, color = AppColors.Danger) }
        if (draft.concepts.isEmpty()) item { Text("没有可保存的概念", color = AppColors.TextSecondary) }
        items(draft.concepts, key = { it.id }) { concept ->
            CourseBankCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(concept.term, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    TextButton(onClick = { remove(concept) }, enabled = !busy) { Text("去掉", color = AppColors.Danger) }
                }
                Text(concept.tags.firstOrNull() ?: "未分章节", color = AppColors.AccentInk, fontSize = 13.sp)
                Text(concept.definition)
            }
        }
    }
    error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = AppColors.Danger) }
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = cancel, enabled = !busy, modifier = Modifier.weight(1f)) { Text("取消") }
        Button(onClick = save, enabled = !busy && draft.concepts.isNotEmpty(), modifier = Modifier.weight(1f)) {
            Text("保存")
        }
    }
}
