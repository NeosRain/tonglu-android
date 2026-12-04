package cn.tonglu.app.data

/** Editing one course keeps its identity, import origin and reminder references. */
internal fun editedCourse(before: CourseDto, request: CreateCourseRequest): CourseDto {
    require(request.name.isNotBlank() && request.name.trim().length<=40) { "课程名称需为1–40字" }
    require(request.weekday in 1..7 && request.startPeriod in 1..request.endPeriod && request.endPeriod<=30) { "课程节次无效" }
    require(request.startWeek in 1..request.endWeek && request.endWeek<=40) { "课程周次需在1–40周内" }
    require(request.weeks.all { it in request.startWeek..request.endWeek }) { "具体周次超出课程范围" }
    return before.copy(name=request.name.trim(),teacher=request.teacher?.trim()?.ifBlank { null },
        location=request.location?.trim()?.ifBlank { null },weekday=request.weekday,startPeriod=request.startPeriod,
        endPeriod=request.endPeriod,startWeek=request.startWeek,endWeek=request.endWeek,weeks=request.weeks.distinct().sorted())
}

internal enum class CourseDeleteScope(val label: String) {
    SelectedWeek("仅本周"),
    SelectedWeekAndLater("本周及以后"),
    AllWeeks("所有周"),
}

internal data class CourseDeletion(val before: CourseDto, val remaining: CourseDto?) {
    fun applyTo(courses: List<CourseDto>): List<CourseDto>? = replace(courses, before, remaining)

    fun undoIn(courses: List<CourseDto>): List<CourseDto>? = replace(courses, remaining, before)

    private fun replace(courses: List<CourseDto>, expected: CourseDto?, replacement: CourseDto?): List<CourseDto>? {
        val index = courses.indexOfFirst { it.id == before.id }
        if (courses.getOrNull(index) != expected) return null
        return courses.toMutableList().apply {
            when {
                replacement == null -> removeAt(index)
                index < 0 -> add(replacement)
                else -> set(index, replacement)
            }
        }
    }
}

internal fun CourseDto.deletion(scope: CourseDeleteScope, week: Int?): CourseDeletion {
    if (scope == CourseDeleteScope.AllWeeks) return CourseDeletion(this, null)
    require(week != null && activeInWeek(week))
    val remaining = (weeks.ifEmpty { (startWeek..endWeek).toList() }).distinct().sorted().filter {
        when (scope) {
            CourseDeleteScope.SelectedWeek -> it != week
            CourseDeleteScope.SelectedWeekAndLater -> it < week
            CourseDeleteScope.AllWeeks -> false
        }
    }
    val updated = if (remaining.isEmpty()) null else copy(
        startWeek = remaining.first(),
        endWeek = remaining.last(),
        weeks = if (weeks.isEmpty() && remaining.size == remaining.last() - remaining.first() + 1) emptyList() else remaining,
    )
    return CourseDeletion(this, updated)
}
