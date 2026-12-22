package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.BoardDto

internal data class CircleSections(
    val joined: List<BoardDto>?,
    val total: Int,
    val discover: List<BoardDto>,
)

internal const val JOINED_CIRCLE_LIMIT = 3

internal fun circleSections(
    catalog: List<BoardDto>, joined: List<BoardDto>?, expanded: Boolean = false, search: String = "",
): CircleSections {
    fun BoardDto.matches() = name.contains(search, true) || description.contains(search, true)
    if (joined == null) return CircleSections(null, 0, catalog.filter { it.matches() })
    // 先用完整的加入列表排除重复项，再折叠展示。
    val ids = joined.mapTo(mutableSetOf(), BoardDto::id)
    val mine = joined.filter { it.matches() }
    return CircleSections(
        joined = if (expanded) mine else mine.take(JOINED_CIRCLE_LIMIT),
        total = mine.size,
        discover = catalog.filter { it.id !in ids && it.matches() },
    )
}

private val circlePalette = longArrayOf(
    0xFF3B82F6, 0xFFF97316, 0xFF8B5CF6, 0xFF10B981,
    0xFFE0A33A, 0xFFEF4444, 0xFF0EA5E9, 0xFFEC4899,
)

// 官方圈子沿用样图配色，其余圈子按稳定 ID 取色，改名、翻页都不变。
internal fun circleColor(id: String): Long = circlePalette[when (id) {
    "official:WALL" -> 0
    "official:SECOND_HAND" -> 1
    "official:QUESTION" -> 2
    "official:NOTES" -> 3
    "official:LOST_FOUND" -> 4
    "official:HELP" -> 5
    "official:ACTIVITY" -> 6
    else -> id.hashCode().mod(circlePalette.size)
}]

internal fun circleSubtitle(description: String, latestTitle: String?): String =
    if (latestTitle.isNullOrBlank()) description else "最新：${latestTitle.trim()}"
