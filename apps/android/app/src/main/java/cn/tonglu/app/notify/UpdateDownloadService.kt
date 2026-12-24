package cn.tonglu.app.notify

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import cn.tonglu.app.MainActivity
import cn.tonglu.app.data.update.AppUpdates
import cn.tonglu.app.data.update.UpdateReceiver
import cn.tonglu.app.data.update.UpdateUiState
import cn.tonglu.app.data.update.allowsInAppUpdates
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

internal data class UpdateOpenRequest(val installSha: String?)

class UpdateDownloadService : Service() {
    internal companion object {
        const val CANCEL = "cn.tonglu.app.action.CANCEL_UPDATE"
        private const val OPEN = "cn.tonglu.app.action.OPEN_UPDATE"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val enabled = MutableStateFlow(true)

        fun open(context: Context, installSha: String? = null): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).setAction(OPEN)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (installSha != null) {
                // MainActivity 可由外部启动，安装动作只接受本机通知生成的一次性标识。
                val token = UUID.randomUUID().toString()
                context.getSharedPreferences("tonglu_updates", MODE_PRIVATE).edit()
                    .putString("installToken", token).putString("installSha", installSha).apply()
                intent.putExtra("installToken", token)
            }
            return PendingIntent.getActivity(context, if (installSha == null) 703 else 704, intent, FLAGS)
        }

        fun request(context: Context, intent: Intent): UpdateOpenRequest? {
            if (intent.action != OPEN || !allowsInAppUpdates()) return null
            val token = intent.getStringExtra("installToken") ?: return UpdateOpenRequest(null)
            val prefs = context.getSharedPreferences("tonglu_updates", MODE_PRIVATE)
            if (prefs.getString("installToken", null) != token) return null
            val sha = prefs.getString("installSha", null)
            prefs.edit().remove("installToken").remove("installSha").apply()
            return UpdateOpenRequest(sha)
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var observer: Job? = null
    private val scene = IslandScene.AppUpdate
    private val id = IslandAdapter.id(scene)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        observer?.cancel()
        IslandAdapter.ensureChannels(this)
        enabled.value = IslandSettings.read(this).allows(scene)
        observer = scope.launch {
            var last: UpdateUiState? = null
            var lastLive = enabled.value
            var sentAt = 0L
            try {
                AppUpdates.state.combine(enabled) { state, live -> state to live }.collectLatest { (state, live) ->
                    val elapsed = SystemClock.elapsedRealtime() - sentAt
                    if (lastLive == live && !shouldPublishUpdate(last, state, elapsed)) {
                        if (last?.progress == state.progress) return@collectLatest
                        delay(1000 - elapsed)
                    }
                    update(state, live, last == null)
                    if (!state.downloading) {
                        stopSelf(startId)
                        this@launch.cancel()
                    }
                    last = state
                    lastLive = live
                    sentAt = SystemClock.elapsedRealtime()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: SecurityException) {
                Log.w("AppUpdates", "更新通知权限不足", error)
                stopSelf(startId)
            } catch (error: IllegalStateException) {
                Log.w("AppUpdates", "无法提升更新前台服务", error)
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun update(state: UpdateUiState, live: Boolean, first: Boolean) {
        val spec = IslandContent.appUpdate(state)
        val channel = if (live && state.downloading) IslandAdapter.CHANNEL_ID else IslandAdapter.UPDATE_CHANNEL_ID
        if (state.downloading || first) {
            // 服务启动前可能已完成或取消，仍需先履行前台启动约定。
            val running = spec?.takeIf { state.downloading } ?: IslandSpec("更新", title = "应用更新",
                text = "", deepLink = IslandLink("app-update"))
            val notification = IslandAdapter.build(this, scene, running, channel) { action ->
                if (action == IslandAction.CancelDownload) PendingIntent.getBroadcast(this, 705,
                    Intent(this, UpdateReceiver::class.java).setAction(CANCEL), FLAGS) else null
            }
            ServiceCompat.startForeground(this, id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
        if (state.downloading) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        val manager = getSystemService(NotificationManager::class.java)
        if (spec != null && manager.areNotificationsEnabled()) {
            manager.notify(id, IslandAdapter.build(this, scene, spec, channel) { action ->
                if (action == IslandAction.InstallUpdate) open(this, state.release?.sha256) else null
            })
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w("AppUpdates", "更新前台服务已达系统时限")
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
