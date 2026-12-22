package cn.tonglu.app.ui.tools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import cn.tonglu.app.data.CampusService
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.ServiceGroup
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.hasCampusSites

internal enum class ToolGroup(val title: String) {
    Study("学习"), Life("生活"), Campus("校园"),
}

internal sealed interface ToolDestination {
    val id: String
    val schoolFeature: SchoolFeature?
        get() = when (this) {
            Page.ScheduleImport -> SchoolFeature.JW
            Page.Scores -> SchoolFeature.SCORE
            Page.EmptyClassroom -> SchoolFeature.CLASSROOM
            Page.CampusMap -> SchoolFeature.MAP
            Page.CampusWebsites -> SchoolFeature.SITE
            is Service -> if (service.group == ServiceGroup.TOOL) null else SchoolFeature.SITE
            else -> null
        }

    enum class Page(override val id: String) : ToolDestination {
        Exams("exam-calendar"), Competitions("competitions"), CampusMap("campus-map"),
        Library("library"), English("english"), Pomodoro("pomodoro"), AllTools("all-tools"),
        PersonalLibrary("personal-library"), ResumeReading("resume-reading"), CourseNotes("course-notes"),
        Questions("questions"), StudyPlan("study-plan"), Timetable("timetable"), CampusWebsites("campus-websites"),
        EmptyClassroom("empty-classroom"), ScheduleImport("schedule-import"), Scores("scores"),
    }

    data class Service(val service: CampusService) : ToolDestination {
        override val id: String get() = service.id
    }
}

internal data class ToolEntry(
    val destination: ToolDestination,
    val title: String,
    val icon: ImageVector,
    val group: ToolGroup,
    val tint: Color,
) {
    val id: String get() = destination.id
}

internal fun toolIconColor(tint: Color, dark: Boolean): Color =
    if (dark) tint.copy(red = tint.red * .9f, green = tint.green * .9f, blue = tint.blue * .9f) else tint

private val Blue = Color(0xFF3B82F6)
private val Amber = Color(0xFFF59E0B)
private val Sky = Color(0xFF0EA5E9)
private val Red = Color(0xFFEF4444)
private val Green = Color(0xFF10B981)
private val Indigo = Color(0xFF6366F1)
private val Violet = Color(0xFF8B5CF6)
private val Pink = Color(0xFFEC4899)
private val Teal = Color(0xFF14B8A6)

internal object ToolCatalog {
    val laboratoryTint = Color(0xFF64748B)
    val allTools = ToolEntry(ToolDestination.Page.AllTools, "全部", Icons.Outlined.Apps, ToolGroup.Campus, laboratoryTint)
    val classroom = ToolEntry(ToolDestination.Page.EmptyClassroom, "空教室", Icons.Outlined.MeetingRoom, ToolGroup.Campus, Indigo)
    fun classroomMatch(query: String): Boolean {
        val keyword = query.trim()
        return keyword.isNotEmpty() && (classroom.title.contains(keyword) || "找自习室".contains(keyword))
    }
    val campusWebsites = ToolEntry(
        ToolDestination.Page.CampusWebsites, "校园网站", Icons.Outlined.Language, ToolGroup.Campus, Teal,
    )
    val entries = listOf(
        ToolEntry(ToolDestination.Page.Exams, "考试日历", Icons.Outlined.CalendarToday, ToolGroup.Study, Blue),
        ToolEntry(ToolDestination.Page.Competitions, "竞赛", Icons.Outlined.EmojiEvents, ToolGroup.Study, Amber),
        ToolEntry(ToolDestination.Page.CampusMap, "校园地图", Icons.Outlined.Place, ToolGroup.Campus, Green),
    ) + listOf(
        CampusServices.all.first { it.id == CampusServices.BOOKS }.toTool(),
        ToolEntry(ToolDestination.Page.Library, "书库", Icons.Outlined.LocalLibrary, ToolGroup.Study, Green),
        ToolEntry(ToolDestination.Page.English, "英语", Icons.Outlined.Translate, ToolGroup.Study, Blue),
        ToolEntry(ToolDestination.Page.Questions, "刷题", Icons.Outlined.Quiz, ToolGroup.Study, Indigo),
        ToolEntry(ToolDestination.Page.StudyPlan, "学习计划", Icons.Outlined.EventNote, ToolGroup.Study, Amber),
        ToolEntry(ToolDestination.Page.CourseNotes, "课堂笔记", Icons.Outlined.EditNote, ToolGroup.Study, Pink),
        ToolEntry(ToolDestination.Page.Pomodoro, "番茄钟", Icons.Outlined.Timer, ToolGroup.Study, Red),
        classroom,
    ) + CampusServices.all.filter { it.id != CampusServices.BOOKS && it.group != ServiceGroup.CAMPUS }
        .map { it.toTool() } + listOf(
        campusWebsites,
        // 默认快捷入口取目录中最靠前的四项，新工具接在原有入口之后。
        ToolEntry(ToolDestination.Page.ScheduleImport, "教务导入", Icons.Outlined.School, ToolGroup.Campus, Violet),
        ToolEntry(ToolDestination.Page.Scores, "成绩", Icons.Outlined.Assessment, ToolGroup.Campus, Pink),
    )

    val websiteEntries = (CampusServices.inGroup(ServiceGroup.CAMPUS) + CampusServices.portal).map { it.toTool() }
    fun entriesFor(school: SchoolInfo?) = if (school.hasCampusSites()) entries else entries.filterNot {
        it.destination is ToolDestination.Service && it.destination.schoolFeature == SchoolFeature.SITE
    }

    fun homeSiteRequest(school: SchoolInfo?, shortcuts: List<ToolEntry>): ToolEntry? =
        campusWebsites.takeIf { !school.hasCampusSites() && it !in shortcuts }

    fun websitesFor(school: SchoolInfo?) = if (school.hasCampusSites()) websiteEntries else emptyList()

    const val maxShortcuts = 4
}

private fun CampusService.toTool(): ToolEntry {
    val group = when {
        id == CampusServices.DIARY_PLANS -> ToolGroup.Study
        this.group == ServiceGroup.CAMPUS -> ToolGroup.Campus
        else -> ToolGroup.Life
    }
    val icon = when (id) {
        // material-icons 1.7.8 的 Outlined.MenuBook 与 Filled.MenuBook 路径完全相同（实心），
        // 「全部工具」里像选了中的底栏图标；AutoStories 才是线性书，和其余入口一致。
        CampusServices.BOOKS -> Icons.Outlined.AutoStories
        // 「课堂笔记」已经用 EditNote，这里换灯泡避免两个入口一模一样。
        CampusServices.DIARY_PLANS -> Icons.Outlined.Lightbulb
        CampusServices.DIARY_HABITS -> Icons.Outlined.Checklist
        "localsend" -> Icons.Outlined.SwapHoriz
        "netdisk" -> Icons.Outlined.Cloud
        "portal" -> Icons.Outlined.Dashboard
        "jw", "teaching", "chaoxing" -> Icons.Outlined.School
        "lib" -> Icons.Outlined.Book
        "sc" -> Icons.Outlined.Flag
        "payment" -> Icons.Outlined.Bolt
        "career" -> Icons.Outlined.WorkOutline
        "logistics" -> Icons.Outlined.Build
        "school" -> Icons.Outlined.Language
        "admissions" -> Icons.Outlined.HowToReg
        "xg" -> Icons.Outlined.Groups
        "lab" -> Icons.Outlined.Science
        "psy" -> Icons.Outlined.FavoriteBorder
        else -> Icons.AutoMirrored.Outlined.Article
    }
    val tint = when (id) {
        CampusServices.BOOKS -> Color(0xFFF97316)
        CampusServices.DIARY_PLANS -> Violet
        CampusServices.DIARY_HABITS -> Red
        "localsend", "netdisk" -> Sky
        "payment" -> Color(0xFFF59E0C)
        else -> Teal
    }
    return ToolEntry(ToolDestination.Service(this), name, icon, group, tint)
}
