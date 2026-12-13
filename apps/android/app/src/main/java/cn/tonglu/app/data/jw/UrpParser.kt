package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ScheduleParsers
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// HTML 参考 YZune/Schedule_Html 和 baoozak/timetable，JSON 导出参考 chaolan2019/SCU-URP-plusplus。
internal object UrpParser {
    fun matches(table: Element): Boolean = table.id() == "cwTable" || table.hasClass("displayTag")

    fun parse(payload: String): List<ParsedCourse> =
        if (payload.trimStart().firstOrNull() in listOf('{', '[')) parseJson(payload)
        else Jsoup.parse(payload).select("table").filter(::matches)
            .map(::parseTable).maxByOrNull(List<ParsedCourse>::size).orEmpty().let(::mergeJwCourses)

    fun parseTable(table: Element): List<ParsedCourse> = parseDetailTable(table).ifEmpty {
        jwCells(table).flatMap { cell ->
            cell.element.courseBlocks().mapNotNull { it.courseFromDetails(cell, roomFirst = true) }
        }
    }

    private fun parseDetailTable(table: Element): List<ParsedCourse> {
        val rows = ScheduleParsers.tableGrid(table.timetableRows(), repeatRowspan = true)
        val headings = setOf("课程名", "周次", "星期", "节次", "节数")
        val header = rows.indexOfFirst { row -> row.mapNotNull { it?.text()?.trim() }.containsAll(headings) }
        if (header < 0) return emptyList()
        val columns = rows[header].mapIndexedNotNull { index, element -> element?.text()?.trim()?.let { it to index } }.toMap()
        return rows.drop(header + 1).mapNotNull { row ->
            fun value(label: String): String = columns[label]?.let { row.getOrNull(it)?.text()?.trim() }.orEmpty()
            val name = value("课程名")
            val weekday = ScheduleParsers.parseWeekday(value("星期"))
            val (start, _) = ScheduleParsers.parsePeriodRange(value("节次"))
            val count = value("节数").toIntOrNull()?.takeIf { it in 1..30 } ?: return@mapNotNull null
            val weeks = ScheduleParsers.parseWeeks(value("周次").removeSuffix("周上"))
            val room = listOf(value("教学楼"), value("教室")).filter(String::isNotBlank).joinToString(" ")
            jwCourse(name, weekday, start to (start + count - 1), weeks, value("教师"), room)
        }
    }

    fun parseJson(payload: String): List<ParsedCourse> {
        val root = try {
            JSONTokener(payload).nextValue()
        } catch (_: JSONException) {
            return emptyList()
        }
        val exported = root is JSONObject && isExport(root)
        val rows = when (root) {
            is JSONObject -> root.optJSONArray(if (exported) "courses" else "data")
            is JSONArray -> root
            else -> null
        } ?: return emptyList()
        return mergeJwCourses((0 until rows.length()).flatMap { index ->
            val row = rows.optJSONObject(index) ?: return@flatMap emptyList()
            val name = row.text(if (exported) "name" else "courseName") ?: return@flatMap emptyList()
            val time = row.text(if (exported) "sections" else "time") ?: return@flatMap emptyList()
            val weekday = ScheduleParsers.parseWeekday(row.text(if (exported) "day" else "dayOfWeek").orEmpty())
            val weeks = ScheduleParsers.parseWeeks(row.text("weeks").orEmpty())
            val teacher = row.text(if (exported) "teacher" else "teacherName")
            val room = row.text(if (exported) "position" else "classroom")
            val sections = if (exported) time.split(',') else listOf(time)
            sections.mapNotNull { jwCourse(name, weekday, ScheduleParsers.parsePeriodRange(it), weeks, teacher, room) }
        })
    }

    fun isExport(root: JSONObject): Boolean =
        root.optJSONArray("courses") != null && root.optJSONObject("schedule")?.has("sections") == true

    private fun JSONObject.text(key: String): String? =
        optString(key, "").trim().takeUnless { it.isEmpty() || it == "null" }
}
