package cn.tonglu.app.notify

import android.app.NotificationManager
import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class RecordingActivityServiceTest {
    private val context = RuntimeEnvironment.getApplication()
    private val service = Robolectric.buildService(RecordingActivityService::class.java).create().get()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val saved = mutableListOf<String>()
    private var id = 0L

    private fun start() {
        id = RecordingActivity.begin(context, stopOnTaskRemoved = true) {
            saved.add("课堂录音")
            RecordingActivity.end(context, id)
        }
        service.onStartCommand(Intent(), 0, 1)
    }

    private fun tapStop() {
        val action = notifications.activeNotifications.single().notification.actions.single()
        assertEquals("停止", action.title.toString())
        service.onStartCommand(shadowOf(action.actionIntent).savedIntent, 0, 2)
    }

    @Test fun 只有当前录音提升成功到服务销毁前才可后台录音() {
        // 场景：启动请求还在排队或服务已经销毁，本段不能继续后台录音（issue #154）
        id = RecordingActivity.begin(context) { RecordingActivity.end(context, id) }
        assertFalse(RecordingActivity.isForeground(id))
        service.onStartCommand(Intent(), 0, 1)
        assertTrue(RecordingActivity.isForeground(id))
        assertFalse(RecordingActivity.isForeground(-1L))
        service.onDestroy()
        assertFalse(RecordingActivity.isForeground(id))
        RecordingActivity.end(context, id)
    }

    @Test fun 后台点停止会保存并撤下通知() {
        // 场景：后台点击录音通知的停止，保存本段并立即撤下通知（issue #154）
        start()
        tapStop()
        assertEquals(listOf("课堂录音"), saved)
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test fun 划掉应用前先保存一次() {
        // 场景：划掉应用后页面也结束录音，同一段只保存一次（issue #154）
        start()
        service.onTaskRemoved(Intent())
        RecordingActivity.end(context, id)
        service.onTaskRemoved(Intent())
        assertEquals(listOf("课堂录音"), saved)
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test fun 关掉实时活动仍能后台停止() {
        // 场景：关闭录音实时活动后，通过普通课堂录音通知停止并保存（issue #154）
        IslandSettings(disabled = setOf(IslandScene.Recording)).save(context)
        start()
        assertEquals("class_recording", notifications.activeNotifications.single().notification.channelId)
        tapStop()
        assertEquals(listOf("课堂录音"), saved)
    }
}
