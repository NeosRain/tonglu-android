package cn.tonglu.app.notify

import cn.tonglu.app.data.focus.PomodoroState

internal const val POMODORO_REFRESH_INTERVAL_MS = 60_000L

/** 下一次静默刷新实时通知的单调时钟时刻；非运行中或已到阶段截止时返回 null。 */
internal fun nextPomodoroRefresh(state: PomodoroState?, elapsed: Long): Long? {
    val running = state?.takeIf { it.running } ?: return null
    val next = minOf(elapsed + POMODORO_REFRESH_INTERVAL_MS, running.deadlineElapsed)
    return next.takeIf { it > elapsed }
}
