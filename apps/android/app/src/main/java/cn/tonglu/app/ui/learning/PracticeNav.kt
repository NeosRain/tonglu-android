package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.Accuracy
import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.coursebank.courseKinds
import cn.tonglu.app.data.coursebank.kind
import cn.tonglu.app.data.coursebank.term
import cn.tonglu.app.data.listening.QuestionAttempt

internal enum class PracticeFilter(val title: String) {
    All("全部"), Unanswered("未做"), Wrong("做错")
}

internal data class PracticeRow(val type: String, val prompt: String)

internal fun CourseQuestion.practiceRow() =
    PracticeRow(courseKinds[kind] ?: "未知", (term ?: prompt).lineSequence().joinToString(""))

internal data class PracticeRound(
    val questions: List<CourseQuestion>,
    val index: Int = 0,
    val answers: Map<String, QuestionAttempt> = emptyMap(),
) {
    fun restart() = PracticeRound(questions)

    /** 题目改过后换上新内容；题号、位置和作答不变，删掉的题这一轮里仍留着。 */
    fun withContent(fresh: List<CourseQuestion>): PracticeRound {
        val byId = fresh.associateBy { it.id }
        return copy(questions = questions.map { byId[it.id] ?: it })
    }

    /** 这一轮有的题型和当前范围内的题数，按固定顺序。 */
    fun typeCounts(filter: PracticeFilter): Map<String, Int> = courseKinds.keys
        .filter { key -> questions.any { it.kind == key } }.associateWith { numbers(filter, it).size }

    fun numbers(filter: PracticeFilter, type: String? = null) = questions.mapIndexedNotNull { i, q ->
        val matches = when (filter) {
            PracticeFilter.All -> true
            PracticeFilter.Unanswered -> q.id !in answers
            PracticeFilter.Wrong -> answers[q.id]?.correct == false
        }
        if (matches && (type == null || q.kind == type)) i + 1 else null
    }

    val accuracy get() = Accuracy(answers.values.count { it.correct }, answers.size)
    val byType get() = questions.filter { it.id in answers }.groupBy { it.kind }.mapValues { (_, group) ->
        Accuracy(group.count { answers.getValue(it.id).correct }, group.size)
    }
}

internal enum class PracticeBand { Good, Medium, Poor }

internal fun practiceBand(percent: Int) = when {
    percent >= 80 -> PracticeBand.Good
    percent >= 60 -> PracticeBand.Medium
    else -> PracticeBand.Poor
}
