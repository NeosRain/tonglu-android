package cn.tonglu.app.data.coursebank

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class MockExamTest {
    private fun questions(size: Int) = List(size) { CourseQuestion("q$it", "judge", "判断", judge = true) }

    @Test
    fun `抽题数量`() {
        // 场景：小题库全抽，大题库只抽五十题且不重复。
        assertEquals(30, MockExam.start(questions(30), 0).ids.distinct().size)
        val ids = MockExam.start(questions(200), 0).ids
        assertEquals(50, ids.size)
        assertEquals(50, ids.distinct().size)
    }

    @Test
    fun `交卷计分`() {
        // 场景：客观题对三十，主观六会两模糊两不会，折算七十四分。
        val all = questions(40) + List(10) { CourseQuestion("s$it", "short", "简答") }
        var exam = MockExam.start(all, 0)
        repeat(40) { exam = exam.answer("q$it", ExamAnswer(selected = setOf(if (it < 30) 1 else 0)), 100) }
        exam = exam.submit()
        repeat(10) {
            exam = exam.rate("s$it", when (it) {
                in 0..5 -> SelfRating.KNOWN
                6, 7 -> SelfRating.FUZZY
                else -> SelfRating.UNKNOWN
            })
        }
        val result = exam.grade(all)
        assertEquals(74.0, result.score, 0.001)
        assertEquals(75, result.byType.getValue("judge").percent)
        assertEquals(14, result.wrong.size)
    }

    @Test
    fun `中途退出可恢复与超时交卷`() {
        // 场景：答完三十一题退出，重进保持题序和截止时间，到点封卷且拒绝迟交。
        var exam = MockExam.start(questions(80), 1000)
        exam.ids.take(31).forEach { exam = exam.answer(it, ExamAnswer(selected = setOf(1)), 2000) }
        val saved = Gson().fromJson(Gson().toJson(exam), MockExam::class.java)
        assertEquals(exam.ids, saved.ids)
        assertEquals(31, saved.answers.size)
        assertEquals(5340000L, saved.remaining(61000))
        assertFalse(saved.tick(5400999).submitted)
        val expired = saved.tick(5401000)
        assertTrue(expired.submitted)
        assertEquals(31, expired.answer(saved.ids.last(), ExamAnswer(selected = setOf(1)), 5401001).answers.size)
    }
}
