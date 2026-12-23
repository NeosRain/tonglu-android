package cn.tonglu.app.ui

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.util.Log
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.tonglu.app.share.PostShareLinks.POST_WEB_HOST
import cn.tonglu.app.share.PostShareLinks.POST_WEB_ORIGIN
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import cn.tonglu.app.ui.components.SettingsRow
import cn.tonglu.app.ui.components.SettingsTopBar
import cn.tonglu.app.ui.profile.ProfileTint
import com.mikepenz.markdown.m3.Markdown

private enum class LegalDocument(
    val slug: String, val title: String, val file: String, val icon: ImageVector, val tint: Color,
) {
    Privacy("privacy", "隐私政策", "privacy-policy.md", Icons.Rounded.PrivacyTip, ProfileTint.Privacy.color),
    Terms("terms", "用户协议", "user-agreement.md", Icons.Rounded.Description, ProfileTint.Account.color),
    Community("community", "社区准则", "community-guidelines.md", Icons.Rounded.Groups, ProfileTint.Campus.color);

    val url: String get() = "$POST_WEB_ORIGIN/legal/$slug"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LegalDocumentLinks(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LegalDocument.entries.forEach { document ->
            TextButton(onClick = {
                context.startActivity(Intent(context, LegalDocumentActivity::class.java).setData(Uri.parse(document.url)))
            }) { Text(document.title) }
        }
    }
}

/** 设置页「关于」组里的三行。 */
@Composable
internal fun LegalDocumentRows() {
    val context = LocalContext.current
    LegalDocument.entries.forEach { document ->
        SettingsRow(document.title, icon = document.icon, tint = document.tint) {
            context.startActivity(Intent(context, LegalDocumentActivity::class.java).setData(Uri.parse(document.url)))
        }
    }
}

class LegalDocumentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initial = intent.data?.let(::legalDocument)
        if (initial == null) {
            finish()
            return
        }
        val network = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        enableEdgeToEdge()
        setContent {
            ThemeSystemBars()
            MaterialTheme(colorScheme = appMaterialColors()) {
                CompositionLocalProvider(LocalContentColor provides AppColors.TextPrimary) {
                    var offline by rememberSaveable {
                        mutableStateOf<LegalDocument?>(initial.takeIf { network.activeNetwork == null })
                    }
                    val canvas = AppColors.CanvasOpaque
                    Column(Modifier.fillMaxSize().background(canvas).safeDrawingPadding()) {
                        SettingsTopBar((offline ?: initial).title, onBack = ::finish)
                        val localDocument = offline
                        if (localDocument != null) {
                            val markdown = remember(localDocument) {
                                assets.open("legal/" + localDocument.file).bufferedReader().use { it.readText() }
                            }
                            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                                Text("离线副本", color = AppColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                                Markdown(markdown, modifier = Modifier.fillMaxWidth())
                            }
                        } else {
                            AndroidView(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                factory = { context ->
                                    WebView(context).apply {
                                        setBackgroundColor(canvas.toArgb())
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        webViewClient = legalWebViewClient { document -> offline = document }
                                        loadUrl(initial.url)
                                    }
                                },
                                onReset = null,
                                onRelease = WebView::destroy,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun legalDocument(uri: Uri): LegalDocument? {
    if (uri.scheme != "https" || uri.host != POST_WEB_HOST || uri.port !in listOf(-1, 443)) return null
    val path = uri.encodedPath?.removeSuffix("/")
    return LegalDocument.entries.firstOrNull { path == "/legal/" + it.slug }
}

private fun legalWebViewClient(showOffline: (LegalDocument) -> Unit) = object : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        legalDocument(request.url) == null

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) useOffline(request.url, error.errorCode)
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
        if (request.isForMainFrame) useOffline(request.url, errorResponse.statusCode)
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
        useOffline(Uri.parse(error.url), error.primaryError)
    }

    private fun useOffline(uri: Uri, code: Int) {
        val document = legalDocument(uri) ?: return
        Log.w("LegalDocument", "法律文件加载失败，打开离线副本：$code")
        showOffline(document)
    }
}
