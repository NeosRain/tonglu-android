package cn.tonglu.app.ui

internal sealed interface ScheduleAutoSave {
    data class Wait(val untilMs: Long) : ScheduleAutoSave
    data object Save : ScheduleAutoSave
    data object Skip : ScheduleAutoSave
}

internal fun scheduleAutoSave(
    nowMs: Long,
    loginAtMs: Long,
    courseCount: Int,
    lastAcceptedAt: Long,
    metadataReady: Boolean,
    saved: Boolean,
): ScheduleAutoSave {
    if (saved || courseCount == 0) return ScheduleAutoSave.Skip
    val deadline = when {
        courseCount < 3 -> loginAtMs + 6_000
        metadataReady -> lastAcceptedAt + 600
        else -> lastAcceptedAt + 3_000
    }
    return if (nowMs < deadline) ScheduleAutoSave.Wait(deadline) else ScheduleAutoSave.Save
}
