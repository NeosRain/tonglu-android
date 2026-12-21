package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseImportPlanTest {
    private fun ImportPlan.summary() = courses.map { c -> c.name to c.files.map { it.path } }

    @Test fun `单个Word按文件名成课`() {
        // 场景：选了一份 Word，课程名取文件名（去掉扩展名）
        val plan = CourseImportPlan.plan(listOf("遥感概论（带答案版）.docx"))
        assertEquals(listOf("遥感概论（带答案版）" to listOf("遥感概论（带答案版）.docx")), plan.summary())
        assertEquals(emptyList<String>(), plan.skipped)
    }

    @Test fun `压缩包按文件夹分课`() {
        // 场景：压缩包外套一层「复习题」总文件夹，里面每个文件夹是一门课，子目录的文件也归这门课
        val inner = CourseImportJob.unwrap(listOf(
            "复习题/遥感/遥感概论（带答案版）.docx",
            "复习题/遥感/旧卷/第一套.txt",
            "复习题/计量/计量地理学复习题库.docx",
            "复习题/计量/提纲.md",
        ))
        val plan = CourseImportPlan.plan(inner)
        assertEquals(listOf(
            "遥感" to listOf("遥感/遥感概论（带答案版）.docx", "遥感/旧卷/第一套.txt"),
            "计量" to listOf("计量/计量地理学复习题库.docx", "计量/提纲.md"),
        ), plan.summary())
    }

    @Test fun `压缩包根目录文件各自成课`() {
        // 场景：压缩包根目录直接放了两份文件和一个文件夹，根目录文件各算一门课
        val plan = CourseImportPlan.plan(CourseImportJob.unwrap(listOf("马原.docx", "毛概.txt", "遥感/a.docx")))
        assertEquals(listOf("马原" to listOf("马原.docx"), "毛概" to listOf("毛概.txt"), "遥感" to listOf("遥感/a.docx")),
            plan.summary())
    }

    @Test fun `不支持的格式跳过并提示`() {
        // 场景：选了 .doc、.rar、.pdf 和一份 txt，前三个跳过并列出，txt 照常成课；系统杂文件直接忽略
        val plan = CourseImportPlan.plan(listOf("旧卷.doc", "资料.rar", "讲义.pdf", "题目.txt",
            "__MACOSX/._题目.txt", "遥感/~\$遥感概论.docx"))
        assertEquals(listOf("题目" to listOf("题目.txt")), plan.summary())
        assertEquals(listOf("旧卷.doc", "资料.rar", "讲义.pdf"), plan.skipped)
    }
}
