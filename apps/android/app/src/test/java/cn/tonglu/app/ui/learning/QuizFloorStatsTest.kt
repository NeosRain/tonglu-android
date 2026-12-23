package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.CourseBankInfo
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.listening.QuestionAttempt
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class QuizFloorStatsTest {
    private val today = LocalDate.of(2026, 12, 20)
    private fun attempt(day: Int, id: String = "q1", right: Boolean = false, second: Int = 0) =
        QuestionAttempt(questionKey = "bank:$id", questionId = id, correct = right,
            answeredAt = today.withDayOfMonth(day).atTime(12, 0, second).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    private fun stats(vararg rows: QuestionAttempt) =
        quizFloorStats(rows.toList(), setOf("bank"), today.toEpochDay())

    @Test
    fun `今日错题不含之后答对的`() {
        // 场景：q2 后来答对，乱序历史中昨天和未下载题库的错题也不计。
        assertEquals(1, stats(attempt(20, "q2", true, 2), attempt(20), attempt(20, "q2"),
            attempt(19, "q3"), attempt(20).copy(questionKey = "deleted:q1")).wrong)
    }

    @Test
    fun `自己导入的题库也计入统计`() {
        // 场景：issue #122，本机题库的 ID 自带冒号，做错一题后三个数字都要变。
        val row = attempt(20).copy(questionKey = "local:遥感:q1")
        val stats = quizFloorStats(listOf(row), setOf("local:遥感"), today.toEpochDay())
        assertEquals(FloorStats(1, 1, "0%"), stats)
    }

    @Test
    fun `连续刷题天数`() {
        // 场景：今天未刷时从昨天回数，遇到断档停止。
        assertEquals(3, stats(attempt(18), attempt(19), attempt(20)).streak)
        assertEquals(2, stats(attempt(18), attempt(19)).streak)
        assertEquals(1, stats(attempt(17), attempt(19)).streak)
        assertEquals(0, stats(attempt(18)).streak)
    }

    @Test
    fun `本周正确率`() {
        // 场景：本周一以来十次答对七次，不计上周日，无记录显示破折号。
        val rows = List(10) { attempt(14, right = it < 7, second = it) }
        assertEquals("70%", stats(*rows.toTypedArray(), attempt(13)).weekly)
        assertEquals("—", stats().weekly)
    }

    @Test
    fun `本周考试只取14天内未归档`() {
        // 场景：过去、已归档和二十天后的考试都排除，同课归一后只留最近一次。
        fun exam(name: String, days: Long) = ExamEvent(name, name, date = today.plusDays(days).toString())
        assertEquals(listOf(FloorExam("马原", 2)), floorExams(listOf(exam("高数", 20),
            exam("英语", -1), exam("物理", 1).copy(archivedAt = 1L), exam("马 原", 3), exam("马原", 2)), today.toEpochDay()))
    }

    @Test
    fun `每门课选星最多的题库`() {
        // 场景：星数相同，优先下载量更高的题库。
        fun bank(id: String, stars: Int, downloads: Int) = CourseBankInfo(id, "马原", id, null,
            1, 1, emptyMap(), "", stars, downloads, null, false, false)
        assertEquals("c", topCourseBank(listOf(bank("a", 312, 50), bank("b", 128, 9), bank("c", 312, 80)))?.id)
    }
}
