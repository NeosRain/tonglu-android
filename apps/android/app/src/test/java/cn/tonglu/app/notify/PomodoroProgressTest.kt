package cn.tonglu.app.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import cn.tonglu.app.data.focus.PomodoroClock
import cn.tonglu.app.data.focus.PomodoroEngine
import cn.tonglu.app.data.focus.PomodoroPhase
import cn.tonglu.app.data.focus.PomodoroPreset
import cn.tonglu.app.data.focus.PomodoroState
import cn.tonglu.app.data.focus.PomodoroStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class PomodoroProgressTest {
    private val options = PomodoroStore.Options()
    private val focus = PomodoroState(
        id = "timer",
        owner = "local",
        preset = PomodoroPreset(25, 5, 4),
        taskId = null,
        label = "学习",
        phase = PomodoroPhase.Focus,
        createdWall = 0,
        updatedWall = 0,
        boot = 0,
        phaseStartedElapsed = 0,
        deadlineElapsed = 1_500_000L,
        remainingAtStart = 1_500_000L,
    )

    @Test fun `运行中每分钟刷新一次`() {
        // 场景：专注阶段运行中，下一次静默刷新安排在一分钟后（issue #153）
        assertEquals(70_000L, nextPomodoroRefresh(focus, 10_000L))
    }

    @Test fun `剩余不足一分钟时在截止前刷新`() {
        // 场景：专注阶段只剩二十三秒，下一次刷新不晚于阶段截止时刻（issue #153）
        val next = nextPomodoroRefresh(focus, 1_477_000L)
        assertEquals(1_500_000L, next)
        assertTrue(requireNotNull(next) <= focus.deadlineElapsed)
    }

    @Test fun `暂停和结束后不再刷新`() {
        // 场景：番茄钟暂停或结束后，取消进度刷新且不再安排下一次刷新（issue #153）
        val clock = PomodoroClock(60_000L, 60_000L, 0)
        assertNull(nextPomodoroRefresh(PomodoroEngine.pause(focus, clock), 60_000L))
        assertNull(nextPomodoroRefresh(PomodoroEngine.stop(focus, clock), 60_000L))

        val context = RuntimeEnvironment.getApplication()
        val alarms = context.getSystemService(AlarmManager::class.java)
        val now = SystemClock.elapsedRealtime()
        val running = focus.copy(phaseStartedElapsed = now, deadlineElapsed = now + 1_500_000L)
        fun refreshAlarms() = Shadows.shadowOf(alarms).scheduledAlarms
            .filter { it.type == AlarmManager.ELAPSED_REALTIME }

        PomodoroReminder.sync(context, running, options, null)
        assertEquals(1, refreshAlarms().size)
        PomodoroReminder.sync(context, PomodoroEngine.pause(running, PomodoroClock(now + 1_000L, now + 1_000L, 0)),
            options, running)
        assertTrue(refreshAlarms().isEmpty())

        PomodoroReminder.sync(context, running, options, null)
        assertEquals(1, refreshAlarms().size)
        PomodoroReminder.sync(context, PomodoroEngine.stop(running, PomodoroClock(now + 1_000L, now + 1_000L, 0)),
            options, running)
        assertTrue(refreshAlarms().isEmpty())
    }

    @Test fun `过一分钟后进度前进`() {
        // 场景：专注阶段静默刷新过一分钟后，实时通知的剩余进度从 100 降到 96（issue #153）
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        val wall = System.currentTimeMillis()
        PomodoroReminder.refreshProgress(context, focus, elapsed = 0L, wall = wall)
        val first = manager.activeNotifications.single { it.id == 27102 }
            .notification.extras.getInt(Notification.EXTRA_PROGRESS)
        PomodoroReminder.refreshProgress(context, focus, elapsed = 60_000L, wall = wall + 60_000L)
        val second = manager.activeNotifications.single { it.id == 27102 }
            .notification.extras.getInt(Notification.EXTRA_PROGRESS)
        assertEquals(100, first)
        assertEquals(96, second)
        assertEquals(listOf(27102), manager.activeNotifications.map { it.id })
    }
}
