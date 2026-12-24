package cn.tonglu.app.data

import cn.tonglu.app.data.jw.UrpParser
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.time.LocalDate

/** 用户主动选择的导出文件或官方页面；不执行文件内脚本。 */
data class ExternalSchedule(
    val courses: List<ParsedCourse>,
    val format: String,
    val periods: List<PeriodSlot> = emptyList(),
    val termStart: String? = null,
    val warning: String? = null,
    /** 不影响替换原课表的提醒。 */
    val note: String? = null,
)

object ExternalScheduleParser {
    const val MAX_BYTES = 2 * 1024 * 1024

    fun read(input: java.io.InputStream): ExternalSchedule {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES) { "文件最多支持 2 MB" }
            output.write(buffer, 0, count)
        }
        return parse(output.toString("UTF-8"))
    }

    fun officialUrl(raw: String): String {
        if (SchoolDirectory.knownUrl(raw.trim())) return raw.trim()
        val uri = try { URI(raw.trim()) } catch (_: Exception) { error("请填写学校官方教务的完整 HTTPS 地址") }
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) {
            "请填写学校官方教务的 HTTPS 地址，不要在地址里填写账号密码"
        }
        val sensitive = setOf("password", "passwd", "token", "access_token", "refresh_token", "ticket", "session", "sessionid", "secret", "code")
        require((uri.rawQuery.orEmpty() + "&" + uri.rawFragment.orEmpty().substringAfterLast('?')).split('&').none {
            java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8").lowercase() in sensitive
        }) { "请填写学校教务首页地址，不要使用含登录令牌的临时链接" }
        return uri.toASCIIString()
    }

    fun parse(payload: String): ExternalSchedule {
        val text = checkedText(payload)
        val wakeUp = WakeUpImport.parseAuto(text)
        val root = if (wakeUp == null && text.startsWith("{")) JSONObject(text) else null
        if (root?.has("courses") == true && !UrpParser.isExport(root)) return shiguang(root)
        val result = wakeUp ?: ScheduleParsers.parseAuto(text)
        return externalCourses(result, wakeUp?.message ?: "未识别到课程。可导入 WakeUp 备份或 CSV、拾光单课表 JSON、正方／金智／URP 课表 JSON 或教务 HTML 课表。")
    }

    internal fun parsePage(payload: String, parse: (String) -> ScheduleParsers.ParseResult): ExternalSchedule {
        val result = parse(checkedText(payload))
        return externalCourses(result, result.message)
    }

    private fun checkedText(payload: String): String {
        require(payload.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "文件最多支持 2 MB" }
        return payload.removePrefix("\uFEFF").trim().also { require(it.isNotEmpty()) { "文件内容为空" } }
    }

    private fun externalCourses(result: ScheduleParsers.ParseResult, emptyMessage: String): ExternalSchedule {
        require(result.courses.isNotEmpty()) { emptyMessage }
        require(result.courses.size <= 2000) { "一次最多导入 2000 条课程" }
        result.courses.forEachIndexed { index, course -> validate(course, index) }
        return ExternalSchedule(result.courses.map { it.copy(source = "school_import") }, result.format, result.periods, warning = result.warning)
    }

    private fun shiguang(root: JSONObject): ExternalSchedule {
        require(root.optJSONObject("comboSchedule")?.optJSONArray("publicSchedules")?.length().let { it == null || it == 0 }) {
            "这份课表使用分季节组合作息，暂不能完整转换。请导出固定作息课表。"
        }
        val rows = root.getJSONArray("courses")
        require(rows.length() in 1..2000) { "课表需包含 1–2000 条课程" }
        val courses = (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            require(!row.optBoolean("isCustomTime", false)) { "第 ${index + 1} 条使用自定义时刻，请先转换为节次课表" }
            val weekArray = row.getJSONArray("weeks")
            val weeks = (0 until weekArray.length()).map { weekArray.get(it).toString().toIntOrNull()
                ?: error("第 ${index + 1} 条的周次必须是整数") }.distinct().sorted()
            require(weeks.isNotEmpty() && weeks.all { it in 1..60 }) { "第 ${index + 1} 条周次无效，请确认 1–60 周" }
            ParsedCourse(
                name = row.getString("name").trim(), teacher = optionalText(row, "teacher"),
                location = optionalText(row, "position"), weekday = integer(row, "day"),
                startPeriod = integer(row, "startSection"), endPeriod = integer(row, "endSection"),
                startWeek = weeks.first(), endWeek = weeks.last(), weeks = weeks,
                source = if (root.optBoolean("tongluExample", false)) "demo" else "school_import",
            ).also { validate(it, index) }
        }
        val slots = root.optJSONArray("timeSlots")?.let { array ->
            (0 until array.length()).map { i ->
                val row = array.getJSONObject(i)
                PeriodSlot(integer(row, "number"), row.getString("startTime"), row.getString("endTime"))
            }.sortedBy { it.period }
        }.orEmpty()
        checkSlots(slots, courses)
        val date = root.optJSONObject("config")?.optString("semesterStartDate")?.takeIf { it.isNotBlank() && it != "null" }
        if (date != null) require(runCatching { LocalDate.parse(date) }.isSuccess) { "开学日期无效，需为 YYYY-MM-DD" }
        return ExternalSchedule(courses, "拾光课表 JSON", slots, date)
    }

    private fun checkSlots(slots: List<PeriodSlot>, courses: List<ParsedCourse>) {
        if (slots.isEmpty()) return
        require(slots.size <= 30 && slots.map { it.period } == (1..slots.size).toList()) { "作息节次需从 1 开始连续排列，最多 30 节" }
        slots.forEach { require(PeriodTable.isValidHhmm(it.start) && PeriodTable.isValidHhmm(it.end) &&
            PeriodTable.parseMinutes(it.end) > PeriodTable.parseMinutes(it.start)) { "第 ${it.period} 节作息时间无效" } }
        require(slots.zipWithNext().all { (a, b) -> PeriodTable.parseMinutes(a.end) <= PeriodTable.parseMinutes(b.start) }) { "作息时间相互重叠，请先核对" }
        require(courses.all { it.endPeriod <= slots.size }) { "课程超出导出的作息范围，请核对文件" }
    }

    /**
     * 教务适配脚本读到的课表。和文件导入不同，个别记录不合规时跳过并说明，
     * 作息不完整时沿用当前作息，不让整份课表读不出来。
     */
    internal fun adapter(courseJson: String, slotJson: String?, configJson: String?): ExternalSchedule {
        val rows = JSONArray(checkedText(courseJson))
        require(rows.length() <= 2000) { "一次最多导入 2000 条课程" }
        var invalid = 0
        var withoutPeriods = 0
        var ownTime = 0
        val courses = (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index)
            val start = row?.let { number(it, "startSection") }
            val end = row?.let { number(it, "endSection") }
            if (row != null && row.optBoolean("isCustomTime") && (start == null || end == null)) {
                withoutPeriods++
                return@mapNotNull null
            }
            val weekArray = row?.optJSONArray("weeks") ?: JSONArray()
            val weeks = (0 until weekArray.length()).mapNotNull { weekArray.opt(it)?.toString()?.toIntOrNull() }
                .filter { it in 1..60 }.distinct().sorted()
            val course = if (row == null || start == null || end == null || weeks.isEmpty()) null else ParsedCourse(
                name = row.optString("name").trim(), teacher = knownText(row, "teacher"), location = knownText(row, "position"),
                weekday = number(row, "day") ?: 0, startPeriod = start, endPeriod = end,
                startWeek = weeks.first(), endWeek = weeks.last(), weeks = weeks, source = "school_import",
            )
            val valid = course?.takeIf { runCatching { validate(it, index) }.isSuccess }
            if (valid == null) invalid++ else if (row?.optBoolean("isCustomTime") == true) ownTime++
            valid
        }.distinct()
        require(courses.isNotEmpty()) { "没有读到课程，请确认所选学期有课" }
        val slots = slotJson?.let { json ->
            runCatching {
                val array = JSONArray(json)
                (0 until array.length()).map { i ->
                    val row = array.getJSONObject(i)
                    PeriodSlot(integer(row, "number"), clock(row, "startTime"), clock(row, "endTime"))
                }.sortedBy { it.period }.also { checkSlots(it, courses) }
            }.getOrNull()
        }.orEmpty()
        val date = configJson?.let { runCatching { JSONObject(it) }.getOrNull() }?.let { optionalText(it, "semesterStartDate") }
            ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
        return ExternalSchedule(
            courses, "学校教务", slots, date,
            warning = "有 $invalid 条课程信息不完整，没有导入，请对照教务核对。".takeIf { invalid > 0 },
            note = listOfNotNull(
                "有 $withoutPeriods 条安排没有节次（比如考试），没有导入。".takeIf { withoutPeriods > 0 },
                "有 $ownTime 条课程的上课时间和作息表不同，请核对。".takeIf { ownTime > 0 },
            ).joinToString("\n").ifEmpty { null },
        )
    }

    private fun number(row: JSONObject, key: String): Int? = row.opt(key)?.toString()?.toIntOrNull()

    private fun clock(row: JSONObject, key: String): String = row.getString(key).trim().take(5).padStart(5, '0')

    /** 脚本用这些字样表示没有数据，不能当成真的教师或教室。 */
    private fun knownText(row: JSONObject, key: String): String? =
        optionalText(row, key)?.takeIf { it !in setOf("未知", "未知教师", "未知地点", "待定", "未排地点") }

    private fun validate(course: ParsedCourse, index: Int) {
        require(course.name.isNotBlank() && course.name.length <= 200 && course.weekday in 1..7 &&
            course.startPeriod in 1..30 && course.endPeriod in course.startPeriod..30 &&
            course.startWeek in 1..60 && course.endWeek in course.startWeek..60) { "第 ${index + 1} 条课程的名称、星期、节次或周次无效" }
    }

    private fun integer(row: JSONObject, key: String): Int = row.get(key).toString().toIntOrNull()
        ?: error("$key 必须是整数")
    private fun optionalText(row: JSONObject, key: String): String? =
        if (row.isNull(key)) null else row.optString(key).trim().takeIf { it.isNotBlank() }
}
