package cn.tonglu.app.ui

import cn.tonglu.app.ui.glass.GlassTopBar
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import cn.tonglu.app.data.ScoreBoard
import cn.tonglu.app.data.ScoreParsers
import cn.tonglu.app.data.ScoreRecord
import cn.tonglu.app.ui.components.BackButton
import org.json.JSONObject

private const val SCORE_TAG = "TongluScore"

/** 成绩查询应用作为 CAS 的 service：登录后直接落在成绩页 */
private val SCORE_SSO_URL = ssoLoginUrl(SCORE_PAGE)

/**
 * 从教务导入成绩。
 *
 * 和课表导入是同一套链路、同一套合规边界（登录由用户本人扫码完成、只把页面自己发出的
 * 响应抄一份给原生、Cookie 留在 WebView 里），差别是：
 *  · 落点是「成绩查询」应用 `sys/cjcx` 下的 `*default/index.do`（入口取自教务首页 myApps.do 的真实返回）；
 *  · 解析走 [ScoreParsers] 的自适应识别，认出来的字段映射会显示出来让你核对；
 *  · 教务报出总数后自动逐页读完，到齐自动保存并退出；缺页时交回用户决定。
 *
 * 抓不到时可以直接「载入示例成绩」，先看分析结果长什么样。
 */
@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ScoreImportScreen(
    onClose: () -> Unit,
    onSave: (records: List<ScoreRecord>, demo: Boolean, done: (Boolean, String) -> Unit) -> Unit,
) {
    val appContext = LocalContext.current.applicationContext
    val activity = jwFindActivity(LocalContext.current)
    val onSaveState = rememberUpdatedState(onSave)
    val onCloseState = rememberUpdatedState(onClose)

    var stage by remember { mutableStateOf("login") }
    var status by remember { mutableStateOf("正在打开企业微信扫码登录…") }
    var parsed by remember { mutableStateOf<List<ScoreRecord>>(emptyList()) }
    var parseInfo by remember { mutableStateOf("") }
    var mapping by remember { mutableStateOf<List<String>>(emptyList()) }
    /** 接口自报的总条数（-1 = 没说）。分页时用来提示「还有多少没抓到」 */
    var totalSize by remember { mutableStateOf(-1) }
    var busy by remember { mutableStateOf(false) }
    // 当前预览是不是「载入示例成绩」来的：示例数据必须全程打标，保存时也要如实记录来源
    var demoLoaded by remember { mutableStateOf(false) }
    val saveQrToGallery = rememberQrGallerySaver { status = it }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val progress = remember { ScoreImportProgress() }
    var progressRevision by remember { mutableStateOf(0) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val logDir = remember { File(appContext.getExternalFilesDir(null), "jw").apply { mkdirs() } }
    fun logToFile(tag: String, url: String, body: String) {
        runCatching {
            val file = File(logDir, "score_capture.log")
            if (file.length() > 8_000_000) file.delete()
            val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            file.appendText("\n===== $tag $time len=${body.length} url=$url\n")
            file.appendText(body.take(300_000))
            file.appendText("\n")
        }
    }

    val bridge = remember {
        object {
            /** 累积识别到的记录：按「课程名 | 学年学期 | 考试类型」去重合并 */
            val merged = linkedMapOf<String, ScoreRecord>()
            var lastQrKey = ""
            var lastQrAt = 0L
            var lastMapping: List<String> = emptyList()
            var lastTotal = -1

            fun keyOf(r: ScoreRecord): String =
                listOf(r.courseName, r.termCode.orEmpty(), r.examType.orEmpty()).joinToString("|")

            /** 合并一份解析结果；返回有没有带来新东西 */
            @Synchronized
            fun accept(result: ScoreParsers.ParseResult): Boolean {
                if (result.records.isEmpty()) return false
                var changed = false
                result.records.forEach { record ->
                    val key = keyOf(record)
                    val old = merged[key]
                    // 同一条记录再遇到时，保留「有分数的」那版（同一门课多次重修会有多条）
                    if (old == null || (old.scoreText.isBlank() && record.scoreText.isNotBlank())) {
                        merged[key] = record
                        changed = true
                    }
                }
                if (result.mapping.isNotEmpty()) lastMapping = result.mapping
                if (result.total > 0) lastTotal = result.total
                return changed
            }

            @Synchronized
            fun snapshot(): List<ScoreRecord> =
                merged.values.sortedWith(compareByDescending<ScoreRecord> { it.termCode.orEmpty() }.thenBy { it.courseName })

            @Synchronized
            fun count(): Int = merged.size

            fun publish(message: String) {
                val records = snapshot()
                val map = lastMapping
                val total = lastTotal
                mainHandler.post {
                    parsed = records
                    parseInfo = message
                    mapping = map
                    totalSize = total
                    demoLoaded = false
                    stage = "fetching"
                    status = "已识别 ${records.size} 条成绩"
                }
            }

            fun syncProgress() {
                progressRevision++
            }

            fun save(records: List<ScoreRecord>, demo: Boolean, auto: Boolean) {
                if (busy || records.isEmpty() || stage == "done") return
                busy = true
                if (auto) status = "正在保存 ${records.size} 条成绩…"
                onSaveState.value(records, demo) { ok, message ->
                    busy = false
                    if (ok) {
                        stage = "done"
                        status = "已保存 ${records.size} 条成绩"
                        mainHandler.postDelayed({ onCloseState.value() }, 700)
                    } else {
                        status = message.ifBlank { "保存失败，请重试" }
                    }
                }
            }

            fun autoSaveIfReady() {
                if (busy || demoLoaded || stage == "done") return
                if (!progress.takeAutoSave()) return
                syncProgress()
                save(snapshot(), demo = false, auto = true)
            }

            fun issueNext() {
                val request = progress.next()
                syncProgress()
                if (request == null) {
                    autoSaveIfReady()
                    return
                }
                val view = webView
                if (view == null) {
                    progress.templateLost(request)
                    syncProgress()
                    return
                }
                view.evaluateJavascript(jwFetchScorePageScript(request.page, request.id), null)
            }

            fun beginRead(total: Int, pageSize: Int, content: List<ScoreRecord>) {
                progress.firstPage(total, pageSize, content = content)
                syncProgress()
                issueNext()
            }

            fun useDemo(records: List<ScoreRecord>, message: String, map: List<String>) {
                parsed = records
                parseInfo = message
                mapping = map
                totalSize = -1
                demoLoaded = true
                stage = "fetching"
                status = "已载入示例成绩 ${records.size} 条 —— 这是演示数据，不是你的真实成绩"
                progress.firstPage(records.size, records.size, demo = true)
                syncProgress()
            }

            fun reloadPage() {
                if (stage != "fetching") return
                progress.reload()
                syncProgress()
            }

            fun resumeReading() {
                progress.resume()
                syncProgress()
                // 页面里的查询信息已经没了，只能重开成绩页；第 1 页到了会从缺的页接着读。
                if (progress.needsReload) webView?.loadUrl(SCORE_PAGE) else issueNext()
            }

            fun stalled() {
                progress.stalled()
                syncProgress()
                status = "教务一直没有回应，已读到 ${parsed.size} 条"
            }

            /** 页面自己的 XHR/fetch 响应会送到这里 */
            @JavascriptInterface
            fun capture(url: String, body: String) {
                if (body.length < 30) return
                logToFile("接口", url, body)
                if (!ScoreParsers.looksLikeScores(body)) return
                android.util.Log.d(SCORE_TAG, "capture len=${body.length}")
                val result = runCatching { ScoreParsers.parseAuto(body) }.getOrNull() ?: return
                if (result.records.isEmpty()) return
                if (accept(result)) publish(result.message)
                val total = result.total
                val pageSize = result.pageSize.takeIf { it > 0 } ?: result.records.size
                mainHandler.post {
                    if (progress.needsFirstPage || (total > 0 && progress.totalPages == 0)) {
                        demoLoaded = false
                        beginRead(total, pageSize, result.records)
                    }
                }
            }

            /**
             * 「抓取当前页」：把主文档 + 全部同源子框架的 DOM、以及页面自己的接口响应日志
             * 一起送过来 —— 金智 jwapp 的网格往往在子框架里，只看主文档会一片空白。
             */
            @JavascriptInterface
            fun grab(payload: String) {
                logToFile("抓取", "grab", payload)
                val before = count()
                var frameCount = 0
                var apiCount = 0
                var firstMessage = ""
                runCatching {
                    val root = JSONObject(payload)
                    root.optJSONArray("frames")?.let { frames ->
                        for (i in 0 until frames.length()) {
                            val html = frames.optJSONObject(i)?.optString("html").orEmpty()
                            if (html.length < 60) continue
                            frameCount++
                            val result = runCatching { ScoreParsers.parseAuto(html) }.getOrNull() ?: continue
                            if (firstMessage.isBlank() && result.records.isEmpty()) firstMessage = result.message
                            accept(result)
                        }
                    }
                    root.optJSONArray("apiLog")?.let { logs ->
                        for (i in 0 until logs.length()) {
                            val body = logs.optJSONObject(i)?.optString("h").orEmpty()
                            if (body.length < 30) continue
                            apiCount++
                            val result = runCatching { ScoreParsers.parseAuto(body) }.getOrNull() ?: continue
                            if (firstMessage.isBlank() && result.records.isEmpty()) firstMessage = result.message
                            accept(result)
                        }
                    }
                }.onFailure { android.util.Log.d(SCORE_TAG, "grab failed: ${it.message}") }

                val after = count()
                val added = after - before
                mainHandler.post {
                    busy = false
                    if (added > 0) {
                        publish("本次新增 $added 条（共 $after 条）")
                    } else if (after > 0) {
                        if (!progress.reading) status = "这一页没有新的成绩（已识别 $after 条）"
                    } else if (!progress.reading) {
                        status = "这一页没抓到成绩（看了 $frameCount 个框架、$apiCount 条接口响应）。" +
                            firstMessage.ifBlank { "请确认页面上能看到成绩列表" }
                    }
                    mainHandler.post { autoSaveIfReady() }
                }
            }

            /** 页面探针：判断登录是否成功、顺手截二维码 */
            @JavascriptInterface
            fun probe(raw: String) {
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
                val host = json.optString("host", "")
                val qr = json.optJSONObject("qr")
                val viewportWidth = json.optDouble("vw", 0.0)
                val viewportHeight = json.optDouble("vh", 0.0)

                if (host.contains(SSO_HOST)) {
                    mainHandler.post { if (stage == "login") status = "请用手机「企业微信」扫下方二维码登录" }
                    if (viewportWidth > 0 && viewportHeight > 0) {
                        val key = "${qr?.optInt("x")}|${qr?.optInt("y")}|${qr?.optInt("w")}"
                        val now = System.currentTimeMillis()
                        if (key != lastQrKey || now - lastQrAt > 4000) {
                            lastQrKey = key
                            lastQrAt = now
                            mainHandler.post {
                                val view = webView ?: return@post
                                val act = activity ?: return@post
                                jwCaptureLoginQr(act, view, json) { bitmap -> qrBitmap = bitmap }
                            }
                        }
                    }
                    return
                }

                // 离开 SSO 落到教务 = 登录成功：已经在成绩页就不再重载，落在别处才跳一次
                if (host.contains(JW_HOST)) {
                    val href = json.optString("href", "")
                    mainHandler.post {
                        if (stage != "login") return@post
                        val jump = progress.shouldJump(href)
                        syncProgress()
                        stage = "fetching"
                        qrBitmap = null
                        status = if (jump) "扫码登录成功，正在加载成绩" else "扫码登录成功，正在读取成绩"
                        if (jump) webView?.loadUrl(SCORE_PAGE)
                    }
                }
            }

            @JavascriptInterface
            fun note(message: String) {
                mainHandler.post {
                    if (busy) {
                        busy = false
                        if (!progress.reading && parsed.isEmpty()) status = message
                    }
                }
            }

            @JavascriptInterface
            fun scoreTemplateReady() {
                mainHandler.post {
                    progress.templateReady()
                    syncProgress()
                    issueNext()
                }
            }

            @JavascriptInterface
            fun scoreTemplateLost(requestId: Int, page: Int) {
                mainHandler.post {
                    progress.templateLost(ScoreImportProgress.Request(page, requestId))
                    syncProgress()
                }
            }

            @JavascriptInterface
            fun scorePage(requestId: Int, page: Int, ok: Boolean, message: String, body: String) {
                val records = if (ok) runCatching { ScoreParsers.parseAuto(body).records }.getOrDefault(emptyList()) else emptyList()
                mainHandler.post {
                    val request = ScoreImportProgress.Request(page, requestId)
                    if (ok) {
                        progress.received(request, records)
                    } else {
                        progress.failed(request)
                        android.util.Log.d(SCORE_TAG, "score page $page failed: $message")
                    }
                    syncProgress()
                    issueNext()
                }
            }

            /**
             * 诊断用：把页面上的真实 DOM 结构原样落盘（files/jw/score_capture.log）。
             * 教务这套网格的翻页控件是图标字体，靠猜类名找不着 —— 只能先看清楚再动手。
             */
            @JavascriptInterface
            fun dump(text: String) {
                logToFile("诊断", "dom", text)
            }
        }
    }

    // 从企业微信切回来时补一次钩子（后台期间定时器可能被挂起）
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                webView?.evaluateJavascript(BOOTSTRAP_SCRIPT, null)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) { onDispose { mainHandler.removeCallbacksAndMessages(null); webView?.stopLoading(); webView?.destroy() } }

    // 网络体检：VPN / 境外 IP 下教务根本打不开，以前只能干等白屏，现在明确告诉用户导不进来。
    // 与课表导入共用同一份实现，文案与判定口径不至于走偏。
    val netCheck = rememberCampusNetworkCheck()

    // progress 是纯状态机：revision 变化后重新取快照，供 Compose 渲染。
    val reading = progressRevision.let { progress.reading }
    val missing = progressRevision.let { progress.missing }
    val completedPages = progressRevision.let { progress.completedPages }
    val totalPages = progressRevision.let { progress.totalPages }
    // 单页请求自己 15 秒超时；20 秒没有任何进展就是页面没了，不能让按钮一直灰着。
    LaunchedEffect(progressRevision, reading) {
        if (reading) {
            kotlinx.coroutines.delay(20_000)
            bridge.stalled()
        }
    }

    Column(Modifier.fillMaxSize().background(AppColors.Canvas).then(Modifier.safeDrawingPadding())) {
        CampusNetworkNotice(netCheck)
        // 等待成绩时只报真实秒数；超过 45 秒的提示与普通状态共用标题栏同一处文案。
        val waiting = stage == "fetching" && parsed.isEmpty()
        val waited = rememberElapsedSeconds(waiting)
        val stalled = waiting && waited >= 45
        val topStatus = when {
            stage == "login" -> status
            stalled -> "还在等待成绩（已等待 $waited 秒）。若教务页没有显示成绩，可点下方「抓取当前页」重试。"
            waiting -> "$status · 已等待 $waited 秒"
            else -> status
        }
        GlassTopBar(Modifier.padding(horizontal = 12.dp)) {
            BackButton(onClick = onClose)
            Column(Modifier.weight(1f)) {
                Text("从教务导入成绩", fontWeight = FontWeight.SemiBold)
                Text(
                    topStatus,
                    color = if (stalled) noticeForeground(Color(0xFFB26A00)) else themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 4,
                )
            }
        }

        Box(Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.userAgentString = DESKTOP_UA
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                qrBitmap = null
                                if (isSsoUrl(url.orEmpty())) return
                                if (stage == "fetching") bridge.reloadPage()
                                if (parsed.isEmpty() && stage != "done") status = "正在完成登录并加载成绩…"
                            }
                            // 体检通过但页面照样打不开（中途断网、被拦）时，靠这条兜底把提示亮出来。
                            override fun onReceivedError(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                                error: android.webkit.WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) netCheck.loadFailed = true
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                view.evaluateJavascript(jwFitViewportScript(view), null)
                                view.evaluateJavascript(BOOTSTRAP_SCRIPT, null)
                                if (isSsoUrl(url)) view.evaluateJavascript(QR_ONLY_SCRIPT, null)
                                view.evaluateJavascript(
                                    "document.documentElement.style.webkitTextSizeAdjust='100%';",
                                    null,
                                )
                            }
                        }
                        addJavascriptInterface(bridge, "TongluBridge")
                        // 赶在页面自己的脚本之前装好监听；等加载完再装，会漏掉第一次成绩查询。
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            WebViewCompat.addDocumentStartJavaScript(this, BOOTSTRAP_SCRIPT, setOf(JW_BASE))
                        }
                        setInitialScale(jwDesktopScalePercent(this))
                        loadUrl(SCORE_SSO_URL)
                        webView = this
                    }
                },
            )

            if (stage == "login") {
                val shot = qrBitmap
                if (shot != null) {
                    Surface(
                        color = AppColors.SurfaceOpaque,
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(14.dp),
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                bitmap = shot.asImageBitmap(),
                                contentDescription = "登录二维码",
                                modifier = Modifier.size(92.dp),
                            )
                            Column(Modifier.padding(start = 12.dp).width(180.dp)) {
                                Text("手机扫不到屏幕？", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "把二维码存到相册，再用企业微信「扫一扫 → 右上角相册」选它。",
                                    color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ToolChip("存到相册") {
                                        saveQrToGallery(shot)
                                    }
                                    ToolChip("打开企业微信") {
                                        if (!jwOpenWeCom(appContext)) status = "没有找到企业微信，请用另一台设备扫码"
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ---------------- 底部：预览 + 操作 ----------------
        Surface(color = AppColors.SurfaceOpaque, shadowElevation = 8.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    when {
                        reading -> "正在读取 ${parsed.size} / $totalSize"
                        parsed.isEmpty() -> "等待成绩数据…"
                        demoLoaded -> "已载入示例成绩 ${parsed.size} 条"
                        else -> "已识别 ${parsed.size} 条记录"
                    },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (reading) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (totalPages > 0) completedPages.toFloat() / totalPages else 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = AppColors.Accent,
                    )
                }
                Text(
                    parseInfo.ifBlank { "登录后打开「成绩查询」页面，数据会自动抓取" },
                    color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 4,
                )

                Spacer(Modifier.height(8.dp))
                when {
                    reading -> Button(
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                        onClick = {},
                    ) { Text(if (demoLoaded) "保存示例数据" else "保存到成绩") }

                    busy -> Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "正在处理…",
                            color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    missing.isNotEmpty() && !demoLoaded -> Column {
                        Surface(
                            color = noticeBackground(Color(0xFFFFF3E0)),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                "还缺第 ${missing.joinToString("、")} 页，继续读取会从缺的页接着抓。",
                                color = noticeForeground(Color(0xFFB26A00)),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                            onClick = { bridge.resumeReading() },
                        ) { Text("继续读取") }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            enabled = parsed.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Accent),
                            onClick = { bridge.save(parsed, demoLoaded, auto = false) },
                        ) { Text("只保存已读到的 ${parsed.size} 条") }
                    }

                    else -> Button(
                        enabled = parsed.isNotEmpty() && stage != "done",
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                        onClick = { bridge.save(parsed, demoLoaded, auto = false) },
                    ) { Text(if (demoLoaded) "保存示例数据" else "保存到成绩") }
                }

                if (mapping.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "识别到的字段：" + mapping.joinToString("，"),
                        color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                    )
                }

                if (demoLoaded) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = noticeBackground(Color(0xFFFFF4E5)),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            "这是内置示例数据，不是你的真实成绩 —— 只是让你先看看效果。保存后成绩页会标注「示例」，之后导入真实成绩会自动覆盖。",
                            color = noticeForeground(Color(0xFFB25E09)),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }

                if (parsed.isNotEmpty()) {
                    val terms = remember(parsed) { parsed.mapNotNull { it.termCode }.distinct().sorted() }
                    if (terms.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "覆盖 ${terms.size} 个学期：" + terms.joinToString("、"),
                            color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 4,
                        )
                    }
                }

                if (parsed.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    val preview = remember(parsed) { ScoreBoard.byCourse(parsed) }
                    LazyColumn(
                        Modifier.fillMaxWidth().height(140.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(preview, key = { it.name }) { course ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = (if (course.passed) noticeForeground(Color(0xFF12833B)) else themeColor(Color(0xFFD9480F), AppColors.Danger)).copy(alpha = .12f),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        if (course.passed) "已过" else "未过",
                                        color = if (course.passed) noticeForeground(Color(0xFF12833B)) else themeColor(Color(0xFFD9480F), AppColors.Danger),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                    Text(course.name, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        listOfNotNull(
                                            course.effective?.scoreText?.takeIf { it.isNotBlank() }
                                                ?.let { ScoreBoard.scoreWithUnit(it) },
                                            ScoreBoard.termLabel(course.effective?.termCode),
                                            if (course.retakeCount > 0) "重修 ${course.retakeCount} 次" else null,
                                        ).joinToString(" · "),
                                        color = themeColor(Color(0xFF6B7280), AppColors.TextMuted),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ToolChip("抓取当前页") {
                        busy = true
                        status = "正在翻页面和接口记录找成绩…"
                        // 若 10 秒没有回音（脚本被页面拦下 / 桥没挂上），自己把手刹松开，
                        // 不能让按钮永远停在转圈上 —— 之前就是这里卡死的
                        mainHandler.postDelayed({
                            if (busy) {
                                busy = false
                                status = "抓取没有回应。试试点「成绩查询」进成绩页，等列表出来再抓一次。（原始内容见 files/jw/score_capture.log）"
                            }
                        }, 10_000)
                        webView?.evaluateJavascript(GRAB_SCRIPT, null)
                    }
                    ToolChip("成绩查询") { webView?.loadUrl(SCORE_PAGE) }
                    ToolChip("教务首页") { webView?.loadUrl("$JW_BASE$JW_APP/sys/homeapp/home/index.html") }
                    ToolChip("载入示例成绩") {
                        val result = ScoreParsers.parseAuto(ScoreParsers.demoPayload())
                        bridge.useDemo(result.records, result.message + "（示例数据）", result.mapping)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolChip(label: String, onClick: () -> Unit) {
    Surface(
        color = themeColor(Color(0xFFEFF2F7), AppColors.ChipIdle),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            color = themeColor(Color(0xFF374151), AppColors.TextSecondary),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}


