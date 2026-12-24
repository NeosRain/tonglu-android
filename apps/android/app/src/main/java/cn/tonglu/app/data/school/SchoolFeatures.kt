package cn.tonglu.app.data.school

import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.SchoolDirectory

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
        // 教务入口和读取脚本随安装包提供，不等后台逐校开通。
        feature == SchoolFeature.JW && SchoolDirectory.find(this?.name) != null -> SchoolFeatureAvailability.AVAILABLE
        this?.features?.contains(feature.key) ?: usesLiaodongData() -> SchoolFeatureAvailability.AVAILABLE
        else -> SchoolFeatureAvailability.REQUEST
    }

internal fun SchoolInfo?.hasCampusSites(): Boolean =
    this != null && usesLiaodongData() && features?.contains(SchoolFeature.SITE.key) == true

/** 首页空课表面板的按钮。 */
internal enum class TimetableStart(val label: String) {
    PICK_SCHOOL("选择学校"), JW("从教务导入"), FILE("从其他课表导入"), MANUAL("手动添加"), REQUEST("帮我们适配教务"),
}

internal data class TimetableEmptyGuide(val hint: String, val main: TimetableStart, val others: List<TimetableStart>)

internal fun SchoolInfo?.timetableEmptyGuide(): TimetableEmptyGuide = when {
    this == null -> TimetableEmptyGuide("选好学校，就能看看能不能从教务导入", TimetableStart.PICK_SCHOOL,
        listOf(TimetableStart.MANUAL, TimetableStart.FILE))
    featureAvailability(SchoolFeature.JW).canOpen -> TimetableEmptyGuide("登录学校教务，课程自动填好", TimetableStart.JW,
        listOf(TimetableStart.MANUAL, TimetableStart.FILE))
    else -> TimetableEmptyGuide("学校教务还没接入，先用下面的方式添加", TimetableStart.FILE,
        listOf(TimetableStart.MANUAL, TimetableStart.REQUEST))
}

data class SubmitSchoolRequest(val feature: String, val jwUrl: String?, val note: String?)
data class SchoolRequestReceipt(val message: String)
