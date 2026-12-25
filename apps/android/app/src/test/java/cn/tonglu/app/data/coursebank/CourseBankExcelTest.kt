package cn.tonglu.app.data.coursebank

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseBankExcelTest {
    @Test fun 名词解释导出后不变() {
        // 场景：名词解释导出再读回，题型仍为简答（issue #169）
        val out = ByteArrayOutputStream()
        val q = CourseQuestion("q1", "short", "名词解释：都市区", reference = "城市及周边")
        CourseBankExcel.write(CourseBank(emptyList(), listOf(q)), out)
        val back = CourseBankExcel.read(out.toByteArray()).bank.questions.single()
        assertEquals(q, back)
        assertEquals("简答", courseTypes[back.type])
    }

    @Test fun `导出再导入一致`() {
        // 场景：一套含单选、多选、判断、分数填空、简答（带材料和得分点）的题导出 Excel，再导入，题目一字不差
        val bank = CourseBank(listOf(CourseMaterial("m1", "阅读材料：某市人口 120 万")), listOf(
            CourseQuestion("q1", "single", "城市地理学属于", listOf("自然地理", "人文地理"), listOf(1),
                explanation = "人文地理分支", tags = listOf("第一章")),
            CourseQuestion("q2", "multi", "属于遥感平台的有", listOf("卫星", "飞机", "显微镜"), listOf(0, 1)),
            CourseQuestion("q3", "judge", "遥感是非接触探测", judge = false),
            CourseQuestion("q4", "blank", "一半是____，另一半是____", blanks = listOf(listOf("1/2"), listOf("0.5", "二分之一"))),
            CourseQuestion("q5", "short", "该市属于什么规模", reference = "大城市", points = listOf("100 万以上", "500 万以下"),
                materialId = "m1", tags = listOf("第七章", "计算")),
        ))
        val out = ByteArrayOutputStream()
        CourseBankExcel.write(bank, out)
        val back = CourseBankExcel.read(out.toByteArray())
        assertEquals(emptyList<String>(), back.errors)
        assertEquals(bank, back.bank)
    }

    @Test fun `表头不对给出提示`() {
        // 场景：导入的 Excel 不是本 App 导出的（表头不对），提示表头应是什么，不读题也不走 AI
        val out = ByteArrayOutputStream()
        org.dhatim.fastexcel.Workbook(out, "x", "1.0").apply {
            newWorksheet("Sheet1").apply { value(0, 0, "题目"); value(0, 1, "答案") }
            finish()
        }
        val result = CourseBankExcel.read(out.toByteArray())
        assertEquals(emptyList<CourseQuestion>(), result.bank.questions)
        assertEquals(listOf("表头不对：第一行应为「题型、题干、选项、答案、得分点、解析、章节、材料」，请用本 App 导出的 Excel"),
            result.errors)
    }

    @Test fun `concepts 经 Excel 导出再导入不丢`() {
        // 场景：概念与题目混合导出，导回后编号、换行和标签都保留（issue #082）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "judge", "甲", judge = true)),
            concepts = listOf(CourseConcept("c7", "遥感", "非接触\n探测", listOf("绪论", "原理"))))
        val out = ByteArrayOutputStream()
        CourseBankExcel.write(bank, out)
        assertEquals(ExcelImport(bank, emptyList()), CourseBankExcel.read(out.toByteArray()))
    }
}
