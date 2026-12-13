package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// HTML 结构参考 baoozak/timetable 的 Kingosoft 格式及学校公开的青果操作手册。
internal object QingguoParser {
    fun matches(table: Element): Boolean =
        table.hasClass("kbtable") ||
            (table.id().trim() == "kbtable" && table.ownerDocument()?.title()?.let {
                it.contains("KINGOSOFT", ignoreCase = true) || it.contains("青果")
            } == true)

    fun parse(payload: String): List<ParsedCourse> {
        val tables = Jsoup.parse(payload).select("table")
        val identified = tables.filter(::matches)
        return identified.ifEmpty { tables }.map(::parseTable)
            .maxByOrNull(List<ParsedCourse>::size).orEmpty().let(::mergeJwCourses)
    }

    fun parseTable(table: Element): List<ParsedCourse> = jwCells(table).flatMap { cell ->
        cell.element.courseBlocks().mapNotNull { it.courseFromDetails(cell) }
    }
}
