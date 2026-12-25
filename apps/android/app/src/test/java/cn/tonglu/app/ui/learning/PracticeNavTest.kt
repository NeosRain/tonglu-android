package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.listening.QuestionAttempt
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeNavTest {
    @Test fun 名词解释单独筛选() {
        // 场景：26 道名词解释与 29 道简答混排，单筛名词解释只见词条（issue #169）
        val round = PracticeRound((1..55).map {
            CourseQuestion("$it", "short", if (it <= 26) "名词解释：词条$it" else "问题$it")
        })
        assertEquals(mapOf("term" to 26, "short" to 29), round.typeCounts(PracticeFilter.All))
        val rows = round.numbers(PracticeFilter.All, "term").map { round.questions[it - 1].practiceRow() }
        assertEquals(26, rows.size)
        assertEquals(PracticeRow("名词解释", "词条1"), rows.first())
        assertEquals("词条26", rows.last().prompt)
    }

    private val questions = (1..10).map {
        CourseQuestion("$it", if (it == 5 || it == 9) "essay" else "single", "题干")
    }
    private val answers = mapOf("1" to QuestionAttempt(correct = true), "2" to QuestionAttempt(correct = false),
        "3" to QuestionAttempt(correct = true))

    @Test fun 题目列表按筛选给出题号() {
        // 场景：十题中前三题已答，筛选时保留本轮原题号（issue #075 #079）
        val round = PracticeRound(questions, 6, answers)
        assertEquals(listOf(4, 5, 6, 7, 8, 9, 10), round.numbers(PracticeFilter.Unanswered))
        assertEquals(listOf(2), round.numbers(PracticeFilter.Wrong))
    }

    @Test fun 题目列表能按题型筛选并与未做做错叠加() {
        // 场景：十题中第 5、9 题是论述、其余单选，前三题已答；选论述只剩第 5、9 题，未做里单选有 5 道（issue #108）
        val round = PracticeRound(questions, 6, answers)
        assertEquals(mapOf("single" to 8, "essay" to 2), round.typeCounts(PracticeFilter.All))
        assertEquals(listOf(5, 9), round.numbers(PracticeFilter.All, "essay"))
        assertEquals(mapOf("single" to 5, "essay" to 2), round.typeCounts(PracticeFilter.Unanswered))
        assertEquals(listOf(4, 6, 7, 8, 10), round.numbers(PracticeFilter.Unanswered, "single"))
        assertEquals(emptyList<Int>(), round.numbers(PracticeFilter.Wrong, "essay"))
    }

    @Test fun 列表行显示题型和一行题干() {
        // 场景：论述题有六十字和换行，列表摘要去掉换行且不截断（issue #079）
        val row = CourseQuestion("5", "essay", "甲".repeat(30) + "\r\n" + "乙".repeat(30)).practiceRow()
        assertEquals("论述", row.type)
        assertEquals("甲".repeat(30) + "乙".repeat(30), row.prompt)
    }

    @Test fun 全部重做清空作答回到第1题() {
        // 场景：答过三题停在第七题，重做后从同一轮的首题重新作答（issue #075）
        val next = PracticeRound(questions, 6, answers).restart()
        assertEquals(0, next.answers.size)
        assertEquals(0, next.index)
        assertEquals(questions, next.questions)
    }

    @Test fun 总结统计对错没做与题型分档() {
        // 场景：百题答了八十四题，正确率以已答为分母四舍五入并按题型分档（issue #078）
        val types = List(67) { "single" } + List(13) { "judge" } + List(2) { "essay" } + List(18) { "blank" }
        val items = types.mapIndexed { i, type -> CourseQuestion("$i", type, "题干") }
        val attempts = (0..83).associate { i ->
            "$i" to QuestionAttempt(correct = i < 59 || i in 67..74 || i == 80)
        }
        val round = PracticeRound(items, answers = attempts)
        assertEquals(68, round.accuracy.correct)
        assertEquals(16, round.numbers(PracticeFilter.Wrong).size)
        assertEquals(16, round.numbers(PracticeFilter.Unanswered).size)
        assertEquals(81, round.accuracy.percent)
        assertEquals(88, round.byType.getValue("single").percent)
        assertEquals(62, round.byType.getValue("judge").percent)
        assertEquals(50, round.byType.getValue("essay").percent)
        assertEquals(PracticeBand.Good, practiceBand(88))
        assertEquals(PracticeBand.Medium, practiceBand(62))
        assertEquals(PracticeBand.Poor, practiceBand(50))
    }

    @Test fun 题型分档包含六十与八十两个下界() {
        // 场景：题型得分刚好到达分档线，切换到更高档（issue #078）
        assertEquals(PracticeBand.Poor, practiceBand(59))
        assertEquals(PracticeBand.Medium, practiceBand(60))
        assertEquals(PracticeBand.Medium, practiceBand(79))
        assertEquals(PracticeBand.Good, practiceBand(80))
    }
}
