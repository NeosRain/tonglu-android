package cn.tonglu.app

import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.scheduleImportOptions
import org.junit.Assert.*
import org.junit.Test

class ScheduleImportNoSchoolTest {
    @Test fun 未选学校先打开选校() {
        // 场景：未选校展示选校操作，选完后恢复导入（issue #115）
        var opened = false
        val options = scheduleImportOptions(null) { opened = true }
        options.pickSchool!!.invoke()
        assertTrue(opened)
        assertFalse(options.showJw)
        val selected = scheduleImportOptions(SchoolInfo("a", "辽东学院", "丹东")) {}
        assertNull(selected.pickSchool)
        assertTrue(selected.showLegacy)
    }

    @Test fun 别校即便支持教务也没有辽东入口() {
        // 场景：已适配其他学校时仅显示通用教务入口（issue #115）
        val options = scheduleImportOptions(SchoolInfo("b", "其他大学", "丹东", features = listOf("jw"))) {}
        assertTrue(options.showJw)
        assertFalse(options.showLegacy)
    }
}
