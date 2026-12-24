package cn.tonglu.app.data

data class CampusIdentityDto(
    val schoolName: String,
    val campusEmailDomains: List<String>,
    val emailAvailable: Boolean,
    val manualAvailable: Boolean,
    val email: String?,
    val emailAssociated: Boolean,
    val studentVerified: Boolean,
    val validUntil: String?,
    val applications: List<CampusApplicationDto>,
    /** 服务器是否要求认证后才能发布。旧服务端不返回，按不要求处理。 */
    val publishRequiresVerification: Boolean = false,
) {
    fun summary(): String = when {
        studentVerified -> "$schoolName · 在读身份已核验"
        applications.any { it.status == "PENDING" } -> "正在审核"
        else -> "还没有认证"
    }
}

data class CampusApplicationDto(
    val id: String,
    val schoolName: String,
    val method: String,
    val status: String,
    val decision: String?,
    val reviewedAt: String?,
    val validUntil: String?,
    val createdAt: String,
) {
    fun statusLabel(): String = when (status) {
        "PENDING" -> "待审核"
        "APPROVED" -> if (verificationExpired(validUntil)) "已到期 · 待复核" else "已通过"
        "REJECTED" -> "未通过"
        "WITHDRAWN" -> "已撤回"
        "REVOKED" -> "已撤销"
        else -> "状态待更新"
    }
}

fun campusMethodLabel(method: String): String = when (method) {
    "CHSI" -> "学信网报告"
    "STUDENT_CARD" -> "学生证 / 校园卡照片"
    else -> "人工认证"
}

data class StaffCampusApplicationDto(
    val id: String,
    val schoolName: String,
    val method: String,
    val applicantName: String?,
    val reportCode: String?,
    val note: String?,
    val autoScreen: CampusAutoScreenDto?,
    val materialCount: Int,
    val selfApplication: Boolean,
    val canReview: Boolean,
    val createdAt: String,
    val user: Applicant,
    val status: String = "PENDING",
    val sampled: Boolean = false,
    val chsiClient: Boolean = false,
    val clientExtract: CampusClientExtractDto? = null,
) {
    data class Applicant(val username: String, val displayName: String?)
}

data class CampusClientExtractDto(val fields: Map<String, String>, val readAt: String, val appVersion: String)

data class CampusAutoScreenDto(
    val reason: String?,
    val message: String?,
    val notAutoReason: String?,
    val verdict: String?,
    val fields: Fields?,
) {
    data class Fields(val name: String?, val school: String?, val status: String?, val validUntil: String?)

    fun summary() = reason ?: notAutoReason ?: message ?: verdict
}

data class CampusPreviewDto(val index: Int, val token: String)
data class CampusReviewRequest(
    val status: String,
    val decision: String,
    val evidenceChecked: Boolean? = null,
    val selfReviewConfirmed: Boolean? = null,
)

data class EmailCodeRequest(val email: String, val purpose: String = "BIND_EMAIL")
data class EmailCodeResponse(val sent: Boolean, val expiresInSeconds: Int)
data class BindEmailRequest(val email: String, val code: String)

private fun verificationExpired(value: String?): Boolean = runCatching {
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    value != null && (formatter.parse(value)?.time ?: Long.MAX_VALUE) <= System.currentTimeMillis()
}.getOrDefault(false)
