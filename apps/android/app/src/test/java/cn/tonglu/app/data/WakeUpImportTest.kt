package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

internal object WakeUpFixtures {
    const val metadata = """{"version":1,"extra":"忽略"}"""
    const val periods = """[{"node":2,"startTime":"09:30","endTime":"10:15"},{"node":1,"startTime":"8:30","endTime":"09:15"}]"""
    const val settings = """{"tableName":"本学期","startDate":"2026-09-07","maxWeek":20,"nodes":2}"""
    const val courses = """[{"id":5,"courseName":"高等数学","credit":3},{"id":9,"courseName":"数据结构","note":"忽略"}]"""
    const val arrangements = """[{"id":5,"day":1,"startNode":1,"step":2,"startWeek":1,"endWeek":4,"type":0,"room":"A101","teacher":"李老师"},{"id":5,"day":4,"startNode":2,"step":1,"startWeek":1,"endWeek":8,"type":1,"room":"A201","teacher":"张老师"},{"id":9,"day":7,"startNode":1,"step":1,"startWeek":1,"endWeek":5,"type":2,"room":"机房","teacher":"陈老师"}]"""
    val backup = listOf(metadata, periods, settings, courses, arrangements).joinToString("\n")
    const val csvHeader = "课程名称,星期,开始节数,结束节数,老师,地点,周数"
    val csv = """
        $csvHeader
        "数据结构,实验",星期二,1,2,"陈""老师",机房,"1-8,10-16"
        高等数学,7,2,2,,,1-16单
    """.trimIndent()
}

class WakeUpImportTest {
    @Test fun `备份文件解析出课程和上课安排`() {
        // 场景：备份有两门课和三条安排时，按课程 ID 还原每条安排（规格 wakeup-import）
        val courses = WakeUpImport.parseWakeUpBackup(WakeUpFixtures.backup)
        assertEquals(listOf("高等数学", "高等数学", "数据结构"), courses.map { it.name })
        assertEquals(listOf(1, 4, 7), courses.map { it.weekday })
        assertEquals(listOf(1 to 2, 2 to 2, 1 to 1), courses.map { it.startPeriod to it.endPeriod })
        assertEquals(listOf(1, 2, 3, 4), courses[0].weeks)
        assertEquals(listOf("A101", "A201", "机房"), courses.map { it.location })
        assertEquals(listOf("李老师", "张老师", "陈老师"), courses.map { it.teacher })
    }

    @Test fun `单双周按类型展开`() {
        // 场景：备份含单周和双周安排时，各自只导入对应周次（规格 wakeup-import）
        val courses = WakeUpImport.parseWakeUpBackup(WakeUpFixtures.backup)
        assertEquals(listOf(1, 3, 5, 7), courses[1].weeks)
        assertEquals(listOf(2, 4), courses[2].weeks)
    }

    @Test fun `行顺序打乱也能识别`() {
        // 场景：上课安排位于课程行之前时，仍按字段找到两组数据（规格 wakeup-import）
        val backup = with(WakeUpFixtures) { listOf(arrangements, metadata, courses, settings, periods).joinToString("\r\n") }
        assertEquals(listOf("高等数学", "高等数学", "数据结构"), WakeUpImport.parseWakeUpBackup(backup).map { it.name })
    }

    @Test fun `缺少上课安排给出中文错误`() {
        // 场景：备份只有课程与作息时，错误明确指出缺少上课安排（规格 wakeup-import）
        val backup = with(WakeUpFixtures) { listOf(metadata, periods, settings, courses).joinToString("\n") }
        val error = assertThrows(IllegalArgumentException::class.java) { WakeUpImport.parseWakeUpBackup(backup) }
        assertEquals("WakeUp 备份文件缺少上课安排", error.message)
    }

    @Test fun `CSV 解析周数区间和单双周`() {
        // 场景：CSV 含引号转义、跳周和单周时，保留原字段并准确展开周次（规格 wakeup-import）
        val courses = WakeUpImport.parseWakeUpCsv("\uFEFF" + WakeUpFixtures.csv.replace("\n", "\r\n"))
        assertEquals(listOf("数据结构,实验", "高等数学"), courses.map { it.name })
        assertEquals("陈\"老师", courses[0].teacher)
        assertEquals(listOf(2, 7), courses.map { it.weekday })
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16), courses[0].weeks)
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15), courses[1].weeks)
    }

    @Test fun `CSV 表头不对返回不是 WakeUp 格式`() {
        // 场景：普通 CSV 缺少 WakeUp 表头时，提示文件格式不符（规格 wakeup-import）
        val error = assertThrows(IllegalArgumentException::class.java) { WakeUpImport.parseWakeUpCsv("名称,备注\n数学,实验") }
        assertEquals("不是 WakeUp 格式的 CSV 文件", error.message)
    }

    @Test fun `安排行带空的起止时间不当作作息`() {
        // 场景：真实 WakeUp 备份的上课安排含 startTime=""、endTime=""，预览不应出现跳过提示（规格 wakeup-import）
        val realArrangements = WakeUpFixtures.arrangements.replace("\"type\":", "\"startTime\":\"\",\"endTime\":\"\",\"ownTime\":false,\"type\":")
        val backup = with(WakeUpFixtures) { listOf(metadata, periods, settings, courses, realArrangements).joinToString("\n") }
        val result = ExternalScheduleParser.read(backup.byteInputStream())
        assertEquals(null, result.warning)
        assertEquals(3, result.courses.size)
        assertEquals(2, result.periods.size)
    }
}
