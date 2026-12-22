package cn.tonglu.app.ui.tools

import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.ui.tools.ToolDestination.Page

internal object ToolLab {
    data class Item(val id: String, val description: String)
    data class Group(val title: String, val items: List<Item>)

    val groups = listOf(
        Group("学习", listOf(
            Item(Page.Questions.id, "按课下载题库，回顾错题"),
            Item(Page.English.id, "背单词、练阅读、学每日例句"),
            Item(Page.Library.id, "查找教材和电子书"),
        )),
        Group("计划与效率", listOf(
            Item(Page.StudyPlan.id, "安排每天的学习任务"),
            Item(Page.Pomodoro.id, "分段计时，专注学习"),
            Item(CampusServices.DIARY_PLANS, "随手记下灵感和今日计划"),
            Item(Page.CourseNotes.id, "按课程记录文字、图片和录音"),
        )),
        Group("工具", listOf(
            Item("localsend", "手机和电脑在局域网内互传文件"),
        )),
    )
    val items = groups.flatMap { it.items }
    val labIds: Set<String> = items.mapTo(linkedSetOf()) { it.id }

    fun isClosed(id: String, enabled: Set<String>) = id in labIds && id !in enabled

    fun visibleTools(entries: List<ToolEntry>, enabled: Set<String>) =
        entries.filterNot { isClosed(it.id, enabled) }

    fun labItems(enabled: Set<String>) = items.filterNot { it.id in enabled }

    fun shortcuts(saved: Set<String>, enabled: Set<String>) =
        saved.filterNotTo(linkedSetOf()) { isClosed(it, enabled) }
}
