package cn.tonglu.app.data.coursebank

internal data class ScheduleBank(val name: String, val info: CourseBankInfo, val downloaded: Boolean, val local: Boolean) {
    val label: String get() = when {
        downloaded -> "✓ 已下载"
        local -> "本机已有 · ${info.count} 题可下"
        else -> "${info.count} 题"
    }
}

internal data class ScheduleBanks(val rows: List<ScheduleBank>, val missing: List<String>)

internal fun scheduleBanks(schedule: List<String>, banks: List<CourseBankInfo>,
                           downloadedIds: (String) -> Set<String>): ScheduleBanks {
    // 服务端按推荐顺序返回，旧版本没有 status。
    val first = banks.filter { it.status == "PUBLISHED" || it.status == null }
        .distinctBy { courseKeyOf(it.courseName) }.associateBy { courseKeyOf(it.courseName) }
    val (available, missing) = schedule.distinctBy(::courseKeyOf).partition { courseKeyOf(it) in first }
    return ScheduleBanks(available.map { name ->
        val ids = downloadedIds(name)
        ScheduleBank(name, first.getValue(courseKeyOf(name)), ids.any { !it.startsWith("local:") },
            ids.any { it.startsWith("local:") })
    }, missing)
}
