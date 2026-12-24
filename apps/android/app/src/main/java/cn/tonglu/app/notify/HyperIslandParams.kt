package cn.tonglu.app.notify

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import cn.tonglu.app.widget.WidgetRom
import cn.tonglu.app.widget.identifyWidgetRom
import org.json.JSONObject
import java.util.Locale

internal const val FOCUS_PIC = "miui.focus.pic_app"

internal fun hyperIslandSupported(context: Context): Boolean {
    if (identifyWidgetRom(Build.MANUFACTURER, emptyMap()) != WidgetRom.HyperOS) return false
    return try {
        Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0) >= 3
    } catch (error: RuntimeException) {
        Log.w("HyperIsland", "读取焦点通知协议失败", error)
        false
    }
}

private fun shortName(title: String): String =
    if (title.codePointCount(0, title.length) <= 4) title else title.substring(0, title.offsetByCodePoints(0, 4))

private fun picInfo() = JSONObject().put("type", 1).put("pic", FOCUS_PIC)

private fun ring(percent: Int, accent: Int) = JSONObject().put("progress", percent)
    .put("colorReach", String.format(Locale.ROOT, "#%08X", accent))
    .put("colorUnReach", String.format(Locale.ROOT, "#4D%06X", accent and 0xFFFFFF))

private fun bigIslandArea(scene: IslandScene, spec: IslandSpec, now: Long, accent: Int): JSONObject {
    val course = scene == IslandScene.Course
    val title = when (scene) {
        IslandScene.Course, IslandScene.Pomodoro -> spec.chipLeft.substringBefore(' ')
        IslandScene.BookTrade -> shortName(spec.chipLeft.substringBeforeLast(' '))
        IslandScene.Recording -> "录音"
        IslandScene.CourseImport, IslandScene.AppUpdate -> spec.chipLeft
        else -> shortName(spec.title)
    }
    val small = when (scene) {
        IslandScene.Course -> "上课"
        IslandScene.Pomodoro -> spec.chipLeft.substringAfter(' ', "")
        else -> ""
    }
    val left = JSONObject().put("title", title).put("content", small)
        .put("narrowFont", title.isNotEmpty() && title.all { it in '0'..'9' || it == ':' })
    val big = JSONObject().put("imageTextInfoLeft", JSONObject()
        .put("type", 1).put("picInfo", picInfo()).put("textInfo", left))

    // 课前提醒的 endsAt 是上课时间，用于到期撤销，不能当成下课时间。
    val end = spec.endsAt.takeUnless { course && spec.chipLeft.endsWith(" 上课") }
    val timer = end ?: spec.startedAt
    val right = spec.chipRight ?: if (scene == IslandScene.Exam) spec.chipLeft.removePrefix(spec.title).trim() else ""
    when {
        timer != null -> {
            val type = when {
                end == null -> 3
                end - now < 3_600_000L -> -3
                else -> -1
            }
            val info = JSONObject().put("timerType", type).put("timerWhen", timer).put("timerSystemCurrent", now)
            big.put("sameWidthDigitInfo", JSONObject().put("timerInfo", info).put("content", if (course) "下课" else ""))
        }
        !course && spec.progress != null -> {
            val percent = (spec.progress * 100L / spec.progressMax).coerceIn(0, 100).toInt()
            val progress = ring(percent, if (scene == IslandScene.AppUpdate) 0xFF6FE0AE.toInt() else accent)
            if (scene == IslandScene.CourseImport) progress.put("isCCW", true)
            big.put("progressTextInfo", JSONObject().put("progressInfo", progress)
                .put("textInfo", JSONObject().put("title", right.ifBlank { "$percent%" })))
        }
        right.isNotBlank() -> big.put("textInfo", JSONObject().put("title", right))
    }
    return big
}

internal fun hyperIslandParams(scene: IslandScene, spec: IslandSpec, now: Long, accent: Int): JSONObject? {
    val business = when (scene) {
        IslandScene.Course -> "course"
        IslandScene.BookTrade -> "trade"
        IslandScene.Pomodoro -> "pomodoro"
        IslandScene.Competition -> "deadline"
        IslandScene.Exam -> "exam"
        IslandScene.Recording -> "recording"
        IslandScene.CourseImport -> "course-import"
        IslandScene.AppUpdate -> "app-update"
        IslandScene.Listening -> return null
    }
    val importProgress = spec.progress.takeIf { scene == IslandScene.CourseImport }
    val small = if (importProgress == null) JSONObject().put("picInfo", picInfo()) else {
        val combined = JSONObject().put("picInfo", picInfo())
            .put("progressInfo", ring(importProgress, accent).put("isCCW", true))
        JSONObject().put("combinePicInfo", combined)
    }
    val island = JSONObject().put("islandProperty", 1)
        .put("smallIslandArea", small)
        .put("bigIslandArea", bigIslandArea(scene, spec, now, accent))
    val param = JSONObject().put("protocol", 1).put("business", business)
        .put("updatable", true).put("enableFloat", false)
        .put("islandFirstFloat", scene == IslandScene.Course || scene == IslandScene.BookTrade)
        .put("ticker", spec.chipLeft).put("aodTitle", spec.chipLeft)
        .put("tickerPic", FOCUS_PIC).put("aodPic", FOCUS_PIC)
        .put("param_island", island)
        .put("baseInfo", JSONObject().put("type", 2).put("title", spec.title).put("content", spec.text))
    if (scene == IslandScene.AppUpdate && spec.progress != null) {
        param.put("progressInfo", JSONObject().put("progress", spec.progress)
            .put("colorProgress", "#6FE0AE").put("colorProgressEnd", "#6FE0AE").put("picForward", FOCUS_PIC))
    }
    if (importProgress != null) {
        val color = String.format(Locale.ROOT, "#%08X", accent)
        param.put("progressInfo", JSONObject().put("progress", importProgress)
            .put("colorProgress", color).put("colorProgressEnd", color))
    }
    return JSONObject().put("param_v2", param).takeIf { it.toString().toByteArray().size <= 3072 }
}
