package cn.tonglu.app.ui.profile

import java.net.URLEncoder

private val chsiReportCodePattern = Regex("[0-9]{12}|[AX][A-Za-z0-9]{15}")

internal fun chsiReportUrl(code: String?): String? {
    if (code == null || !chsiReportCodePattern.matches(code)) return null
    val encoded = URLEncoder.encode(code.uppercase(), "UTF-8")
    return "https://www.chsi.com.cn/xlcx/bg.do?vcode=$encoded&srcid=bgcx"
}
