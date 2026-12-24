package cn.tonglu.app.ui.timetable

import cn.tonglu.app.ui.shouldSaveOnBackground
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingBackgroundTest {
    @Test fun 录音中切到后台继续录() {
        // 场景：录音服务已在前台，回桌面后继续录音（issue #154）
        assertFalse(shouldSaveOnBackground(recording = true, paused = false, foreground = true))
    }

    @Test fun 暂停时切到后台不结束() {
        // 场景：有前台服务的录音已暂停，锁屏后保持暂停（issue #154）
        assertFalse(shouldSaveOnBackground(recording = false, paused = true, foreground = true))
    }

    @Test fun 服务没起来时切后台先保存() {
        // 场景：服务尚未提升，切后台时结束并保存当前录音（issue #154）
        assertTrue(shouldSaveOnBackground(recording = true, paused = false, foreground = false))
        assertTrue(shouldSaveOnBackground(recording = false, paused = true, foreground = false))
    }

    @Test fun 没在录音时切后台不受影响() {
        // 场景：没有录音，回桌面时不触发录音保存（issue #154）
        assertFalse(shouldSaveOnBackground(recording = false, paused = false, foreground = false))
    }
}
