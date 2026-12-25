package cn.tonglu.app.data.coursebank

import java.util.UUID

internal data class ExamAnswer(
    val selected: Set<Int> = emptySet(),
    val blanks: List<String> = emptyList(),
    val text: String = "",
    val rating: SelfRating? = null,
) {
    val answered get() = selected.isNotEmpty() || blanks.any { it.isNotBlank() } || text.isNotBlank()

    fun response(type: String): CourseResponse? = when (type) {
        "single", "multi" -> CourseResponse.Choice(selected)
        "judge" -> selected.singleOrNull()?.let { CourseResponse.Judge(it == 1) }
        "blank" -> CourseResponse.Blank(blanks)
        else -> rating?.let { CourseResponse.SelfRated(it) }
    }
}

internal data class ExamResult(
    val score: Double, val grades: Map<String, CourseGrade>, val byType: Map<String, Accuracy>,
) {
    val wrong get() = grades.filterValues { !it.correct }.keys
}

internal data class MockExam(
    val ids: List<String>, val deadline: Long, val attemptIds: Map<String, String>,
    val answers: Map<String, ExamAnswer> = emptyMap(), val submitted: Boolean = false,
) {
    companion object {
        fun start(questions: List<CourseQuestion>, now: Long): MockExam {
            val ids = questions.filter { it.gradable() }.shuffled().take(50).map { it.id }
            return MockExam(ids, now + 90 * 60_000L, ids.associateWith { UUID.randomUUID().toString() })
        }
    }

    fun remaining(now: Long) = (deadline - now).coerceAtLeast(0L)
    fun tick(now: Long) = if (!submitted && now >= deadline) submit() else this
    fun submit() = copy(submitted = true)

    fun answer(id: String, answer: ExamAnswer, now: Long): MockExam {
        if (submitted || now >= deadline) return tick(now)
        return copy(answers = if (answer.answered) answers + (id to answer) else answers - id)
    }

    fun rate(id: String, rating: SelfRating): MockExam {
        check(submitted)
        return copy(answers = answers + (id to (answers[id] ?: ExamAnswer()).copy(rating = rating)))
    }

    fun grade(questions: List<CourseQuestion>): ExamResult {
        check(submitted)
        val bank = questions.associateBy { it.id }
        val grades = ids.associateWith { id ->
            val q = bank.getValue(id)
            answers[id]?.response(q.type)?.let { CourseGrading.grade(q, it) } ?: CourseGrade(false, -1)
        }
        val points = grades.values.sumOf {
            when {
                it.correct -> 1.0
                it.selfRated && it.chosen == SelfRating.FUZZY.chosen -> 0.5
                else -> 0.0
            }
        }
        val types = ids.groupBy { bank.getValue(it).kind }.mapValues { (_, group) ->
            Accuracy(group.count { grades.getValue(it).correct }, group.size)
        }
        return ExamResult(points * 100 / ids.size, grades, types)
    }
}
