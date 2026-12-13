package cn.tonglu.app.ui.learning

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.data.english.MyReadingArticle
import cn.tonglu.app.ui.*
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassTopBar

@Composable
internal fun LibraryPages(
    catalog: LearningCatalog?, library: ReadingLibrary, revision: Int, favorites: Set<String>,
    shelf: List<MyReadingArticle>, destination: LibraryDestination, listState: LazyListState,
    query: String, onQuery: ((String) -> Unit)?, topInset: Dp, loadError: Boolean, onReload: () -> Unit,
    resumeEmpty: Boolean, onNavigate: (LibraryDestination) -> Unit, onBack: () -> Unit,
    onPersonal: () -> Unit, onHistory: () -> Unit, onUpdates: () -> Unit, onGraph: () -> Unit,
    onOpen: (LearningArticle) -> Unit, onResume: (LearningDialog.Reader) -> Unit,
) {
    val context = LocalContext.current
    val data = catalog ?: LearningCatalog.Empty
    val books by produceState<Map<String, ReaderBook>>(emptyMap(), data) {
        value = data.articles.mapNotNull { article ->
            ReaderDocuments.book(context, article)?.let { article.id to it }
        }.toMap()
    }
    val records = remember(library, revision) { library.recentProgress(Int.MAX_VALUE).groupBy { it.article } }
    val readings = remember(data, books, library, revision, shelf) {
        val publicReadings = data.articles.mapNotNull { article ->
            articleReading(article, books[article.id], records[article.id].orEmpty())?.let { article.id to it }
        }.toMap()
        publicReadings + personalReadings(shelf, records)
    }
    val resume = continueReading(records.keys, readings)
    val filter = LibraryFilter.entries[destination.tab]
    val subject = data.sections.firstOrNull { it.id == destination.path.firstOrNull() }
    val root = filter == LibraryFilter.Subjects && subject == null && query.isBlank()
    val sections = remember(data, subject) { data.children(subject?.id) }
    val colors = remember(sections) { subjectColors(sections.map { it.title }) }
    val results = remember(data, destination, query, favorites, books) {
        data.libraryResults(destination, query, favorites, books)
    }
    val viewport = if (onQuery == null) Modifier else Modifier.safeDrawingPadding()
    val bottom = if (onQuery == null) LocalMainNavigationBottomPadding.current else 20.dp
    Column(viewport.fillMaxSize().padding(top = topInset)) {
        GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
            BackButton(onClick = onBack, contentDescription = "返回上一级")
            Text(subject?.title ?: "书库", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onHistory) { Text("阅读记录") }
            TextButton(onPersonal) { Text("我的书库") }
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onQuery != null) item("search") {
                SearchField(query, onQuery, hint = if (subject == null) "搜索书库" else "搜索当前分类")
            }
            if (query.isBlank() || onQuery != null) item("filters") {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (subject == null) {
                        LibraryFilter.entries.forEach { option ->
                            LibraryChip(option.title, option == filter) { onNavigate(LibraryDestination(tab = option.ordinal)) }
                        }
                    } else {
                        val parent = destination.jump(1)
                        LibraryChip("全部 ${data.materials(subject.id).size}", destination == parent) { onNavigate(parent) }
                        sections.forEach { child ->
                            LibraryChip("${child.title} ${data.materials(child.id).size}", destination.path.last() == child.id) {
                                onNavigate(parent.enter(child.id))
                            }
                        }
                    }
                }
            }
            if (root && resume != null) item("resume") {
                val id = resume
                val reading = readings.getValue(id)
                val title = data.articles.firstOrNull { it.id == id }?.title
                    ?: shelf.first { it.id == id }.let { it.documentTitle ?: it.title }
                val origin = rememberLaunchSource(id, 16.dp)
                Surface(onClick = { origin.launch { onResume(LearningDialog.Reader(id, reading.path)) } },
                    modifier = Modifier.fillMaxWidth().launchOrigin(origin), shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(reading.text, style = MaterialTheme.typography.labelMedium)
                            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Text("继续阅读 ›", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (resumeEmpty && resume == null) item("resume-empty") {
                Text("还没有阅读记录，可以先从书库选一篇。", color = AppColors.TextSecondary)
            }
            if (loadError) item("load-error") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (catalog == null) "书库暂时无法读取" else "在线更新失败，当前显示本机书库",
                        Modifier.weight(1f), color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onReload) { Text("重试") }
                }
            }
            if (catalog == null && !loadError) item("load") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
            }
            if (root) items(sections, key = { "section:${it.id}" }) { section ->
                val articles = data.materials(section.id)
                LibrarySubjectCard(section, colors.getValue(section.title), articles.size, data.children(section.id).size,
                    articles.count { readings[it.id]?.finished == true }) { onNavigate(destination.enter(section.id)) }
            }
            items(results, key = { "article:${it.id}" }) { article ->
                LibraryArticleCard(article, readings[article.id]?.text ?: "未开始", article.id in favorites) { onOpen(article) }
            }
            if (catalog != null && results.isEmpty() && (!root || sections.isEmpty())) item("empty") {
                when {
                    query.isNotBlank() -> LibraryEmpty("没有找到相关资料", "换个标题、作者或关键词试试")
                    filter == LibraryFilter.Favorites -> LibraryEmpty("把喜欢的内容留下来", "阅读时点收藏，下次就能在这里找到。")
                    else -> LibraryEmpty("这里还没有资料", "先看看其他分类吧。")
                }
            }
            if (query.isBlank() && subject == null) item("library-tools") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onUpdates) { Text("资料更新") }
                    TextButton(onClick = onGraph) { Text("知识网络") }
                }
            }
        }
    }
}

@Composable
private fun LibraryChip(title: String, selected: Boolean, onClick: () -> Unit) {
    Surface(selected = selected, onClick = onClick, shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else AppColors.ChipIdle,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else AppColors.TextPrimary) {
        Text(title, Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}
