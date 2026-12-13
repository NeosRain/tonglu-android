package cn.tonglu.app.data.school

import java.text.Collator
import java.util.Locale

data class SchoolBadge(val id: String, val name: String, val shortName: String? = null)
data class SchoolCampus(val id: String, val name: String, val city: String = "", val district: String? = null)

data class SchoolInfo(
    val id: String,
    val name: String,
    val city: String,
    val shortName: String? = null,
    val aliases: List<String> = emptyList(),
    val campuses: List<SchoolCampus> = emptyList(),
    val cluster: String? = null,
    val jwUrl: String? = null,
    val jwSystem: String? = null,
    val features: List<String>? = null,
) {
    internal val needsCampusChoice: Boolean get() = campuses.size > 1
}

data class SchoolCity(val city: String, val schools: List<SchoolInfo>)

data class SchoolAssignment(
    val school: SchoolInfo? = null,
    val campus: SchoolCampus? = null,
    val schoolLockedAt: String? = null,
    val chsiVerified: Boolean = false,
)

data class SetSchoolRequest(val schoolId: String, val campusId: String? = null)

internal enum class CommunityScope(val label: String, val query: String) {
    SCHOOL("本校", "school"), PROVINCE("辽宁", "province"),
}

internal fun groupSchools(schools: List<SchoolInfo>, search: String): List<SchoolCity> {
    val query = search.trim()
    val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
    return schools.filter { school ->
        (listOfNotNull(school.name, school.shortName) + school.aliases).any { it.contains(query, ignoreCase = true) }
    }.groupBy { it.city }.toSortedMap(collator).map { (city, matches) ->
        SchoolCity(city, matches.sortedWith { a, b -> collator.compare(a.name, b.name) })
    }
}

internal fun isSchoolVisitor(homeId: String?, browsedId: String?): Boolean = browsedId != null && browsedId != homeId

internal fun schoolPostRestriction(homeId: String?, browsedId: String?): String? =
    "只能在本校发帖".takeIf { isSchoolVisitor(homeId, browsedId) }

internal fun rememberSchoolVisit(history: List<String>, id: String): List<String> =
    (listOf(id) + history.filterNot { it == id }).take(5)

internal fun defaultCommunityScope(schoolId: String?): CommunityScope =
    if (schoolId == null) CommunityScope.PROVINCE else CommunityScope.SCHOOL

internal fun postSchoolLabel(homeId: String?, badge: SchoolBadge?): String? =
    badge?.takeIf { it.id != homeId }?.let { it.shortName?.takeIf(String::isNotBlank) ?: it.name }
