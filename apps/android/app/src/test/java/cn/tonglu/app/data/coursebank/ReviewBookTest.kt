package cn.tonglu.app.data.coursebank

import cn.tonglu.app.data.listening.QuestionAttempt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** issue #121：复习本由作答记录现算。 */
class ReviewBookTest {
    private fun bank(id: String, course: String, vararg ids: String) = SavedBank(
        CourseBankInfo(id, course, course, null, 1, ids.size, emptyMap(), "", 0, 0, null, mine = true, starred = false),
        CourseBank(listOf(CourseMaterial("m", "$course 材料")),
            ids.map { CourseQuestion(it, "judge", "$course $it", judge = true, materialId = "m") }))
    private val banks = listOf(bank("local:计量", "计量地理学", "q1", "q2"), bank("rs", "遥感概论", "q1"), bank("rs2", "遥感 概论", "q1"))
    private fun row(id: String, bank: String, q: String, right: Boolean, time: Long) = QuestionAttempt(
        id = id, questionId = q, questionKey = "$bank:$q", materialId = bank, chosen = 1, correct = right, answeredAt = time)
    private fun book(vararg rows: QuestionAttempt, liked: Map<String, Set<String>> = emptyMap(), guessed: Set<String> = emptySet()) =
        ReviewBook.of(banks, rows.toList(), { liked[it].orEmpty() }, { guessed })
    private fun ReviewBook.keys(tab: ReviewTab, course: String? = null) = pick(tab, course).map { it.key }

    @Test fun `隔天的错题还在且最近的在前`() {
        // 场景：两份题库都有 q1，分别在不同天答错，互不串题，按最近作答排序
        val book = book(row("a", "local:计量", "q1", false, 1), row("b", "rs", "q1", false, 90_000_000))
        assertEquals(listOf("rs:q1", "local:计量:q1"), book.keys(ReviewTab.Wrong))
    }

    @Test fun `重练答对后移到已掌握再错又回来`() {
        // 场景：先错后对进已掌握，之后又错重新进错题；一直答对的题哪里都不进
        val wrong = row("a", "rs", "q1", false, 1)
        val right = row("b", "rs", "q1", true, 2)
        val always = row("c", "local:计量", "q2", true, 1)
        assertEquals(emptyList<String>(), book(wrong, right, always).keys(ReviewTab.Wrong))
        assertEquals(listOf("rs:q1"), book(wrong, right, always).keys(ReviewTab.Mastered))
        val again = book(wrong, right, row("d", "rs", "q1", false, 3))
        assertEquals(listOf("rs:q1"), again.keys(ReviewTab.Wrong))
        assertEquals(2, again.pick(ReviewTab.Wrong).single().wrongCount)
    }

    @Test fun `蒙对的题算错题直到下次真答对`() {
        // 场景：答对但标了蒙的，进错题；再次答对没标，转入已掌握
        val lucky = row("a", "rs", "q1", true, 1)
        assertEquals(listOf("rs:q1"), book(lucky, guessed = setOf("a")).keys(ReviewTab.Wrong))
        assertEquals(emptyList<String>(), book(lucky).keys(ReviewTab.Wrong))
        val sure = book(lucky, row("b", "rs", "q1", true, 2), guessed = setOf("a"))
        assertEquals(emptyList<String>(), sure.keys(ReviewTab.Wrong))
        assertEquals(listOf("rs:q1"), sure.keys(ReviewTab.Mastered))
    }

    @Test fun `能单独选一门课的收藏或错题`() {
        // 场景：收藏和错题各自按课程筛；课名只差空格的两份题库算同一门课；不选课程是全部
        val book = book(row("a", "rs", "q1", false, 1), row("b", "rs2", "q1", false, 2), row("c", "local:计量", "q1", false, 3),
            liked = mapOf("local:计量" to setOf("q2")))
        assertEquals(listOf("遥感 概论" to 2, "计量地理学" to 1), book.courses(ReviewTab.Wrong))
        assertEquals(listOf("rs2:q1", "rs:q1"), book.keys(ReviewTab.Wrong, "遥感概论"))
        assertEquals(3, book.pick(ReviewTab.Wrong).size)
        assertEquals(listOf("local:计量:q2"), book.keys(ReviewTab.Favorite, "计量地理学"))
        assertEquals(emptyList<String>(), book.keys(ReviewTab.Favorite, "遥感概论"))
    }

    @Test fun `跨题库重练题号不撞且能找回原题`() {
        // 场景：三份题库都有 q1，一起重练时题号各不相同，仍能找回原题库
        val rows = arrayOf(row("a", "rs", "q1", false, 1), row("b", "rs2", "q1", false, 2), row("c", "local:计量", "q1", false, 3))
        val set = ReviewSet("重练错题", book(*rows).pick(ReviewTab.Wrong))
        val ids = set.saved.bank.questions.map { it.id }
        assertEquals(3, ids.toSet().size)
        assertEquals("rs2" to "q1", set.origin("rs2:q1").let { it.saved.info.id to it.question.id })
        assertEquals(3, PracticeSummary.of(ReviewSet.ID, set.saved.bank, emptyList(), set.history(rows.toList())).total.total)
    }

    @Test fun `作答还原成文字`() {
        // 场景：单选带选项内容，多选按位还原，填空没存原文
        val q = CourseQuestion("q", "single", "题", options = listOf("甲", "乙", "丙"), choices = listOf(2))
        assertEquals("A 甲", q.chosenText(0))
        assertEquals("C 丙", q.rightText())
        assertEquals("A 甲、C 丙", q.copy(type = "multi").chosenText(5))
        assertEquals("错", q.copy(type = "judge").chosenText(0))
        assertEquals("自评 · 不会", q.copy(type = "essay").chosenText(0))
        assertNull(q.copy(type = "blank").chosenText(-1))
        assertNull(q.chosenText(-1))
    }
}
