package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleParsersTest {
    @Test fun `自动识别 WakeUp 备份文件`() {
        // 场景：从文件入口打开多行 WakeUp 备份时，识别课程并保留预览作息（规格 wakeup-import）
        val result = ScheduleParsers.parseAuto(WakeUpFixtures.backup)
        assertEquals("WakeUp 课表备份", result.format)
        assertEquals(3, result.courses.size)
        val preview = ExternalScheduleParser.read(WakeUpFixtures.backup.byteInputStream())
        assertEquals(listOf(PeriodSlot(1, "08:30", "09:15"), PeriodSlot(2, "09:30", "10:15")), preview.periods)
    }

    @Test fun `自动识别 WakeUp CSV`() {
        // 场景：导入带 BOM 的 WakeUp 模板时，识别 CSV 并生成课程预览（规格 wakeup-import）
        val result = ScheduleParsers.parseAuto("\uFEFF" + WakeUpFixtures.csv)
        assertEquals("WakeUp CSV", result.format)
        assertEquals(listOf("数据结构,实验", "高等数学"), result.courses.map { it.name })
    }

    @Test fun `WakeUp 预览保留有效安排并提示错误行`() {
        // 场景：备份有一条安排的星期越界时，预览保留其他安排并提示被跳过的记录（规格 wakeup-import）
        val backup = WakeUpFixtures.backup.replace("\"day\":4", "\"day\":8")
        val result = ExternalScheduleParser.read(backup.byteInputStream())
        assertEquals(listOf("高等数学", "数据结构"), result.courses.map { it.name })
        assertTrue(result.warning.orEmpty().contains("星期"))
    }

    @Test fun `WakeUp 文件入口拒绝其他格式`() {
        // 场景：在 WakeUp 文件入口选择普通教务 JSON 时，提示重新选择文件（规格 wakeup-import）
        val error = assertThrows(IllegalArgumentException::class.java) {
            ExternalScheduleParser.read(ScheduleParsers.demoPayload().byteInputStream(), wakeUpOnly = true)
        }
        assertEquals("不是 WakeUp 格式的文件，请选择 .wakeup_schedule 或 .csv", error.message)
    }
}
