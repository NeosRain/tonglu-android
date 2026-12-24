package cn.tonglu.app.notify

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.compose.ui.graphics.toArgb
import cn.tonglu.app.MainActivity
import cn.tonglu.app.R
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.widget.WidgetRom
import cn.tonglu.app.widget.identifyWidgetRom

object IslandAdapter {
    const val ACTION_OPEN = "cn.tonglu.app.action.OPEN_LIVE_ACTIVITY"
    internal const val CHANNEL_ID = "live_activities"
    internal const val COURSE_IMPORT_CHANNEL_ID = "course_import"
    internal const val UPDATE_CHANNEL_ID = "update_download"
    internal const val RECORDING_CHANNEL_ID = "class_recording"

    internal fun id(scene: IslandScene): Int = 27100 + scene.ordinal

    internal fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(CHANNEL_ID, "实时活动", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                setShowBadge(false)
            },
            NotificationChannel(COURSE_IMPORT_CHANNEL_ID, "导入题库", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
            NotificationChannel(UPDATE_CHANNEL_ID, "更新下载", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
            NotificationChannel(RECORDING_CHANNEL_ID, "课堂录音", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        ))
    }

    internal fun open(context: Context, link: IslandLink): PendingIntent {
        val owner = SessionStore.currentOwner(context)
        val route = Uri.Builder().scheme("taimilin").authority("live-activity").appendQueryParameter("owner", owner)
            .appendPath(link.destination)
            .apply {
                link.id?.let { appendPath(it) }
                link.requestId?.let { appendQueryParameter("request", it) }
            }.build()
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION_OPEN).setData(route)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("owner", owner)
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    internal fun build(
        context: Context,
        scene: IslandScene,
        spec: IslandSpec,
        channel: String = CHANNEL_ID,
        actionIntent: (IslandAction) -> PendingIntent? = { null },
    ): Notification {
        val icon = if (scene == IslandScene.Recording && channel == RECORDING_CHANNEL_ID)
            android.R.drawable.ic_btn_speak_now else R.drawable.ic_stat_pinggai
        val accent = AppColors.Accent.toArgb()
        val course = scene == IslandScene.Course
        val completedImport = scene == IslandScene.CourseImport && spec.expiresAt != null
        val updating = scene == IslandScene.AppUpdate
        val live = channel == CHANNEL_ID && !completedImport && !spec.dismissible
        val importing = scene == IslandScene.CourseImport
        val params = if ((live || !importing && !updating) && hyperIslandSupported(context))
            hyperIslandParams(scene, spec, System.currentTimeMillis(), accent) else null
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setColor(accent)
            .setContentTitle(if (course || importing || updating) spec.title else spec.chipLeft)
            .setContentText(spec.text)
            .setContentIntent(if (updating) UpdateDownloadService.open(context) else open(context, spec.deepLink))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(!completedImport && !spec.dismissible)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
        if (!course && !importing && !updating && spec.title != spec.chipLeft) builder.setSubText(spec.title)
        val timerAt = spec.endsAt ?: spec.startedAt
        if (!course && timerAt != null) builder.setWhen(timerAt).setShowWhen(true)
            .setUsesChronometer(true).setChronometerCountDown(spec.endsAt != null)
        spec.expiresAt?.let { builder.setTimeoutAfter((it - System.currentTimeMillis()).coerceAtLeast(1L)) }

        if (Build.VERSION.SDK_INT >= 36 && live && !(importing && params != null)) {
            builder.setRequestPromotedOngoing(true)
            // HyperOS 的标准实时通知摘要优先取短文本，未提供时才回退到标题。
            val critical = if (course && identifyWidgetRom(Build.MANUFACTURER, emptyMap()) == WidgetRom.HyperOS)
                spec.chipLeft else spec.chipRight
            critical?.let { builder.setShortCriticalText(it) }
            spec.progress?.let { progress ->
                val style = NotificationCompat.ProgressStyle()
                if (updating) {
                    style.setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_update_dot))
                    style.addProgressSegment(NotificationCompat.ProgressStyle.Segment(spec.progressMax).setColor(0xFF22AE76.toInt()))
                } else if (course) {
                    style.setStyledByProgress(false)
                    if (progress > 0) style.addProgressSegment(
                        NotificationCompat.ProgressStyle.Segment(progress).setColor(accent))
                    if (progress < spec.progressMax) style.addProgressSegment(
                        NotificationCompat.ProgressStyle.Segment(spec.progressMax - progress)
                            .setColor(AppColors.Accent.copy(alpha = 0.3f).toArgb()))
                } else {
                    style.addProgressSegment(NotificationCompat.ProgressStyle.Segment(spec.progressMax).setColor(accent))
                }
                builder.setStyle(style.setProgress(progress))
            }
        } else if (spec.progress != null) {
            builder.setProgress(spec.progressMax, spec.progress, false)
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(spec.text))
        }
        for (action in spec.actions) {
            val pending = if (action == IslandAction.Contact) open(context, spec.deepLink.copy(destination = "book-contact"))
                else actionIntent(action)
            if (pending != null) builder.addAction(0, action.label, pending)
        }
        if (params != null) {
            val pics = Bundle().apply {
                putParcelable(FOCUS_PIC, Icon.createWithResource(context, if (updating) R.drawable.ic_update_dot else R.drawable.ic_stat_pinggai))
            }
            builder.addExtras(Bundle().apply {
                putString("miui.focus.param", params.toString())
                putBundle("miui.focus.pics", pics)
            })
        }
        return builder.build()
    }

    internal fun cancelAll(context: Context, scene: IslandScene) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == id(scene) }.forEach { manager.cancel(it.tag, it.id) }
    }

    @SuppressLint("MissingPermission")
    fun publish(context: Context, scene: IslandScene, spec: IslandSpec?, tag: String? = null, actionIntent: (IslandAction) -> PendingIntent? = { null }): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        val visible = IslandSettings.read(context).show(scene, spec)
        if (visible == null) {
            manager.cancel(tag, id(scene))
            return false
        }
        if (!manager.areNotificationsEnabled()) return false
        return try {
            ensureChannels(context)
            if (Build.VERSION.SDK_INT >= 26) {
                val channel = manager.getNotificationChannel(CHANNEL_ID) ?: return false
                if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            manager.notify(tag, id(scene), build(context, scene, visible, actionIntent = actionIntent))
            true
        } catch (error: SecurityException) {
            Log.w("LiveActivity", "发布实时活动失败（${error.javaClass.simpleName}）", error)
            false
        }
    }
}
