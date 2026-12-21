package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseBankBoundaryTest {
    @Test fun `材料中的代码围栏保留原文`() {
        // 场景：程序设计课题库的材料正文含代码围栏，读取下载的 JSON 时不应截断正文
        val parsed = AiQuestionDraft.parseChunk("""
            {"format":2,"materials":[{"id":"m","content":"示例 ```kotlin x```"}],
             "questions":[{"id":"q","type":"judge","prompt":"判断","judge":true,"materialId":"m"}]}
        """.trimIndent())
        assertEquals("示例 ```kotlin x```", parsed.materials.single().content)
    }

    @Test fun `不同块同号材料独立关联`() = runTest {
        // 场景：两块材料都从 m1 开始编号，汇总后各题仍引用本块材料
        val result = AiQuestionDraft.generate(listOf("甲", "乙")) { text ->
            """{"format":2,"materials":[{"id":"m1","content":"$text"}],
                "questions":[{"id":"1","type":"judge","prompt":"判断","judge":true,"materialId":"m1"}]}"""
        }
        assertEquals(listOf("甲", "乙"), result.drafts.map { draft ->
            result.materials.single { it.id == draft.question.materialId }.content
        })
    }


    @Test fun `无效的材料关联不允许发布`() {
        // 场景：题目的材料引用在编辑后失效，发布前应再次检查引用
        val row = DraftQuestion.of(CourseQuestion("q", "judge", "判断", judge = true, materialId = "m"), setOf("m"))
        val blockers = CourseBankPublish.blockers(listOf(row), PublishForm("马原", "练习", "", true))
        assertEquals(listOf("还有 1 道题待确认"), blockers)
    }

    @Test fun `填空答案含斜线须完整作答`() {
        // 场景：填空答案为分数，1/2 是同一个答案，只填 1 应判错
        val q = CourseQuestion("q", "blank", "____", blanks = listOf(listOf("1/2")))
        assertEquals(true, CourseGrading.grade(q, CourseResponse.Blank(listOf("1/2")))?.correct)
        assertEquals(false, CourseGrading.grade(q, CourseResponse.Blank(listOf("1")))?.correct)
    }

}
