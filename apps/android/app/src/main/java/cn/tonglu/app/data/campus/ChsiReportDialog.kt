package cn.tonglu.app.data.campus

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayInputStream
import java.util.UUID

private const val PROFILE_PREFIX = "taimi-chsi-verification-"

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun ChsiReportDialog(code: String, onClose: () -> Unit, onFallback: () -> Unit, onRead: (ChsiCapture) -> Unit) {
    val scope = rememberCoroutineScope()
    val supported = remember { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }
    val profile = remember { PROFILE_PREFIX + UUID.randomUUID() }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var reading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = { if (!reading) onClose() }, properties = DialogProperties(
        usePlatformDefaultWidth = false,
    )) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("学信网报告", style = MaterialTheme.typography.titleLarge)
                    BackButton(onClick = onClose, enabled = !reading, contentDescription = "关闭学信网报告")
                }
                if (supported) {
                    Text("请在学信网页面完成验证码，报告显示后可读取。", Modifier.padding(horizontal = 16.dp))
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { context ->
                            val store = ProfileStore.getInstance()
                            store.getAllProfileNames().filter { it.startsWith(PROFILE_PREFIX) }.forEach(::deleteChsiProfile)
                            WebView(context).apply {
                                webView = this
                                WebViewCompat.setProfile(this, profile)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                isVerticalScrollBarEnabled = false
                                isHorizontalScrollBarEnabled = false
                                WebViewCompat.getProfile(this).cookieManager.setAcceptThirdPartyCookies(this, false)
                                setOnTouchListener { _, event -> reading && event.actionMasked != MotionEvent.ACTION_CANCEL }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                        reading || !isChsiUrl(request.url)
                                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                                        if (isChsiUrl(request.url)) null else WebResourceResponse(
                                            "text/plain", "UTF-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(byteArrayOf()),
                                        )
                                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                                        loaded = false
                                        revision++
                                        message = null
                                        if (!isChsiUrl(Uri.parse(url))) {
                                            view.stopLoading()
                                            message = "学信网页面试图跳转到其他网站，请手动截图上传"
                                        }
                                    }
                                    override fun onPageFinished(view: WebView, url: String) {
                                        loaded = isChsiUrl(Uri.parse(url)) && view.url == url && message == null
                                    }
                                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                        if (request.isForMainFrame) {
                                            loaded = false
                                            message = "学信网暂时未返回报告，请重试或手动截图上传"
                                        }
                                    }
                                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                        if (request.isForMainFrame) {
                                            loaded = false
                                            message = "学信网页面暂时无法打开，请重试或手动截图上传"
                                        }
                                    }
                                }
                                loadUrl(chsiReportAddress(code))
                            }
                        },
                        onRelease = { view ->
                            webView = null
                            view.stopLoading()
                            view.destroy()
                            deleteChsiProfile(profile)
                        },
                    )
                } else {
                    Text("当前系统 WebView 不支持隔离浏览，请手动截图上传。", Modifier.weight(1f).padding(16.dp))
                }
                message?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onFallback, enabled = !reading) { Text("手动截图上传") }
                    if (supported) Button(enabled = loaded && !reading, onClick = {
                        val view = checkNotNull(webView)
                        val page = revision
                        val url = view.url
                        reading = true
                        scope.launch {
                            try {
                                val capture = withTimeout(15_000) {
                                    captureChsiReport(view) { page == revision && loaded && view.url == url }
                                }
                                onRead(capture)
                            } catch (_: TimeoutCancellationException) {
                                message = "报告截图超时，请重试或手动截图上传"
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: IllegalStateException) {
                                message = "${error.message ?: "暂时无法读取报告"}。你可以先用系统截图，再点手动截图上传。"
                            } finally {
                                reading = false
                            }
                        }
                    }) { Text(if (reading) "正在读取…" else "读取报告") }
                }
            }
        }
    }
}

private fun deleteChsiProfile(profile: String) {
    try {
        if (!ProfileStore.getInstance().deleteProfile(profile)) Log.w("ChsiVerification", "隔离浏览会话未能清理")
    } catch (_: IllegalStateException) {
        Log.w("ChsiVerification", "隔离浏览会话仍在使用，无法清理")
    }
}
