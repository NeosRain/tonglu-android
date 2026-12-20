package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduleAutoSaveTest {
    @Test fun `课表和元数据都到了就立刻保存`() {
        // 场景：登录三秒收到五门课且元数据齐，静默满六百毫秒即保存（issue #062）
        assertEquals(ScheduleAutoSave.Wait(4000), scheduleAutoSave(3999, 1000, 5, 3400, true, false))
        assertEquals(ScheduleAutoSave.Save, scheduleAutoSave(4000, 1000, 5, 3400, true, false))
    }

    @Test fun `元数据没到最多再等三秒`() {
        // 场景：收到五门课一秒仍缺元数据，返回接受后三秒的截止时刻（issue #062）
        assertEquals(ScheduleAutoSave.Wait(17000), scheduleAutoSave(15000, 1000, 5, 14000, false, false))
    }

    @Test fun `截止时刻一到就保存不会卡住`() {
        // 场景：教务没有再响应，截止时重新判定就保存（issue #062）
        assertEquals(ScheduleAutoSave.Save, scheduleAutoSave(17000, 1000, 5, 14000, false, false))
    }

    @Test fun `课程少时等到六秒就存现有的`() {
        // 场景：登录四秒只有两门课，等到第六秒保存（issue #062）
        assertEquals(ScheduleAutoSave.Wait(7000), scheduleAutoSave(5000, 1000, 2, 4900, false, false))
        assertEquals(ScheduleAutoSave.Save, scheduleAutoSave(7000, 1000, 2, 4900, false, false))
    }

    @Test fun `存过一次就不重复保存`() {
        // 场景：已保存后收到校历，不重复入库（issue #062）
        assertEquals(ScheduleAutoSave.Skip, scheduleAutoSave(9000, 1000, 5, 3000, true, true))
    }

    @Test fun `没有课表不保存`() {
        // 场景：登录超过四十五秒仍无课程，等下一次响应（issue #062）
        assertEquals(ScheduleAutoSave.Skip, scheduleAutoSave(50000, 1000, 0, 0, true, false))
    }
}
