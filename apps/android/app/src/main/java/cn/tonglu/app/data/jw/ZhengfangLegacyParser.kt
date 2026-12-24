package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ScheduleParsers
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// HTML 结构参考公开的正方 Table1 页面说明，课程时间在同一行给出。
internal object ZhengfangLegacyParser {
    // 右花括号必须转义：安卓的正则引擎不接受裸的 }，电脑上的单测却能通过（#171）。
    private val time = Regex("""((?:星期|周)[一二三四五六日天])\s*(第?[\d\s,，、~至-]+节)\s*\{\s*([^}]+)\}\s*(?:\|\s*([单双])周)?""")

    fun matches(table: Element): Boolean = table.id().equals("Table1", ignoreCase = true)

    fun parse(payload: String): List<ParsedCourse> =
        Jsoup.parse(payload).select("table").filter(::matches).flatMap(::parseTable).let(::mergeJwCourses)

    fun parseTable(table: Element): List<ParsedCourse> = table.select("td").flatMap { cell ->
        cell.courseBlocks().flatMap { lines ->
            val times = lines.mapIndexedNotNull { index, line -> time.find(line)?.let { index to it } }
            times.mapIndexedNotNull { position, (index, match) ->
                val name = lines.getOrNull(index - 1) ?: return@mapIndexedNotNull null
                val end = times.getOrNull(position + 1)?.first?.minus(1) ?: lines.size
                val details = lines.subList(index + 1, end.coerceAtLeast(index + 1))
                val (day, sections, weekText, parity) = match.destructured
                jwCourse(
                    name, ScheduleParsers.parseWeekday(day), ScheduleParsers.parsePeriodRange(sections),
                    ScheduleParsers.parseWeeks(weekText + if (parity.isEmpty()) "" else "(${parity}周)"),
                    details.getOrNull(0), details.getOrNull(1),
                )
            }
        }
    }
}
