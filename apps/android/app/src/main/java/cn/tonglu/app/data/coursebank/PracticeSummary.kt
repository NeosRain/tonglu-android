package cn.tonglu.app.data.coursebank

import cn.tonglu.app.data.listening.QuestionAttempt
import kotlin.math.roundToInt

data class Accuracy(val correct: Int, val total: Int) { val percent: Int get() = if (total == 0) 0 else (100.0 * correct / total).roundToInt() }
data class WeakPoint(val tag: String, val wrong: Int, val total: Int)
data class CourseSummary(
    val round: Accuracy, val total: Accuracy, val byType: Map<String, Accuracy>,
    val weakPoints: List<WeakPoint>, val wrongQuestionIds: List<String>,
)

object PracticeSummary {
    private fun List<QuestionAttempt>.accuracy() = Accuracy(count { it.correct }, size)

    fun of(bankId: String, bank: CourseBank, round: List<QuestionAttempt>, all: List<QuestionAttempt>): CourseSummary {
        val questions = bank.questions.associateBy { "$bankId:${it.id}" }
        val history = all.filter { it.questionKey in questions }
        val types = history.groupBy { questions.getValue(it.questionKey).type }.mapValues { it.value.accuracy() }
        val tags = mutableMapOf<String, MutableList<QuestionAttempt>>()
        history.forEach { attempt ->
            questions.getValue(attempt.questionKey).tags.distinct().forEach { tag ->
                tags.getOrPut(tag) { mutableListOf() }.add(attempt)
            }
        }
        val weak = tags.map { WeakPoint(it.key, it.value.count { a -> !a.correct }, it.value.size) }
            .filter { it.wrong > 0 }
            .sortedWith(compareByDescending<WeakPoint> { it.wrong.toDouble() / it.total }.thenByDescending { it.wrong })
        val wrong = wrongQuestionIds(bankId, history)
        return CourseSummary(round.filter { it.questionKey in questions }.accuracy(), history.accuracy(), types,
            weak.take(3), bank.questions.map { it.id }.filter { it in wrong })
    }

    fun wrongQuestionIds(bankId: String, attempts: List<QuestionAttempt>): Set<String> =
        attempts.filter { it.questionKey == "$bankId:${it.questionId}" }
            .groupBy { it.questionId }.filterValues { rows -> !rows.maxBy { it.answeredAt }.correct }.keys
}
