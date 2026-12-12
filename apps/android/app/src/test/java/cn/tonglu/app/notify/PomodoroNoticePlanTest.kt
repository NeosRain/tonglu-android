package cn.tonglu.app.notify

import org.junit.Assert.assertEquals
import org.junit.Test

class PomodoroNoticePlanTest {
    @Test fun `实时活动开启时不发常驻番茄钟通知`() {
        // 场景：番茄钟实时活动已发布，同步当前阶段时，撤下旧的常驻通知。（island-polish）
        assertEquals(PomodoroNoticePlan(false, false), pomodoroNoticePlan(islandPublished = true, alert = false))
    }

    @Test fun `实时活动关闭时照旧发常驻通知`() {
        // 场景：番茄钟实时活动关闭，同步当前阶段时，照旧显示常驻通知。（island-polish）
        assertEquals(PomodoroNoticePlan(true, false), pomodoroNoticePlan(islandPublished = false, alert = false))
    }

    @Test fun `阶段切换提醒始终保留`() {
        // 场景：番茄钟到达尚未提醒的阶段，实时活动发出与否都保留提醒。（island-polish）
        assertEquals(PomodoroNoticePlan(false, true), pomodoroNoticePlan(islandPublished = true, alert = true))
        assertEquals(PomodoroNoticePlan(true, true), pomodoroNoticePlan(islandPublished = false, alert = true))
    }
}
