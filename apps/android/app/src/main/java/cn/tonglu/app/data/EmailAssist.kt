package cn.tonglu.app.data

/** 邮箱后缀补全与打错提醒。规则与网站 apps/web/utils/emailAssist.ts 一致，改动时一起改。 */
internal data class EmailAssist(
    /** 可补全的完整邮箱 */
    val options: List<String> = emptyList(),
    /** 疑似打错时，改正后的完整邮箱 */
    val fix: String? = null,
)

internal val EMAIL_DOMAINS = listOf(
    "qq.com", "163.com", "126.com", "gmail.com", "outlook.com", "foxmail.com",
    "yeah.net", "hotmail.com", "icloud.com", "sina.com", "139.com", "aliyun.com",
)

/** 真实存在、只是和常用后缀长得像，不提醒 */
private val REAL_LOOKALIKES = setOf("mail.com", "ymail.com", "email.com", "188.com", "sina.cn")

/** 这些顶级域不存在，只可能是 .com 打错 */
private val BROKEN_COM = Regex("\\.(con|cmo|ocm|comm|coom|vom|xom|cpm|cim|clm)$")
private val LOCAL_PART = Regex("[A-Za-z0-9_.+-]+")

/** 两个后缀是否只差一处：多一个、少一个、错一个，或相邻两个颠倒 */
private fun oneSlip(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    val i = a.commonPrefixWith(b).length
    return when {
        a.length > b.length -> a.drop(i + 1) == b.drop(i)
        a.length < b.length -> a.drop(i) == b.drop(i + 1)
        else -> a.drop(i + 1) == b.drop(i + 1) ||
            (a.getOrNull(i) == b.getOrNull(i + 1) && a.getOrNull(i + 1) == b.getOrNull(i) && a.drop(i + 2) == b.drop(i + 2))
    }
}

/** emailOnly 为 false 用于「用户名 / 邮箱」共用的输入框：输到 @ 才开始提示 */
internal fun emailAssist(raw: String, emailOnly: Boolean = true, domains: List<String> = EMAIL_DOMAINS): EmailAssist {
    val value = raw.trim()
    val hasAt = '@' in value
    val local = value.substringBefore('@')
    val domain = value.substringAfter('@', "").lowercase()
    if (!LOCAL_PART.matches(local) || '@' in domain) return EmailAssist()
    if (!hasAt && (!emailOnly || local.length < 3)) return EmailAssist()
    if (domain in domains || domain in REAL_LOOKALIKES) return EmailAssist()

    val options = domains.filter { it.startsWith(domain) }.take(4).map { "$local@$it" }
    if (options.isNotEmpty() || '.' !in domain) return EmailAssist(options)
    val repaired = domain.replace(BROKEN_COM, ".com")
    val target = domains.firstOrNull { it == repaired } ?: domains.firstOrNull { oneSlip(repaired, it) }
        ?: repaired.takeIf { it != domain }
    return EmailAssist(fix = target?.let { "$local@$it" })
}
