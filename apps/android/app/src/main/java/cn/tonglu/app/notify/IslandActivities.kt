package cn.tonglu.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.data.focus.PomodoroController
import cn.tonglu.app.data.books.BookTradeActivities
import cn.tonglu.app.data.books.CourierActivities
import cn.tonglu.app.data.listening.ListeningMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.TimeZone

internal object IslandActivities {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun run(block: suspend () -> Unit) {
        scope.launch { guarded(block) }
    }

    suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("LiveActivity", "更新实时活动失败（${error.javaClass.simpleName}）", error)
        }
    }

    fun settingsChanged(context: Context, previous: IslandSettings, settings: IslandSettings) {
        val app = context.applicationContext
        for (scene in IslandScene.entries) {
            if (previous.allows(scene) == settings.allows(scene)) continue
            when (scene) {
                IslandScene.Course -> run { ClassReminder.refreshIsland(app) }
                IslandScene.Competition -> run { DeadlineReminder.refreshIsland(app) }
                IslandScene.Exam -> run { refreshExam(app) }
                IslandScene.Pomodoro -> run {
                    PomodoroController.get(app).refreshNotifications(SessionStore.currentOwner(app))
                }
                IslandScene.BookTrade -> {
                    if (!settings.allows(scene)) IslandAdapter.cancelAll(app, scene)
                    run { BookTradeActivities.refresh(app) }
                }
                IslandScene.Courier -> run { CourierActivities.refresh(app) }
                IslandScene.AppUpdate -> UpdateDownloadService.enabled.value = settings.allows(scene)
                IslandScene.CourseImport -> CourseImportService.enabled.value = settings.allows(scene)
                IslandScene.Recording -> RecordingActivity.refresh(app)
                IslandScene.Listening -> ListeningMedia.settingsChanged(app)
            }
        }
    }

    @Synchronized
    fun refreshExam(context: Context) {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        val events = ExamStore.get(context).events.value
        val ordered = events.mapNotNull { event -> IslandContent.examWindow(event, zone)?.let { ExamActivity(event, it) } }
            .filter { it.window.ends > now }.sortedBy { it.window.ends }
        val active = ordered.firstOrNull { it.window.begins <= now }
        val next = ordered.filter { it.window.begins > now }.minOfOrNull { it.window.begins }
        updateTimed(context, IslandScene.Exam, active?.let { IslandContent.exam(it.event, now, zone) }, next)
    }

    private data class ExamActivity(val event: ExamEvent, val window: IslandContent.ExamWindow)

    /** [tick] 是下次更新文案的时间；只在亮屏时需要，不为它唤醒手机。 */
    fun updateTimed(context: Context, scene: IslandScene, active: IslandSpec?, nextStart: Long?, tick: Long? = null) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(context, IslandAdapter.id(scene),
            Intent(context, IslandAlarmReceiver::class.java).setAction(scene.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        alarm.cancel(intent)
        IslandAdapter.publish(context, scene, active)
        if (!IslandSettings.read(context).allows(scene)) return
        val boundary = listOfNotNull(active?.expiresAt, nextStart).minOrNull() ?: return
        try {
            if (tick != null && tick < boundary) {
                alarm.setExact(AlarmManager.RTC, tick, intent)
                return
            }
            if (Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary, intent)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary, intent)
            }
        } catch (error: SecurityException) {
            Log.w("LiveActivity", "精确闹钟权限已变化", error)
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, boundary, intent)
        }
    }

    fun fromAlarm(context: Context, scene: IslandScene, onDone: () -> Unit) {
        scope.launch {
            try {
                guarded {
                    when (scene) {
                        IslandScene.Course -> ClassReminder.refreshIsland(context)
                        IslandScene.Competition -> DeadlineReminder.refreshIsland(context)
                        IslandScene.Exam -> refreshExam(context)
                        else -> Unit
                    }
                }
            } finally {
                onDone()
            }
        }
    }
}

class IslandAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scene = IslandScene.entries.firstOrNull { it.name == intent.action } ?: return
        val pending = goAsync()
        IslandActivities.fromAlarm(context.applicationContext, scene, pending::finish)
    }
}
