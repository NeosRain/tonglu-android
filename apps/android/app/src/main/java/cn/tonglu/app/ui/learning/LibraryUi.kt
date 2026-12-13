package cn.tonglu.app.ui.learning

import kotlin.math.roundToInt

internal fun libraryProgress(read: Int, total: Int, unit: String = "节"): String =
    if (total == 0) "未开始" else "已读 $read/$total $unit · ${(100.0 * read / total).roundToInt()}%"

internal fun resumeText(score: Float?, finished: Boolean): String? =
    if (score == null || score <= .005f || finished) null else "已读 ${(score * 100).roundToInt()}%"

// 同一目录按名称排定冲突处理顺序，筛选和排序不改变封面。
internal fun subjectColors(names: List<String>): Map<String, Int> {
    val used = mutableSetOf<Int>()
    return names.toSortedSet().associateWith { name ->
        if (used.size == 6) used.clear()
        var slot = (name.hashCode() and Int.MAX_VALUE) % 6
        while (!used.add(slot)) slot = (slot + 1) % 6
        slot
    }
}

internal fun libraryFormat(source: String): String {
    val path = source.substringBefore('?').substringBefore('#').lowercase()
    return when {
        path.endsWith(".pdf") -> "PDF"
        path.endsWith(".md") -> "MD"
        path.endsWith(".py") -> "PY"
        path.startsWith("https://") || path.startsWith("http://") -> "WEB"
        else -> "DOC"
    }
}

internal enum class LibraryFilter(val title: String) {
    Subjects("全部学科"), Latest("最新收录"), Favorites("我的收藏"), Offline("已离线");

    fun includes(favorite: Boolean, readable: Boolean, offline: Boolean): Boolean = when (this) {
        Subjects, Latest -> readable
        Favorites -> favorite
        Offline -> readable && offline
    }
}

internal data class LibraryReading(val text: String, val finished: Boolean, val path: String)

internal fun continueReading(recentIds: Collection<String>, readings: Map<String, LibraryReading>): String? =
    recentIds.firstOrNull { readings[it]?.finished == false }
