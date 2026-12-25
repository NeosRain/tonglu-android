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
/** 更新下载专用：左侧自绘的进度环，和展开卡进度条的线头。 */
internal const val FOCUS_RING = "miui.focus.pic_ring"
internal const val FOCUS_DOT = "miui.focus.pic_dot"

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

private fun picInfo(pic: String = FOCUS_PIC) = JSONObject().put("type", 1).put("pic", pic)

private fun ring(percent: Int, accent: Int) = JSONObject().put("progress", percent)
    .put("colorReach", String.format(Locale.ROOT, "#%08X", accent))
    .put("colorUnReach", String.format(Locale.ROOT, "#4D%06X", accent and 0xFFFFFF))

/** 焦点通知只认百分比，分段进度要先折算。 */
internal fun IslandSpec.percent(): Int? = progress?.let { (it * 100L / progressMax).coerceIn(0, 100).toInt() }

private fun bigIslandArea(scene: IslandScene, spec: IslandSpec, now: Long, accent: Int): JSONObject {
    // 小米大岛左侧只认图片和文字，进度环要自己画成图；不放标题，岛才不会被撑宽。
    if (scene == IslandScene.AppUpdate) spec.percent()?.let { percent ->
        return JSONObject()
            .put("imageTextInfoLeft", JSONObject().put("type", 1).put("picInfo", picInfo(FOCUS_RING)))
            .put("textInfo", JSONObject().put("title", "$percent%"))
    }
    val course = scene == IslandScene.Course
    val title = when (scene) {
        IslandScene.Course, IslandScene.Pomodoro -> spec.chipLeft.substringBefore(' ')
        IslandScene.BookTrade -> shortName(spec.chipLeft)
        IslandScene.Recording -> "录音"
        IslandScene.CourseImport, IslandScene.AppUpdate, IslandScene.Courier -> spec.chipLeft
        else -> shortName(spec.title)
    }
    val small = when (scene) {
        IslandScene.Course -> if (spec.chipLeft.endsWith(" 上课")) "上课" else ""
        IslandScene.Pomodoro -> spec.chipLeft.substringAfter(' ', "")
        else -> ""
    }
    val left = JSONObject().put("title", title).put("content", small)
        .put("narrowFont", title.isNotEmpty() && title.all { it in '0'..'9' || it == ':' })
    val big = JSONObject().put("imageTextInfoLeft", JSONObject()
        .put("type", 1).put("picInfo", picInfo()).put("textInfo", left))

    // 课前提醒的 endsAt 只用于到期撤销，右侧留给教室。
    val end = spec.endsAt.takeUnless { course }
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
            big.put("sameWidthDigitInfo", JSONObject().put("timerInfo", info).put("content", ""))
        }
        !course && spec.progress != null -> {
            val percent = spec.percent()!!
            val progress = ring(percent, accent)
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
        IslandScene.Courier -> "courier"
        IslandScene.Listening -> return null
    }
    val ringProgress = spec.percent().takeIf { scene == IslandScene.CourseImport || scene == IslandScene.AppUpdate }
    val small = if (ringProgress == null) JSONObject().put("picInfo", picInfo()) else {
        val combined = JSONObject().put("picInfo", picInfo())
            .put("progressInfo", ring(ringProgress, accent).put("isCCW", true))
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
    val barScene = scene == IslandScene.AppUpdate || scene == IslandScene.CourseImport ||
        scene == IslandScene.Pomodoro || scene == IslandScene.Courier
    spec.percent().takeIf { barScene }?.let { percent ->
        val color = String.format(Locale.ROOT, "#%08X", accent)
        val bar = JSONObject().put("progress", percent).put("colorProgress", color).put("colorProgressEnd", color)
        if (scene == IslandScene.AppUpdate) bar.put("picForward", FOCUS_DOT)
        param.put("progressInfo", bar)
    }
    return JSONObject().put("param_v2", param).takeIf { it.toString().toByteArray().size <= 3072 }
}
