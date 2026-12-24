package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ExternalSchedule
import cn.tonglu.app.data.ExternalScheduleParser
import cn.tonglu.app.data.ScheduleParsers
import org.jsoup.Jsoup

internal class JwImportPlan(rawUrl: String, val jwSystem: String?) {
    val url = ExternalScheduleParser.officialUrl(rawUrl)

    /** 网页可能带着几个子框架，取读出课程最多的那一页。 */
    fun parse(payload: String): ExternalSchedule {
        val pages = payload.split(JW_FRAME_SEPARATOR).filter(String::isNotBlank)
        if (pages.size <= 1) return parsePage(payload)
        val results = pages.map { runCatching { parsePage(it) } }
        return results.mapNotNull { it.getOrNull() }.maxByOrNull { it.courses.size } ?: results.first().getOrThrow()
    }

    private fun parsePage(payload: String) = ExternalScheduleParser.parsePage(payload) { page ->
        // WebView 抓取直接显示的 JSON 文档时，正文装在 pre 里。
        val export = if (page.startsWith('<') && page.contains("<pre", ignoreCase = true)) {
            Jsoup.parse(page).body().children().singleOrNull()?.takeIf { it.normalName() == "pre" }
                ?.wholeText()?.trim()?.takeIf { it.startsWith('{') || it.startsWith('[') }
        } else null
        ScheduleParsers.parseJw(export ?: page, jwSystem)
    }
}
