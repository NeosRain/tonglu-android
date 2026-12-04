package cn.tonglu.app.data.campus

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal object ChsiPageReader {
    private const val TITLE = "教育部学籍在线验证报告"
    private const val HEADINGS = "h1, h2, h3, h4, #bgmc, .report-title"
    private const val ROOTS = "#report, #bg, #resultTable, .report, .report-content, .report-wrap, main"
    private val challenge = Regex("请输入(?:图形|图片|短信|手机)?验证码|安全验证|访问验证|人机验证|滑动验证|验证码无效|验证码错误")
    private val dayPattern = Regex("""(?:至\s*)?(\d{4})[-/.年](\d{1,2})[-/.月](\d{1,2})日?""")
    private val labels = linkedMapOf(
        "name" to listOf("姓名"),
        "school" to listOf("学校", "学校名称", "院校", "院校名称"),
        "college" to listOf("学院", "院系", "分院"),
        "major" to listOf("专业", "专业名称"),
        "level" to listOf("层次", "学历层次"),
        "status" to listOf("学籍状态"),
        "enrolledOn" to listOf("入学日期", "入学时间"),
        "graduationOn" to listOf("预计毕业日期", "预计毕业时间", "预计毕业"),
        "updatedOn" to listOf("报告更新日期", "报告更新时间", "更新日期"),
        "validUntil" to listOf("报告有效期", "报告有效期至", "报告有效期截止日期", "有效期", "有效期至", "有效期截止日期"),
        "reportCode" to listOf("在线验证码"),
    )
    val displayLabels = linkedMapOf(
        "name" to "姓名", "school" to "学校", "college" to "学院", "major" to "专业",
        "level" to "层次", "status" to "学籍状态", "enrolledOn" to "入学日期", "graduationOn" to "预计毕业日期",
        "updatedOn" to "报告更新日期", "validUntil" to "报告有效期至", "reportCode" to "在线验证码",
    )

    // 只读取报告节点及其位置，不注册 JS Bridge，也不改动学信网 DOM。
    val readScript = """
        (() => {
            const title = /^(?:$TITLE|学籍在线验证报告)$/;
            if (location.protocol !== 'https:' || !/(^|\.)chsi\.com\.cn$/.test(location.hostname)) return null;
            const heading = [...document.querySelectorAll('$HEADINGS')]
                .find(el => title.test(el.innerText.trim()));
            if (!heading && !title.test(document.title.trim())) return null;
            const roots = [...document.querySelectorAll('$ROOTS')];
            const hasFields = el => el.innerText.includes('学籍状态') && el.innerText.includes('在线验证码');
            const report = (heading && roots.find(el => el.contains(heading) && hasFields(el))) || roots.find(hasFields);
            if (!report || report.outerHTML.length > 250000 || [...report.querySelectorAll('img')].some(
                image => image.getBoundingClientRect().width > 0 && (!image.complete || image.naturalWidth === 0)
            )) return null;
            const rect = report.getBoundingClientRect();
            return { html: '<main>' + report.outerHTML + '</main>', title: document.title,
                left: rect.left + window.scrollX, top: rect.top + window.scrollY,
                right: rect.right + window.scrollX, bottom: rect.bottom + window.scrollY,
                viewportWidth: window.innerWidth };
        })()
    """.trimIndent()

    fun parse(html: String, pageTitle: String = ""): Map<String, String>? {
        val doc = Jsoup.parse(html)
        val report = doc.select(ROOTS).firstOrNull { root ->
            root.text().contains("学籍状态") && root.text().contains("在线验证码")
        } ?: return null
        if ((doc.select(HEADINGS).map(Element::text) + doc.title() + pageTitle).none {
                it.trim() == TITLE || it.trim() == "学籍在线验证报告"
            } || challenge.containsMatchIn(report.text())) return null

        val pairs = mutableListOf<Pair<String, String>>()
        report.select("tr").forEach { row ->
            row.children().filter { it.normalName() in listOf("th", "td") }.chunked(2).forEach { cells ->
                if (cells.size == 2) pairs += cells[0].text() to cells[1].text()
            }
        }
        report.select("dt").forEach { label ->
            label.nextElementSibling()?.takeIf { it.normalName() == "dd" }?.let { pairs += label.text() to it.text() }
        }
        report.select("li, p, div").filter { it.children().none { child -> child.isBlock } }.forEach {
            val text = it.text()
            val separator = text.indexOfFirst { char -> char == '：' || char == ':' }
            if (separator > 0) pairs += text.substring(0, separator) to text.substring(separator + 1)
        }
        val fields = labels.mapNotNull { (key, aliases) ->
            val value = pairs.filter { (label, _) -> label.trim().trimEnd('：', ':') in aliases }
                .map { it.second.trim() }.distinct().singleOrNull()?.takeIf { it.isNotBlank() && it.length <= 120 }
                ?: return@mapNotNull null
            val normalized = if (key in listOf("enrolledOn", "graduationOn", "updatedOn", "validUntil")) normalizeDate(value) else value
            normalized?.let { key to it }
        }.toMap()
        return fields.takeIf { it.keys.containsAll(listOf("school", "status", "reportCode")) }
    }

    private fun normalizeDate(value: String): String? {
        val (_, year, month, day) = dayPattern.matchEntire(value)?.groupValues ?: return null
        val date = "$year-${month.padStart(2, '0')}-${day.padStart(2, '0')}"
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val position = ParsePosition(0)
        return date.takeIf { formatter.parse(date, position) != null && position.index == date.length }
    }
}
