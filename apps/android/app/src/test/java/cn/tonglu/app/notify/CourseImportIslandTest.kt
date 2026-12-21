package cn.tonglu.app.notify

import cn.tonglu.app.data.coursebank.CourseImportJob
import cn.tonglu.app.data.coursebank.CourseImportRow
import cn.tonglu.app.data.coursebank.ImportBatch
import org.junit.Assert.*
import org.junit.Test

class CourseImportIslandTest {
    private val reading = ImportBatch(emptyList(), listOf("正在读取文件"), true)
    private val done = CourseImportRow("计量", "已完成", running = false, count = 10)

    @Test fun 转换中通知显示当前课和总进度() {
        // 场景：第一门结束，第二门转题时通知显示课名、分块详情和总进度（issue #073）
        val current = CourseImportRow("遥感", "AI 正在转第 3 / 12 块 · 已认出 40 题")
        val spec = requireNotNull(IslandContent.courseImport(reading.copy(rows = listOf(done, current))))
        assertEquals("导入题库", spec.chipLeft)
        assertEquals("导入题库", spec.title)
        assertEquals("1/2", spec.chipRight)
        assertEquals("遥感 · AI 正在转第 3 / 12 块 · 已认出 40 题", spec.text)
        assertEquals(50, spec.progress)
        assertNull(spec.expiresAt)
    }

    @Test fun 全部转完显示完成数和失败数() {
        // 场景：三门中一门失败，结束后分列成功和失败数并在十分钟后过期（issue #073）
        val rows = listOf(done, done.copy(course = "统计"), CourseImportRow("遥感", "失败", false, failed = true))
        val spec = requireNotNull(IslandContent.courseImport(ImportBatch(rows, emptyList(), false), now = 1000L))
        assertEquals("2 门转完 · 1 门失败", spec.text)
        assertEquals(100, spec.progress)
        assertEquals(601000L, spec.expiresAt)
    }

    @Test fun 刚开始还没拆出课时显示读取提示() {
        // 场景：尚无课程，开始读取后显示最新提示且不显示进度（issue #073）
        val spec = requireNotNull(IslandContent.courseImport(reading))
        assertEquals("正在读取文件", spec.text)
        assertNull(spec.progress)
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
