package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ScheduleParsers
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// HTML 结构参考 YZune/Schedule_Html 的强智样本和公开的 kbcontent 字段说明。
internal object QiangzhiParser {
    private val packedPeriods = Regex("""\[(\d{4,})\s*节]""")
    private val listedPeriods = Regex("""\[((?:\d{1,2}-){2,}\d{1,2})\s*节]""")

    fun matches(table: Element): Boolean =
        table.id().trim() == "kbtable" && table.selectFirst(".kbcontent, .kbcontent1") != null

    fun parse(payload: String): List<ParsedCourse> =
        Jsoup.parse(payload).select("table").filter(::matches).flatMap(::parseTable).let(::mergeJwCourses)

    fun parseTable(table: Element): List<ParsedCourse> = jwCells(table, keepUnnumbered = true).flatMap { cell ->
        val detailed = cell.element.select(".kbcontent").flatMap(Element::courseBlocks)
        val blocks = detailed.ifEmpty { cell.element.select(".kbcontent1").flatMap(Element::courseBlocks) }
        blocks.mapNotNull { it.courseFromDetails(cell, parsePeriods = ::periods) }
    }

    private fun periods(text: String): Pair<Int, Int> {
        listedPeriods.matchEntire(text)?.let {
            return ScheduleParsers.parsePeriodRange(it.groupValues[1].replace('-', ','))
        }
        val packed = packedPeriods.matchEntire(text)?.groupValues?.get(1)
            ?: return ScheduleParsers.parsePeriodRange(text)
        val sections = packed.chunked(2).map(String::toInt)
        return if (packed.length % 2 == 0 && sections.zipWithNext().all { (a, b) -> a + 1 == b }) {
            sections.first() to sections.last()
        } else {
            0 to 0
        }
    }
}
