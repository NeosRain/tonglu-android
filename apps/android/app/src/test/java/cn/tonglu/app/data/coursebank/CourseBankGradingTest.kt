package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseBankGradingTest {
    private val single = CourseQuestion(
        id = "q1", type = "single", prompt = "事物发展的根本原因在于（ ）",
        options = listOf("事物外部的矛盾", "事物之间的相互作用", "事物内部的矛盾性", "人的主观能动性"),
        choices = listOf(2),
    )
    private val multi = CourseQuestion(
        id = "q2", type = "multi", prompt = "下列属于唯物辩证法基本规律的有",
        options = listOf("对立统一规律", "能量守恒定律", "质量互变规律"),
        choices = listOf(0, 2),
    )

    @Test fun `选择题判分`() {
        // 场景：单选答案是 C、多选答案是 A 和 C，学生分别选对、选错、少选、多选，选对才判对，少选多选都判错
        assertEquals(CourseGrade(correct = true, chosen = 2), CourseGrading.grade(single, CourseResponse.Choice(setOf(2))))
        assertEquals(CourseGrade(correct = false, chosen = 1), CourseGrading.grade(single, CourseResponse.Choice(setOf(1))))
        assertEquals(false, CourseGrading.grade(multi, CourseResponse.Choice(setOf(0)))?.correct)
        assertEquals(CourseGrade(correct = true, chosen = 5), CourseGrading.grade(multi, CourseResponse.Choice(setOf(0, 2))))
        assertEquals(false, CourseGrading.grade(multi, CourseResponse.Choice(setOf(0, 1, 2)))?.correct)
    }

    @Test fun `判断题判分`() {
        // 场景：判断题答案为「错」，学生选「错」判对、选「对」判错，记录里 1 表示对、0 表示错
        val judge = CourseQuestion(id = "q3", type = "judge", prompt = "意识是人脑对客观世界的主观映象。", judge = false)
        assertEquals(CourseGrade(correct = true, chosen = 0), CourseGrading.grade(judge, CourseResponse.Judge(false)))
        assertEquals(CourseGrade(correct = false, chosen = 1), CourseGrading.grade(judge, CourseResponse.Judge(true)))
    }

    @Test fun `填空题宽松匹配备选答案`() {
        // 场景：第二空备选答案有「直接现实性」「直接现实」，学生答「直接现实」并带全角字母和首尾空格，应判对
        val blank = CourseQuestion(
            id = "q4", type = "blank", prompt = "实践是检验____的唯一标准，它具有____的特点；英文缩写____。",
            blanks = listOf(listOf("真理"), listOf("直接现实性", "直接现实"), listOf("ABC")),
        )
        assertEquals(CourseGrade(correct = true, chosen = -1),
            CourseGrading.grade(blank, CourseResponse.Blank(listOf(" 真理 ", "直接现实", "ＡＢＣ"))))
        assertEquals(CourseGrade(correct = false, chosen = -1),
            CourseGrading.grade(blank, CourseResponse.Blank(listOf("真理", "间接现实", "ABC"))))
    }

    @Test fun `主观题按自评记录`() {
        // 场景：简答题写了答案也不自动判分，展开参考答案后按 会了/模糊/不会 自评，只有「会了」记为答对
        val short = CourseQuestion(
            id = "q5", type = "short", prompt = "简述矛盾的同一性和斗争性在事物发展中的作用。",
            points = listOf("同一性为斗争性提供前提", "斗争性推动矛盾双方力量对比变化"),
        )
        assertNull(CourseGrading.grade(short, CourseResponse.Written("同一性是前提")))
        assertEquals(CourseGrade(correct = true, chosen = 2, selfRated = true),
            CourseGrading.grade(short, CourseResponse.SelfRated(SelfRating.KNOWN)))
        assertEquals(CourseGrade(correct = false, chosen = 1, selfRated = true),
            CourseGrading.grade(short, CourseResponse.SelfRated(SelfRating.FUZZY)))
        assertEquals(CourseGrade(correct = false, chosen = 0, selfRated = true),
            CourseGrading.grade(short, CourseResponse.SelfRated(SelfRating.UNKNOWN)))
        assertEquals(listOf("不会", "模糊", "会了"), SelfRating.entries.map { it.label })
    }

    @Test fun `无答案题不判分`() {
        // 场景：导入时没认出答案的单选题和判断题，作答后不判对错，也不记作答（不算正确率）
        val single = CourseQuestion("q1", "single", "题干", listOf("甲", "乙"))
        val judge = CourseQuestion("q2", "judge", "判断")
        assertEquals(null, CourseGrading.grade(single, CourseResponse.Choice(setOf(0))))
        assertEquals(null, CourseGrading.grade(judge, CourseResponse.Judge(true)))
    }
}
