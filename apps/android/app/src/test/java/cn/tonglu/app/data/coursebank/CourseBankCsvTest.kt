package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseBankCsvTest {
    @Test fun `模板行解析`() {
        // 场景：按模板导入一行「单选,题干,A|B|C|D,C,解析,第三章」，带不带表头都解析成 choices=[2] 的单选题
        val expected = CourseQuestion(
            id = "q1", type = "single", prompt = "题干", options = listOf("A", "B", "C", "D"),
            choices = listOf(2), explanation = "解析", tags = listOf("第三章"),
        )
        val plain = CourseBankCsv.parse("单选,题干,A|B|C|D,C,解析,第三章")
        assertEquals(emptyList<String>(), plain.errors)
        assertEquals(listOf(expected), plain.drafts.map { it.question })
        assertEquals(listOf(false), plain.drafts.map { it.pending })

        val withHeader = CourseBankCsv.parse("题型,题干,选项,答案,解析,章节\r\n单选,题干,A|B|C|D,C,解析,第三章\r\n")
        assertEquals(listOf(expected), withHeader.drafts.map { it.question })
    }
}
