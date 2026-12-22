package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.Accuracy
import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.coursebank.courseTypes
import cn.tonglu.app.data.listening.QuestionAttempt

internal enum class PracticeFilter(val title: String) {
    All("全部"), Unanswered("未做"), Wrong("做错"), Written("简答论述")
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

    fun numbers(filter: PracticeFilter) = questions.mapIndexedNotNull { i, q ->
        val matches = when (filter) {
            PracticeFilter.All -> true
            PracticeFilter.Unanswered -> q.id !in answers
            PracticeFilter.Wrong -> answers[q.id]?.correct == false
            PracticeFilter.Written -> q.type == "short" || q.type == "essay"
        }
        if (matches) i + 1 else null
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
