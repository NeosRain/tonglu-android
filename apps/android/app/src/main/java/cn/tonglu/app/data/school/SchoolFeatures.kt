package cn.tonglu.app.data.school

import cn.tonglu.app.data.CampusServices

internal enum class SchoolFeature(val key: String, val title: String) {
    JW("jw", "教务导入"), SCORE("score", "成绩"), CLASSROOM("classroom", "空教室"),
    MAP("map", "校园地图"), SITE("site", "校园网站"),
}

internal enum class SchoolFeatureAvailability(val label: String?) {
    AVAILABLE(null), REQUEST("即将支持"), WAITING("学校待确认");

    val canOpen: Boolean get() = this == AVAILABLE
}

internal fun activeSchool(home: SchoolInfo?, viewed: SchoolInfo?): SchoolInfo? = viewed ?: home

internal fun SchoolInfo?.usesLiaodongData(): Boolean = this?.name == CampusServices.LEGACY_SCHOOL_NAME

internal fun SchoolInfo?.featureAvailability(feature: SchoolFeature): SchoolFeatureAvailability =
    when {
        feature == SchoolFeature.SITE -> if (hasCampusSites()) SchoolFeatureAvailability.AVAILABLE else SchoolFeatureAvailability.REQUEST
        this?.features?.contains(feature.key) ?: usesLiaodongData() -> SchoolFeatureAvailability.AVAILABLE
        else -> SchoolFeatureAvailability.REQUEST
    }

internal fun SchoolInfo?.hasCampusSites(): Boolean =
    this != null && usesLiaodongData() && features?.contains(SchoolFeature.SITE.key) == true

internal object TimetableFallback {
    const val manualLabel = "手动添加"
    const val wakeUpLabel = "从 WakeUp 导入"
    const val requestLabel = "你们学校还没接入教务，帮我们适配 →"
}

internal fun SchoolInfo?.timetableFallback(): TimetableFallback? =
    TimetableFallback.takeIf { featureAvailability(SchoolFeature.JW) == SchoolFeatureAvailability.REQUEST }

data class SubmitSchoolRequest(val feature: String, val jwUrl: String?, val note: String?)
data class SchoolRequestReceipt(val message: String)
