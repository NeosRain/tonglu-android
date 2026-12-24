package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ScheduleParsers
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

private val weekdayLabel = Regex("""(?:星期|周)?[一二三四五六日天]""")
private val periodLabel = Regex("""(?:第\s*)?(?:\d{1,2}(?:\s*[-~至、,，]\s*\d{1,2})*|[一二三四五六七八九十]{1,2})\s*节?""")
private val divider = Regex("""[-－—=＝]{3,}""")
private val fieldLabel = Regex("""^(教师|老师|任课教师|教室|地点|上课地点|周次(?:\(节次\))?|节次)\s*[:：]\s*""")
private val weekPrefix = Regex("""^第?\s*\d""")

internal data class JwCell(val element: Element, val weekday: Int, val periods: Pair<Int, Int>)

internal fun Element.timetableRows(): List<List<Element>> =
    select("> tr, > thead > tr, > tbody > tr, > tfoot > tr").map { row ->
        row.children().filter { it.normalName() == "th" || it.normalName() == "td" }
    }

/** [keepUnnumbered]：行标题认不出节次（如「第一大节」）时仍保留，节次留给格子自己说明。 */
internal fun jwCells(table: Element, keepUnnumbered: Boolean = false): List<JwCell> {
    val grid = ScheduleParsers.tableGrid(table.timetableRows())
    val weekdays = grid.map { row ->
        row.mapIndexedNotNull { column, cell ->
            val label = cell?.text()?.trim().orEmpty()
            if (weekdayLabel.matches(label)) column to ScheduleParsers.parseWeekday("周" + label.last()) else null
        }.toMap()
    }
    val header = weekdays.indexOfFirst { it.size >= 3 }
    if (header < 0) return emptyList()
    val columns = weekdays[header]
    val firstDay = columns.keys.min()
    val periods = grid.map { row ->
        row.take(firstDay).asReversed().firstNotNullOfOrNull { cell ->
            cell?.text()?.trim()?.takeIf(periodLabel::matches)?.let(ScheduleParsers::parsePeriodRange)
        }
    }
    return buildList {
        for (index in (header + 1) until grid.size) {
            val first = periods[index] ?: if (keepUnnumbered) 0 to 0 else continue
            val seen = mutableSetOf<Element>()
            for ((column, day) in columns) {
                val cell = grid[index].getOrNull(column) ?: continue
                if (!seen.add(cell)) continue
                val span = cell.attr("rowspan").toIntOrNull()?.coerceIn(1, grid.size - index) ?: 1
                val last = periods.subList(index, index + span).lastOrNull { it != null } ?: first
                add(JwCell(cell, day, first.first to last.second))
            }
        }
    }
}

internal fun Element.courseBlocks(): List<List<String>> {
    val copy = clone()
    copy.select("script, style").remove()
    copy.select("[title]").forEach { field ->
        val title = field.attr("title")
        if (fieldLabel.matches("$title：")) field.prependText("$title：")
    }
    copy.select("hr").forEach { it.replaceWith(TextNode("\n---\n")) }
    copy.select("p, div").forEach { it.appendElement("br") }
    val blocks = mutableListOf(mutableListOf<String>())
    copy.wholeText().lineSequence().map { it.replace('\u00A0', ' ').trim() }.forEach { line ->
        if (divider.matches(line)) blocks.add(mutableListOf())
        else if (line.isNotEmpty()) blocks.last().add(line)
    }
    return blocks.filter(List<String>::isNotEmpty)
}

internal fun List<String>.courseFromDetails(
    cell: JwCell,
    roomFirst: Boolean = false,
    parsePeriods: (String) -> Pair<Int, Int> = ScheduleParsers::parsePeriodRange,
): ParsedCourse? {
    val name = first()
    var teacher: String? = null
    var location: String? = null
    var weekText: String? = null
    var periods = cell.periods
    val unlabeled = mutableListOf<String>()
    for (line in drop(1)) {
        val label = fieldLabel.find(line)
        val value = line.removePrefix(label?.value.orEmpty()).trim()
        when (label?.groupValues?.get(1)) {
            "教师", "老师", "任课教师" -> teacher = value
            "教室", "地点", "上课地点" -> location = value
            "周次" -> weekText = value
            "周次(节次)" -> {
                weekText = value.substringBefore('[')
                val sectionStart = value.indexOf('[')
                if (sectionStart >= 0) periods = parsePeriods(value.substring(sectionStart))
            }
            "节次" -> periods = parsePeriods(value)
            else -> if (line.contains('周') && weekPrefix.containsMatchIn(line)) weekText = line else unlabeled.add(line)
        }
    }
    val weeks = weekText?.let(ScheduleParsers::parseWeeks).orEmpty()
    if (weeks.isEmpty()) return null
    val (firstDetail, secondDetail) = if (roomFirst) location to teacher else teacher to location
    val remaining = unlabeled.iterator()
    val firstValue = firstDetail ?: remaining.asSequence().firstOrNull()
    val secondValue = secondDetail ?: remaining.asSequence().firstOrNull()
    return jwCourse(
        name, cell.weekday, periods, weeks,
        teacher = if (roomFirst) secondValue else firstValue,
        location = if (roomFirst) firstValue else secondValue,
    )
}

internal fun jwCourse(
    name: String,
    weekday: Int,
    periods: Pair<Int, Int>,
    weeks: List<Int>,
    teacher: String?,
    location: String?,
): ParsedCourse? {
    val (start, end) = periods
    if (name.isBlank() || name.length > 200 || weekday !in 1..7 || start !in 1..30 || end !in start..30 || weeks.isEmpty()) return null
    return ParsedCourse(
        name, teacher?.ifBlank { null }, location?.ifBlank { null }, weekday, start, end,
        weeks.first(), weeks.last(), weeks, ScheduleParsers.colorFor(name),
    )
}

internal fun mergeJwCourses(courses: List<ParsedCourse>): List<ParsedCourse> =
    courses.distinct().groupBy { it.copy(startPeriod = 0, endPeriod = 0) }
        .values.flatMap(ScheduleParsers::mergeAdjacent).sortedWith(compareBy({ it.weekday }, { it.startPeriod }))
