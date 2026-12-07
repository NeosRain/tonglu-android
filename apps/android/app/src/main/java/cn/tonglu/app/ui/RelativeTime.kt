package cn.tonglu.app.ui

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** 服务端 ISO8601 时间；详情和信息流沿用原日期格式，浏览历史使用短日期。 */
internal fun relativeIsoTime(
    iso: String?,
    compactDate: Boolean = false,
    now: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    if (iso.isNullOrBlank()) return ""
    val millis = parseIso(iso) ?: return iso
    val diff = now - millis
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        compactDate -> compactPostDate(millis, now, timeZone)
        diff < 7 * 86_400_000L -> "${diff / 86_400_000L} 天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply { this.timeZone = timeZone }.format(Date(millis))
    }
}

private fun compactPostDate(millis: Long, now: Long, timeZone: TimeZone): String {
    val yesterday = Calendar.getInstance(timeZone).apply {
        timeInMillis = now
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val date = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
    return if (date.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        date.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    ) "昨天" else SimpleDateFormat("M-d", Locale.CHINA).apply { this.timeZone = timeZone }.format(Date(millis))
}

private fun parseIso(iso: String): Long? {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(iso)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}
