package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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

/** 查课表里哪些课有本校题库；[rows] 是按课程名联想的结果，单门课查询失败交给 [onFailure]。 */
internal suspend fun CourseBankApi.scheduleBankDetails(
    bearer: String?, schoolId: String?, schedule: List<String>, rows: List<CourseCount>, onFailure: (String, Exception) -> Unit,
): List<CourseBankInfo> = coroutineScope {
    // 联想只返回前 50 门，满页时还要查未命中的课。
    val listed = rows.mapTo(mutableSetOf()) { courseKeyOf(it.courseName) }
    val limit = Semaphore(4)
    schedule.filter { rows.size == 50 || courseKeyOf(it) in listed }.map { name ->
        async {
            limit.withPermit {
                try {
                    courseBanks(bearer, name, schoolId)
                } catch (e: Exception) {
                    onFailure(name, e)
                    emptyList()
                }
            }
        }
    }.awaitAll().flatten()
}

/** 任何一门查询失败都算失败：不能把没查到当成没有题库。 */
internal suspend fun CourseBankStore.findScheduleBanks(courses: List<String>, guestSchool: String?): ScheduleBanks {
    val names = courses.distinctBy(::courseKeyOf)
    val token = readBearer(guestSchool)
    val rows = api.bankCourses(token, "", guestSchool)
    val details = api.scheduleBankDetails(token, guestSchool, names, rows) { _, error -> throw error }
    return scheduleBanks(names, details, ::downloadedIds)
}
