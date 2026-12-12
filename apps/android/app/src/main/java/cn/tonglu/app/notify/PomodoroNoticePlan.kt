package cn.tonglu.app.notify

internal data class PomodoroNoticePlan(val showLegacy: Boolean, val alertStage: Boolean)

internal fun pomodoroNoticePlan(islandPublished: Boolean, alert: Boolean): PomodoroNoticePlan =
    PomodoroNoticePlan(showLegacy = !islandPublished, alertStage = alert)
