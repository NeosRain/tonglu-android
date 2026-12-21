package cn.tonglu.app.notify

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.coursebank.CourseImportJob
import cn.tonglu.app.data.coursebank.ImportBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CourseImportService : Service() {
    internal companion object {
        val enabled = MutableStateFlow(true)
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var promoted = false
    private var observer: Job? = null
    private val scene = IslandScene.CourseImport

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        observer?.cancel()
        IslandAdapter.ensureChannels(this)
        enabled.value = IslandSettings.read(this).allows(scene)
        observer = scope.launch {
            try {
                CourseImportJob.states.combine(enabled) { states, live ->
                    update(states, live)
                }.first { finished -> finished }
            } catch (error: CancellationException) {
                throw error
            } catch (error: SecurityException) {
                Log.w("CourseImport", "导入通知权限不足", error)
            } catch (error: IllegalStateException) {
                Log.w("CourseImport", "无法提升导入前台服务", error)
            }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun update(states: Map<String, ImportBatch>, live: Boolean): Boolean {
        val running = CourseImportJob.anyRunning(states)
        val batch = states[SessionStore.currentOwner(this)]
        // 切换账号后仍保护后台任务，但不展示其他账号的课名。
        val visible = batch?.takeIf { it.running == running }
        val spec = IslandContent.courseImport(visible) ?: IslandSpec(
            chipLeft = scene.label, title = scene.label, text = "正在导入", deepLink = IslandLink("course-import"),
        )
        val id = IslandAdapter.id(scene)
        val channel = if (live) IslandAdapter.CHANNEL_ID else IslandAdapter.COURSE_IMPORT_CHANNEL_ID
        // 小文件可能在服务收到启动请求前已经完成，仍须先提升前台。
        if (running || !promoted) {
            val notification = IslandAdapter.build(this, scene, spec, channel)
            ServiceCompat.startForeground(this, id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            promoted = true
        }
        if (running) return false

        stopForeground(STOP_FOREGROUND_REMOVE)
        promoted = false
        val manager = getSystemService(NotificationManager::class.java)
        if (visible != null && manager.areNotificationsEnabled()) {
            manager.notify(id, IslandAdapter.build(this, scene, spec, channel))
        }
        return true
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w("CourseImport", "导入前台服务已达系统时限")
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
