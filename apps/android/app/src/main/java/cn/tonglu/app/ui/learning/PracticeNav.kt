package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.Accuracy
import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.coursebank.courseTypes
import cn.tonglu.app.data.listening.QuestionAttempt

internal enum class PracticeFilter(val title: String) {
    All("全部"), Unanswered("未做"), Wrong("做错")
}

internal data class PracticeRow(val type: String, val prompt: String)

internal fun CourseQuestion.practiceRow() =
    PracticeRow(courseTypes[type] ?: "未知", prompt.lineSequence().joinToString(""))

internal data class PracticeRound(
    val questions: List<CourseQuestion>,
    val index: Int = 0,
    val answers: Map<String, QuestionAttempt> = emptyMap(),
) {
    fun restart() = PracticeRound(questions)

    /** 这一轮有的题型和当前范围内的题数，按固定顺序。 */
    fun typeCounts(filter: PracticeFilter): Map<String, Int> = courseTypes.keys
        .filter { key -> questions.any { it.type == key } }.associateWith { numbers(filter, it).size }

    fun numbers(filter: PracticeFilter, type: String? = null) = questions.mapIndexedNotNull { i, q ->
        val matches = when (filter) {
            PracticeFilter.All -> true
            PracticeFilter.Unanswered -> q.id !in answers
            PracticeFilter.Wrong -> answers[q.id]?.correct == false
        }
        if (matches && (type == null || q.type == type)) i + 1 else null
    }

    val accuracy get() = Accuracy(answers.values.count { it.correct }, answers.size)
    val byType get() = questions.filter { it.id in answers }.groupBy { it.type }.mapValues { (_, group) ->
        Accuracy(group.count { answers.getValue(it.id).correct }, group.size)
    }
}

internal enum class PracticeBand { Good, Medium, Poor }

internal fun practiceBand(percent: Int) = when {
    percent >= 80 -> PracticeBand.Good
    percent >= 60 -> PracticeBand.Medium
    else -> PracticeBand.Poor
}
