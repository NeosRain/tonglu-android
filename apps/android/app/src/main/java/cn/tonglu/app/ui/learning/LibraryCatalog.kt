package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.*
import cn.tonglu.app.data.english.MyReadingArticle

/**
 * 是不是「可读材料」——资料库的**浏览列表**只列它。
 *
 * ## 为什么要有这条（2026-10-15，task-7「四六级入口搬到考试日历页」）
 * 目录里有两篇**只做原站导航**的"资料"（`cet4-official-entry` / `cet6-official-entry`：
 * `kind = LINK`、`licenseId = LINK_ONLY`、正文为空，点了就是跳 `cet.neea.edu.cn`）。
 * 用户的诉求是「把四六级…的入口直接放在考试页面，而不是放在资料库里面」，
 * 所以这类导航条不再出现在资料库的浏览列表里 —— 资料库只留能读的东西。
 *
 * 🔴 **数据一条没删**：收藏、搜索命中、上次阅读/续读卡照旧能打开它们（深链不破）。
 * 判据只用客户端真有的字段（`LearningArticle` 没有 `exam` 字段，Gson 会忽略未知键），
 * 全库今天正好只有这两篇命中 —— 见 `work/exam-entry-move-20261015/tools/catalog_probe.py`。
 */
internal fun isReadableMaterial(article: LearningArticle): Boolean =
    !(article.kind == "LINK" && article.licenseId == "LINK_ONLY" && article.body.isBlank())

/** 某分类自己 + 所有后代分类的 id。 */
private fun sectionIds(catalog: LearningCatalog, sectionId: String): Set<String> {
    val ids = mutableSetOf<String>()
    fun collect(id: String) {
        if (!ids.add(id)) return
        catalog.sections.filter { it.parentId == id }.forEach { collect(it.id) }
    }
    collect(sectionId)
    return ids
}

internal fun LearningCatalog.materials(section: String): List<LearningArticle> {
    val ids = sectionIds(this, section)
    return articles.filter { it.sectionId in ids && isReadableMaterial(it) }
}

internal fun LearningCatalog.children(parent: String?) = sections
    .filter { it.parentId == parent && materials(it.id).isNotEmpty() }.sortedBy { it.order }

internal fun LearningCatalog.libraryResults(
    destination: LibraryDestination, query: String, favorites: Set<String>, books: Map<String, ReaderBook>,
): List<LearningArticle> {
    val filter = LibraryFilter.entries[destination.tab]
    val q = query.trim()
    val source = when {
        filter != LibraryFilter.Subjects -> articles.filter {
            filter.includes(it.id in favorites, isReadableMaterial(it),
                it.kind != "LINK" && (it.body.isNotBlank() || it.id in books))
        }.sortedByDescending { it.updatedAt }
        destination.path.isEmpty() -> if (q.isEmpty()) emptyList() else articles
        else -> materials(destination.path.last()).sortedBy { it.order }
    }
    if (q.isEmpty()) return source
    return source.filter { article ->
        listOf(article.title, article.summary, article.author,
            sections.firstOrNull { it.id == article.sectionId }?.title.orEmpty(),
            article.tagList.joinToString(" "), article.body.take(2000)).any { it.contains(q, true) }
    }
}

internal fun articleReading(
    article: LearningArticle, book: ReaderBook?, records: List<ReadingProgressRecord>,
): LibraryReading? {
    val latest = records.firstOrNull() ?: return null
    val chapters = book?.chapters.orEmpty()
    if (book != null && chapters.isNotEmpty()) {
        val finished = records.filter { it.finished }.map { it.document }.toSet()
        val read = chapters.count { it.path in finished || ("" in finished && book.url(it) == article.documentUrl) }
        return LibraryReading(libraryProgress(read, chapters.size), read == chapters.size, latest.document)
    }
    val active = records.firstOrNull { !it.finished } ?: latest
    val text = resumeText(active.score, active.finished) ?: return LibraryReading("已读完", true, active.document)
    return LibraryReading(text, false, active.document)
}

internal fun personalReadings(
    shelf: List<MyReadingArticle>, records: Map<String, List<ReadingProgressRecord>>,
): Map<String, LibraryReading> = buildMap {
    for (parts in shelf.groupBy { it.documentId ?: it.id }.values) {
        val started = parts.filter { it.id in records }
        if (started.isEmpty()) continue
        val row = parts.first()
        if (row.documentId == null) {
            val progress = records.getValue(row.id).first()
            val text = resumeText(progress.score, progress.finished) ?: continue
            put(row.id, LibraryReading(text, false, ""))
        } else {
            val read = started.count { records.getValue(it.id).first().finished }
            val text = libraryProgress(read, parts.size, if (row.sourcePage != null) "页" else "节")
            for (part in started) put(part.id, LibraryReading(text, read == parts.size, ""))
        }
    }
}
