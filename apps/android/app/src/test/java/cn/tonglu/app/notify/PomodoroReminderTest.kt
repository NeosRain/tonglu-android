package cn.tonglu.app.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import cn.tonglu.app.R
import cn.tonglu.app.data.focus.PomodoroClock
import cn.tonglu.app.data.focus.PomodoroEngine
import cn.tonglu.app.data.focus.PomodoroStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class PomodoroReminderTest {
    private val options = PomodoroStore.Options()
    private val preparing = PomodoroEngine.start("timer", "local", options.preset, PomodoroClock(100, 100, 0))
    private val focus = PomodoroEngine.advance(preparing, PomodoroClock(3_100, 3_100, 0))

    @Test fun `实时活动渠道被关闭时保留常驻番茄钟通知`() {
        // 场景：应用开关开启但系统关闭实时活动渠道，同步专注阶段时，仍显示旧常驻通知。（island-polish）
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("live_activities", "实时活动", NotificationManager.IMPORTANCE_NONE))

        PomodoroReminder.sync(context, focus, options, null)

        val notice = manager.activeNotifications.single()
        assertEquals(27042, notice.id)
        assertEquals(R.drawable.ic_stat_pinggai, notice.notification.smallIcon.resId)
        assertTrue(notice.isOngoing)
    }

    @Test fun `实时活动替换旧常驻通知并留下可关闭的阶段提醒`() {
        // 场景：从准备进入专注且实时活动成功，撤下原常驻通知并发一条可关闭的阶段提醒。（island-polish）
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        PomodoroReminder.sync(context, preparing, options, null)
        assertEquals(27042, manager.activeNotifications.single().id)

        PomodoroReminder.sync(context, focus, options, preparing)

        val notices = manager.activeNotifications.associateBy { it.id }
        assertEquals(setOf(27046, 27102), notices.keys)
        assertEquals(0, notices.getValue(27046).notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertTrue(notices.getValue(27046).notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
    }
}
