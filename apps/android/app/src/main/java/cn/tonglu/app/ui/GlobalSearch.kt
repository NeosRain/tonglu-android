package cn.tonglu.app.ui

import kotlinx.coroutines.CancellationException

internal enum class SearchGroup(val label: String, val action: String) {
    Course("课程", "定位课表"), Room("教室", "查空位"), Teacher("老师", "定位课表"),
    Tool("工具", "打开"), Book("书", "看详情"), Post("帖", "看详情")
}

internal data class SearchItem(
    val group: SearchGroup, val id: String, val title: String, val subtitle: String = "", val location: String = "",
)

internal fun searchCourses(query: String, courses: List<SearchItem>): List<SearchItem> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val matches = courses.filter { it.title.contains(q, true) || it.subtitle.contains(q, true) || it.location.contains(q, true) }
    val teachers = matches.filter { it.subtitle.isNotBlank() }
        .map { SearchItem(SearchGroup.Teacher, it.id, it.subtitle, it.title) }
    return matches.distinctBy { it.title to it.subtitle } + teachers.distinctBy { it.title }
}

internal class SearchResults(local: List<SearchItem>, remote: List<SearchItem>?) {
    private val all = (local + remote.orEmpty()).groupBy { it.group }.toSortedMap()
    fun count(group: SearchGroup?) = if (group == null) all.values.sumOf { it.size } else all[group].orEmpty().size
    fun groups(group: SearchGroup?) = if (group == null) all else all.filterKeys { it == group }
}

internal fun addRecent(history: List<String>, query: String): List<String> {
    val q = query.trim()
    return if (q.isEmpty()) history else (listOf(q) + (history - q)).take(10)
}

internal suspend fun <T> loadSearchGroup(onFailure: (Exception) -> Unit, load: suspend () -> T): T? = try {
    load()
} catch (cancel: CancellationException) {
    throw cancel
} catch (error: Exception) {
    onFailure(error)
    null
}
