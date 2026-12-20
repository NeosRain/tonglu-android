package cn.tonglu.app.data.coursebank

import cn.tonglu.app.data.listening.QuestionAttempt
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeSummaryTest {
    private val bankId = "c-bank1"

    private fun attempt(questionId: String, correct: Boolean, at: Long, bank: String = bankId) = QuestionAttempt(
        id = "$bank-$questionId-$at", questionId = questionId, questionKey = "$bank:$questionId",
        materialId = bank, materialTitle = "马原第三章", correct = correct, answeredAt = at, mode = "course",
    )

    @Test fun `薄弱点与正确率`() {
        // 场景：一轮 10 道单选错 4 道，其中 3 道标签是「第三章」，总结显示正确率 60%，薄弱点第一是第三章
        val questions = (1..10).map { i ->
            CourseQuestion(
                id = "q$i", type = "single", prompt = "第 $i 题", options = listOf("甲", "乙"), choices = listOf(0),
                tags = listOf(if (i <= 5) "第三章" else "第一章"),
            )
        }
        val bank = CourseBank(materials = emptyList(), questions = questions)
        val wrong = setOf("q1", "q2", "q3", "q6")
        val round = questions.mapIndexed { i, q -> attempt(q.id, q.id !in wrong, 1_000L + i) }

        val summary = PracticeSummary.of(bankId, bank, round = round, all = round)

        assertEquals(60, summary.round.percent)
        assertEquals(60, summary.total.percent)
        assertEquals(60, summary.byType.getValue("single").percent)
        assertEquals(WeakPoint(tag = "第三章", wrong = 3, total = 5), summary.weakPoints.first())
        assertEquals(listOf("第三章", "第一章"), summary.weakPoints.map { it.tag })
        assertEquals(listOf("q1", "q2", "q3", "q6"), summary.wrongQuestionIds)
    }

    @Test fun `错题集合`() {
        // 场景：q1 先错后对、q2 先对后错、q3 只错过、q4 只对过、另一题库的题答错，刷错题只出 q2 和 q3
        val attempts = listOf(
            attempt("q1", correct = true, at = 20),
            attempt("q2", correct = false, at = 30),
            attempt("q1", correct = false, at = 10),
            attempt("q3", correct = false, at = 20),
            attempt("q2", correct = true, at = 10),
            attempt("q4", correct = true, at = 10),
            attempt("q5", correct = false, at = 10, bank = "c-other"),
        )
        assertEquals(setOf("q2", "q3"), PracticeSummary.wrongQuestionIds(bankId, attempts))
    }
}
