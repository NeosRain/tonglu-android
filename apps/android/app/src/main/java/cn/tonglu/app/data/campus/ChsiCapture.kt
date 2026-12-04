package cn.tonglu.app.data.campus

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.webkit.WebView
import cn.tonglu.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.floor

internal const val CHSI_CLIENT_CONSENT = "2026-12-04-chsi-client"

internal data class ChsiCapture(val fields: Map<String, String>, val screenshot: Bitmap, val jpeg: ByteArray, val readAt: String) {
    fun extractJson(): String = JSONObject()
        .put("fields", JSONObject(fields))
        .put("readAt", readAt)
        .put("appVersion", BuildConfig.VERSION_NAME)
        .toString()
}

internal fun isChsiUrl(url: Uri): Boolean {
    val host = url.host?.lowercase(Locale.ROOT) ?: return false
    return url.scheme == "https" && url.userInfo == null && url.port in listOf(-1, 443) &&
        (host == "chsi.com.cn" || host.endsWith(".chsi.com.cn"))
}

internal fun chsiReportAddress(code: String): String = Uri.parse("https://www.chsi.com.cn/xlcx/bg.do").buildUpon()
    .appendQueryParameter("vcode", code).appendQueryParameter("srcid", "bgcx").build().toString()

internal suspend fun captureChsiReport(web: WebView, pageCurrent: () -> Boolean): ChsiCapture {
    val snapshot = web.readChsiPage()
    val fields = withContext(Dispatchers.Default) {
        ChsiPageReader.parse(snapshot.getString("html"), snapshot.getString("title"))
    } ?: error("未读到报告字段。请在报告完整显示后重试，或手动截图上传。")
    check(pageCurrent()) { "页面已变化，请重新读取报告" }

    val viewportWidth = web.width
    val viewportHeight = web.height
    val scale = viewportWidth / snapshot.getDouble("viewportWidth")
    val bounds = Rect(
        floor(snapshot.getDouble("left") * scale).toInt(),
        floor(snapshot.getDouble("top") * scale).toInt(),
        ceil(snapshot.getDouble("right") * scale).toInt(),
        ceil(snapshot.getDouble("bottom") * scale).toInt(),
    )
    check(bounds.left >= 0 && bounds.right <= viewportWidth && bounds.top >= 0 &&
        bounds.width() in 160..2400 && bounds.height() in 160..8500 &&
        bounds.width().toLong() * bounds.height() <= 12_000_000 && viewportHeight > 0
    ) { "报告超出可截图范围，请手动截图上传" }

    val scrollX = web.scrollX
    val scrollY = web.scrollY
    val output = Bitmap.createBitmap(bounds.width(), bounds.height(), Bitmap.Config.ARGB_8888)
    val tile = Bitmap.createBitmap(viewportWidth, viewportHeight, Bitmap.Config.ARGB_8888)
    val stitched = Canvas(output)
    try {
        var top = bounds.top
        while (top < bounds.bottom) {
            check(pageCurrent()) { "页面已变化，请重新读取报告" }
            web.scrollTo(0, top)
            web.awaitVisualState()
            check(pageCurrent()) { "页面已变化，请重新读取报告" }
            val offset = top - web.scrollY
            check(offset in 0 until viewportHeight) { "无法完整截图，请手动截图上传" }
            val height = minOf(viewportHeight - offset, bounds.bottom - top)
            tile.eraseColor(android.graphics.Color.WHITE)
            web.draw(Canvas(tile))
            stitched.drawBitmap(tile, Rect(bounds.left, offset, bounds.right, offset + height),
                Rect(0, top - bounds.top, bounds.width(), top - bounds.top + height), null)
            top += height
        }
        val afterCapture = web.readChsiPage()
        check(pageCurrent() && afterCapture.getString("html") == snapshot.getString("html")) {
            "报告在截图期间发生变化，请重新读取"
        }
        val jpeg = withContext(Dispatchers.Default) {
            ByteArrayOutputStream().use { stream ->
                check(output.compress(Bitmap.CompressFormat.JPEG, 86, stream)) { "截图无法保存，请手动截图上传" }
                check(stream.size() <= 5 * 1024 * 1024) { "截图过大，请手动截图上传" }
                stream.toByteArray()
            }
        }
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return ChsiCapture(fields, output, jpeg, formatter.format(Date()))
    } finally {
        tile.recycle()
        if (pageCurrent()) web.scrollTo(scrollX, scrollY)
    }
}

private suspend fun WebView.readChsiPage(): JSONObject {
    val value = suspendCancellableCoroutine { continuation ->
        evaluateJavascript(ChsiPageReader.readScript) { if (continuation.isActive) continuation.resume(it) }
    }
    check(value != null && value != "null") { "请完成学信网页面上的验证，待报告显示后再读取" }
    return try {
        JSONObject(value)
    } catch (_: JSONException) {
        error("无法读取报告结构，请手动截图上传")
    }
}

private suspend fun WebView.awaitVisualState() = suspendCancellableCoroutine { continuation ->
    postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
        override fun onComplete(requestId: Long) {
            postOnAnimation { if (continuation.isActive) continuation.resume(Unit) }
        }
    })
}
