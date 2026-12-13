package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ExternalScheduleParser
import cn.tonglu.app.data.ScheduleParsers
import org.jsoup.Jsoup

internal class JwImportPlan(rawUrl: String, val jwSystem: String?) {
    val url = ExternalScheduleParser.officialUrl(rawUrl)

    fun parse(payload: String) = ExternalScheduleParser.parsePage(payload) { page ->
        // WebView 抓取直接显示的 JSON 文档时，正文装在 pre 里。
        val export = if (page.startsWith('<') && page.contains("<pre", ignoreCase = true)) {
            Jsoup.parse(page).body().children().singleOrNull()?.takeIf { it.normalName() == "pre" }
                ?.wholeText()?.trim()?.takeIf { it.startsWith('{') || it.startsWith('[') }
        } else null
        ScheduleParsers.parseJw(export ?: page, jwSystem)
    }
}
