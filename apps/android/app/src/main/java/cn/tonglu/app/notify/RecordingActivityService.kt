package cn.tonglu.app.notify

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import android.os.SystemClock

internal object RecordingActivity {
    internal const val ACTION_STOP = "cn.tonglu.app.action.STOP_LIVE_RECORDING"
    internal const val EXTRA_ID = "recording_id"
    internal data class Capture(val id: Long, val startedAt: Long, val paused: Boolean,
                                val stopOnTaskRemoved: Boolean, val stop: () -> Unit)

    @Volatile internal var current: Capture? = null
        private set
    @Volatile internal var service: RecordingActivityService? = null

    fun isForeground(id: Long): Boolean = current?.id == id && service?.promotedId == id

    @Synchronized
    fun begin(context: Context, stopOnTaskRemoved: Boolean = false, stop: () -> Unit): Long {
        val capture = Capture(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis(), false, stopOnTaskRemoved, stop)
        current = capture
        try {
            ContextCompat.startForegroundService(context, Intent(context, RecordingActivityService::class.java))
        } catch (error: IllegalStateException) {
            Log.w("RecordingActivity", "无法启动录音前台服务", error)
        } catch (error: SecurityException) {
            Log.w("RecordingActivity", "录音前台服务权限不足", error)
        }
        return capture.id
    }

    @Synchronized
    fun pauseChanged(context: Context, id: Long, elapsed: Long, paused: Boolean) {
        val capture = current?.takeIf { it.id == id } ?: return
        current = capture.copy(startedAt = System.currentTimeMillis() - elapsed, paused = paused)
        refresh(context)
    }

    @Synchronized
    fun end(context: Context, id: Long) {
        if (current?.id != id) return
        current = null
        // 让待处理的 startForegroundService 先完成提升，再由服务撤下通知。
        refresh(context)
    }

    fun refresh(context: Context) {
        ContextCompat.getMainExecutor(context).execute { service?.update() }
    }
}

class RecordingActivityService : Service() {
    @Volatile internal var promotedId: Long? = null
        private set

    override fun onCreate() {
        super.onCreate()
        RecordingActivity.service = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == RecordingActivity.ACTION_STOP) {
            val capture = RecordingActivity.current
            if (capture != null && capture.id == intent.getLongExtra(RecordingActivity.EXTRA_ID, -1)) capture.stop()
            if (RecordingActivity.current == null) finishService()
        } else {
            update(startRequested = true)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        RecordingActivity.current?.takeIf { it.stopOnTaskRemoved }?.stop?.invoke()
        if (RecordingActivity.current == null && promotedId != null) finishService()
        super.onTaskRemoved(rootIntent)
    }

    internal fun update(startRequested: Boolean = false) {
        val capture = RecordingActivity.current
        if (capture == null && !startRequested) {
            if (promotedId != null) finishService()
            return
        }
        IslandAdapter.ensureChannels(this)
        val scene = IslandScene.Recording
        val now = System.currentTimeMillis()
        val spec = IslandContent.recording(capture?.startedAt ?: now, now, capture?.paused == true) ?: return
        val enabled = capture != null && IslandSettings.read(this).allows(scene)
        val channel = if (enabled) IslandAdapter.CHANNEL_ID else IslandAdapter.RECORDING_CHANNEL_ID
        val notification = IslandAdapter.build(this, scene, spec, channel) {
            capture?.let {
                val stop = Intent(this, RecordingActivityService::class.java).setAction(RecordingActivity.ACTION_STOP)
                    .putExtra(RecordingActivity.EXTRA_ID, it.id)
                PendingIntent.getService(this, it.id.toInt(), stop, PendingIntent.FLAG_IMMUTABLE)
            }
        }
        try {
            ServiceCompat.startForeground(this, IslandAdapter.id(scene), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            promotedId = capture?.id
        } catch (error: SecurityException) {
            Log.w("RecordingActivity", "无法提升录音前台服务", error)
            return finishService()
        } catch (error: IllegalStateException) {
            Log.w("RecordingActivity", "系统禁止提升录音前台服务", error)
            return finishService()
        }
        if (capture == null) finishService()
    }

    private fun finishService() {
        promotedId = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (RecordingActivity.service === this) RecordingActivity.service = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
