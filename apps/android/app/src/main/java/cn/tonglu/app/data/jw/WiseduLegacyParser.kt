package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// HTML 结构参考 baoozak/timetable 对金智旧版课表的说明。
internal object WiseduLegacyParser {
    fun matches(table: Element): Boolean = table.id() == "kbTable" || table.hasClass("kb_tb") ||
        (table.hasClass("scheduleTable") && table.selectFirst(".kb-title") != null)

    fun parse(payload: String): List<ParsedCourse> =
        Jsoup.parse(payload).select("table").filter(::matches)
            .map(::parseTable).maxByOrNull(List<ParsedCourse>::size).orEmpty().let(::mergeJwCourses)

    fun parseTable(table: Element): List<ParsedCourse> = jwCells(table).flatMap { cell ->
        val blocks = cell.element.select(".kbcontent").ifEmpty { listOf(cell.element) }
        blocks.flatMap(Element::courseBlocks).mapNotNull { it.courseFromDetails(cell) }
    }
}
