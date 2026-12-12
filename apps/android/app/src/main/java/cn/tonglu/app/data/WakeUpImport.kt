package cn.tonglu.app.data

import org.apache.commons.csv.CSVFormat
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.UncheckedIOException

object WakeUpImport {
    internal const val BACKUP_FORMAT = "WakeUp 课表备份"
    internal const val CSV_FORMAT = "WakeUp CSV"
    private val csvHeader = listOf("课程名称", "星期", "开始节数", "结束节数", "老师", "地点", "周数")
    private val csvFormat by lazy { CSVFormat.DEFAULT.builder().setIgnoreSurroundingSpaces(true).get() }
    private val backupKey = Regex(""""(?:courseName|startNode)"\s*:""")
    private val weekSegment = Regex("""(\d{1,2})(?:\s*[-~至]\s*(\d{1,2}))?\s*周?\s*([单双])?""")

    fun parseWakeUpBackup(text: String): List<ParsedCourse> =
        parseBackup(text.trim().removePrefix("\uFEFF")).requireComplete()

    fun parseWakeUpCsv(text: String): List<ParsedCourse> =
        parseCsv(text.trim().removePrefix("\uFEFF")).requireComplete()

    internal fun parseAuto(text: String): ScheduleParsers.ParseResult? {
        val format = when {
            looksLikeBackup(text) -> BACKUP_FORMAT
            text.lineSequence().firstOrNull()?.split(',')?.map { it.trim().removeSurrounding("\"") } == csvHeader -> CSV_FORMAT
            else -> return null
        }
        return try {
            if (format == BACKUP_FORMAT) parseBackup(text) else parseCsv(text)
        } catch (error: IllegalArgumentException) {
            ScheduleParsers.ParseResult(emptyList(), format, requireNotNull(error.message))
        }
    }

    private fun looksLikeBackup(text: String): Boolean {
        if (!text.startsWith('[') && !text.startsWith('{')) return false
        val lines = text.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
        return lines.size > 1 && lines.all { it.startsWith('[') || it.startsWith('{') } &&
            lines.any { it.startsWith('[') && backupKey.containsMatchIn(it) }
    }

    private fun parseBackup(text: String): ScheduleParsers.ParseResult {
        val arrays = text.lineSequence().mapIndexedNotNull { index, line ->
            if (line.isBlank()) return@mapIndexedNotNull null
            val tokener = JSONTokener(line)
            val value = try {
                val json = tokener.nextValue()
                require(tokener.nextClean() == '\u0000') { "WakeUp 备份第 ${index + 1} 行不是有效 JSON" }
                json
            } catch (error: JSONException) {
                throw IllegalArgumentException("WakeUp 备份第 ${index + 1} 行不是有效 JSON", error)
            }
            (value as? JSONArray)?.let { array -> (0 until array.length()).map(array::optJSONObject) }
        }.toList()

        val courseRows = arrays.filter { rows -> rows.any { it?.has("courseName") == true } }.flatten()
        val arrangements = arrays.filter { rows -> rows.any { it?.has("startNode") == true || it?.has("step") == true } }.flatten()
        // 真实备份的上课安排也带空的 startTime/endTime，作息行只认 node。
        val periodRows = arrays.filter { rows -> rows.any { it?.has("node") == true && it.has("startNode") != true } }.flatten()
        require(courseRows.isNotEmpty()) { "WakeUp 备份文件缺少课程名称列表" }
        require(arrangements.isNotEmpty()) { "WakeUp 备份文件缺少上课安排" }

        val errors = mutableListOf<String>()
        val names = readRows(courseRows, "课程", errors) { row ->
            requireNotNull(row) { "需要课程对象" }
            val id = row.integer("id", "课程 ID")
            val name = row.text("courseName") ?: throw IllegalArgumentException("缺少课程名称")
            id to name
        }.toMap()
        val courses = readRows(arrangements, "上课安排", errors) { row ->
            requireNotNull(row) { "需要上课安排对象" }
            val id = row.integer("id", "课程 ID")
            val name = requireNotNull(names[id]) { "找不到课程 ID $id 对应的课程" }
            val start = row.integer("startNode", "开始节次")
            val step = row.integer("step", "连续节数")
            require(start in 1..30 && step in 1..(31 - start)) { "节次需在第 1–30 节内" }
            val weekType = when (row.integer("type", "单双周类型")) {
                0 -> ""
                1 -> "单"
                2 -> "双"
                else -> throw IllegalArgumentException("单双周类型应为 0、1 或 2")
            }
            course(
                name, row.text("teacher"), row.text("room"), row.integer("day", "星期"), start, start + step - 1,
                weeks(row.integer("startWeek", "开始周次"), row.integer("endWeek", "结束周次"), weekType),
            )
        }
        val seenPeriods = mutableSetOf<Int>()
        val periods = readRows(periodRows, "作息", errors) { row ->
            requireNotNull(row) { "需要作息对象" }
            val period = row.integer("node", "作息节次")
            val start = requireNotNull(PeriodTable.normalizeHhmm(row.text("startTime").orEmpty())) { "上课时间无效" }
            val end = requireNotNull(PeriodTable.normalizeHhmm(row.text("endTime").orEmpty())) { "下课时间无效" }
            require(period in 1..30 && start < end) { "作息节次或起止时间无效" }
            require(seenPeriods.add(period)) { "第 $period 节作息重复" }
            PeriodSlot(period, start, end)
        }.sortedBy { it.period }
        return result(courses, BACKUP_FORMAT, errors, periods)
    }

    private fun parseCsv(text: String): ScheduleParsers.ParseResult {
        val errors = mutableListOf<String>()
        val courses = try {
            csvFormat.parse(text.reader()).use { parser ->
                val records = parser.iterator()
                require(records.hasNext() && records.next().toList() == csvHeader) { "不是 WakeUp 格式的 CSV 文件" }
                readRows(records.asSequence().asIterable(), "CSV 课程", errors) { row ->
                    require(row.size() == csvHeader.size) { "应有 ${csvHeader.size} 列，含逗号的字段需用双引号包住" }
                    val weeks = row[6].split(',', '，', '、').flatMap { segment ->
                        val match = requireNotNull(weekSegment.matchEntire(segment.trim())) { "周次格式无效" }
                        val (first, last, type) = match.destructured
                        weeks(first.toInt(), last.ifEmpty { first }.toInt(), type)
                    }.distinct().sorted()
                    course(
                        row[0].trim(), row[4].trim().ifBlank { null }, row[5].trim().ifBlank { null },
                        ScheduleParsers.parseWeekday(row[1]),
                        requireNotNull(row[2].trim().toIntOrNull()) { "开始节次应为整数" },
                        requireNotNull(row[3].trim().toIntOrNull()) { "结束节次应为整数" }, weeks,
                    )
                }
            }
        } catch (error: UncheckedIOException) {
            throw IllegalArgumentException("WakeUp CSV 的引号或记录格式有误，请核对文件", error)
        }
        return result(courses, CSV_FORMAT, errors)
    }

    private fun course(
        name: String, teacher: String?, room: String?, weekday: Int, start: Int, end: Int, weeks: List<Int>,
    ): ParsedCourse {
        require(name.isNotBlank() && name.length <= 200) { "课程名称需为 1–200 个字符" }
        require(weekday in 1..7) { "星期需为 1–7" }
        require(start in 1..30 && end in start..30) { "节次需在第 1–30 节内且结束不早于开始" }
        require(weeks.isNotEmpty()) { "周次与单双周类型不匹配" }
        return ParsedCourse(
            name = name, teacher = teacher, location = room, weekday = weekday, startPeriod = start, endPeriod = end,
            startWeek = weeks.first(), endWeek = weeks.last(), weeks = weeks,
            color = ScheduleParsers.colorFor(name), source = "school_import",
        )
    }

    private fun weeks(first: Int, last: Int, type: String): List<Int> {
        require(first in 1..30 && last in first..30) { "周次需在第 1–30 周内且结束不早于开始" }
        return ScheduleParsers.parseWeeks("$first-$last$type")
    }

    private fun JSONObject.integer(key: String, label: String): Int =
        requireNotNull(opt(key)?.toString()?.toIntOrNull()) { "$label（$key）缺失或不是整数" }

    private fun JSONObject.text(key: String): String? = (opt(key) as? String)?.trim()?.ifBlank { null }

    private fun <T, R : Any> readRows(rows: Iterable<T>, label: String, errors: MutableList<String>, read: (T) -> R): List<R> =
        rows.mapIndexedNotNull { index, row ->
            try {
                read(row)
            } catch (error: IllegalArgumentException) {
                errors += "第 ${index + 1} 条$label：${error.message}"
                null
            }
        }

    private fun result(
        courses: List<ParsedCourse>, format: String, errors: List<String>, periods: List<PeriodSlot> = emptyList(),
    ): ScheduleParsers.ParseResult {
        require(courses.isNotEmpty()) { errors.firstOrNull() ?: "$format 文件没有可导入的课程" }
        val warning = errors.firstOrNull()?.let { "已跳过 ${errors.size} 条无效记录。$it" }
        return ScheduleParsers.ParseResult(courses, format, "已从 $format 解析 ${courses.size} 条课程", periods, warning)
    }

    private fun ScheduleParsers.ParseResult.requireComplete(): List<ParsedCourse> {
        require(warning == null) { warning.orEmpty() }
        return courses
    }
}
