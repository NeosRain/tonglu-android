package cn.tonglu.app.ui.home

import cn.tonglu.app.data.coursebank.ScheduleBank

/** 首页「开始使用」最后一步：按课表找题库。 */
internal sealed interface BankStep {
    /** 还没有课表，或者正在找。 */
    data object Waiting : BankStep
    data object NeedLogin : BankStep
    data class Failed(val reason: String) : BankStep
    data class Found(val rows: List<ScheduleBank>) : BankStep {
        val pending: List<ScheduleBank> get() = rows.filterNot { it.downloaded }
    }
}

internal data class StartGuide(val school: Boolean, val timetable: Boolean, val banks: BankStep) {
    val banksDone: Boolean get() = timetable && banks is BankStep.Found && banks.pending.isEmpty()
    val done: Int get() = listOf(school, timetable, banksDone).count { it }
    val finished: Boolean get() = done == 3
}
