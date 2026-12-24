package cn.tonglu.app.notify

import cn.tonglu.app.data.coursebank.CourseImportJob
import cn.tonglu.app.data.coursebank.CourseImportRow
import cn.tonglu.app.data.coursebank.ImportBatch
import org.junit.Assert.*
import org.junit.Test

class CourseImportIslandTest {
    private val reading = ImportBatch(emptyList(), listOf("正在读取文件"), true)
    private val done = CourseImportRow("计量", "已完成", running = false, count = 10)

    @Test fun 只导一门课时进度随转题增长() {
        // 场景：只导一门课，转到一半时只显示课名和真实进度（issue #112）
        val row = CourseImportRow("遥感", "AI 出题", progress = 50)
        val spec = requireNotNull(IslandContent.courseImport(reading.copy(rows = listOf(row))))
        assertEquals("遥感 · 50%", spec.text)
        assertEquals("50%", spec.chipRight)
        assertEquals(50, spec.progress)
    }

    @Test fun 转换中一门课一段进度() {
        // 场景：第一门结束，第二门转题时通知显示课名、门次，进度走到第二段的四成（island-v5）
        val current = CourseImportRow("遥感", "AI 正在转第 3 / 12 块 · 已认出 40 题", progress = 40)
        val spec = requireNotNull(IslandContent.courseImport(reading.copy(rows = listOf(done, current))))
        assertEquals("导题", spec.chipLeft)
        assertEquals("正在导入第 2 门，共 2 门", spec.title)
        assertEquals("2/2 门", spec.chipRight)
        assertEquals("遥感 · 40%", spec.text)
        assertEquals(140, spec.progress)
        assertEquals(200, spec.progressMax)
        assertEquals(2, spec.segments)
        assertNull(spec.expiresAt)
    }

    @Test fun 转完后只显示结果() {
        // 场景：三门中一门失败，结束后分列成功和失败数且去掉进度，十分钟后过期（issue #112）
        val rows = listOf(done, done.copy(course = "统计"), CourseImportRow("遥感", "失败", false, failed = true))
        val spec = requireNotNull(IslandContent.courseImport(ImportBatch(rows, emptyList(), false), now = 1000L))
        assertEquals("2 门转完 · 1 门失败", spec.text)
        assertEquals("题库导入完成", spec.title)
        assertNull(spec.progress)
        assertNull(spec.chipRight)
        assertEquals(601000L, spec.expiresAt)
    }

    @Test fun 刚开始还没拆出课时显示读取提示() {
        // 场景：尚无课程，开始读取后显示读取提示和零进度（issue #112）
        val spec = requireNotNull(IslandContent.courseImport(reading))
        assertEquals("正在读取文件", spec.text)
        assertEquals(0, spec.progress)
    }

    @Test fun 没有进行中的导入时服务应停() {
        // 场景：一个账号完成后，只有其他账号仍在转换才继续运行（issue #073）
        val states = mapOf("a" to reading.copy(running = false))
        assertFalse(CourseImportJob.anyRunning(states))
        assertTrue(CourseImportJob.anyRunning(states + ("b" to reading)))
    }

    @Test fun 点通知回到导入页() {
        // 场景：导入进行中，点击通知应指向导入题库页（issue #073）
        assertEquals("course-import", IslandContent.courseImport(reading)?.deepLink?.destination)
    }

    @Test fun 没有批次时不生成通知() {
        // 场景：批次已清除，刷新时不再生成通知（issue #073）
        assertNull(IslandContent.courseImport(null))
    }
}
