package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseNameMatchTest {
    @Test fun `文件夹简称对上课表全称`() {
        // 场景：文件夹用简称，优先取课表全称（issue #080）
        assertEquals("计量地理学", CourseNameMatch.resolve("计量", listOf("计量地理学复习题库.docx"), listOf("计量地理学", "遥感概论")))
    }

    @Test fun `课表没有时取文件名全称`() {
        // 场景：同课两版文件含年份与版本括号，取课名公共部分（issue #080）
        assertEquals("区域分析与规划", CourseNameMatch.resolve("区域分析", listOf(
            "2026区域分析与规划复习题（空白自测版）.docx", "2026区域分析与规划复习题（答案补全版）.docx"), emptyList()))
    }

    @Test fun `都对不上用文件夹名`() {
        // 场景：没有课表匹配且文件名太短，保留文件夹名（issue #080）
        assertEquals("杂项", CourseNameMatch.resolve("杂项", listOf("a.docx"), emptyList()))
    }

    @Test fun `同一课表课程的不同版本合并送给AI`() {
        // 场景：分别选中答案版和空白版，匹配同一门课后放进同一组（issue #080）
        val plan = CourseImportPlan.plan(listOf("遥感答案版.txt", "遥感空白版.docx"), listOf("遥感"))
        assertEquals(listOf(ImportCourse("遥感", listOf(ImportFile("遥感答案版.txt", ImportKind.TEXT),
            ImportFile("遥感空白版.docx", ImportKind.DOCX)))), plan.courses)
    }

    @Test fun `文件写明上下册时不混课`() {
        // 场景：两门课仅括号内容不同，文件包含完整课名时保留册次（issue #080）
        assertEquals("数学（下）", CourseNameMatch.resolve("数学", listOf("数学（下）复习题.docx"), listOf("数学（上）", "数学（下）")))
    }
}
