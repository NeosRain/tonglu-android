package cn.tonglu.app.ui

import cn.tonglu.app.ui.components.AppTextField
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.featureAvailability
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.usesLiaodongData

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import cn.tonglu.app.data.jw.JwImportPlan
import cn.tonglu.app.data.schedule.courseCount
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ScheduleImportOptions(
    val pickSchool: (() -> Unit)?, val showJw: Boolean, val showLegacy: Boolean,
)

internal fun scheduleImportOptions(school: SchoolInfo?, select: () -> Unit): ScheduleImportOptions {
    val jw = school.featureAvailability(SchoolFeature.JW).canOpen
    return ScheduleImportOptions(select.takeIf { school == null }, jw, jw && school.usesLiaodongData())
}

internal enum class ScheduleImportBackTarget { Home, Close }

/** 导入子页返回时的去向：直接进文件页时关闭整个导入，否则回导入首页。 */
internal fun scheduleImportBackTarget(page: String, startWithFile: Boolean): ScheduleImportBackTarget =
    if (page == "file" && startWithFile) ScheduleImportBackTarget.Close else ScheduleImportBackTarget.Home

@Composable
internal fun ScheduleImportChoices(
    school: SchoolInfo?,
    options: ScheduleImportOptions,
    scan: () -> Unit,
    open: (String, String, String?) -> Unit,
    file: () -> Unit,
    otherSchools: () -> Unit,
    busy: Boolean,
    imported: Int? = null,
    importedAction: String = "去看课表",
    afterImport: () -> Unit = {},
) {
    val entry = SchoolDirectory.find(school?.name)
    val url = school?.jwUrl?.takeIf(String::isNotBlank) ?: entry?.url
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 已登录过教务时整个导入约 2 秒就结束，结果必须留在这页上（#119）。
        if (imported != null) ImportPrimaryCard("课表已更新", "共 $imported 门课", importedAction, afterImport)
        when {
            options.showLegacy -> ImportPrimaryCard(
                CampusServices.LEGACY_SCHOOL_NAME, "用企业微信扫码登录教务，课表自动导入",
                "企业微信扫码导入", scan,
            )
            options.showJw && school != null && !url.isNullOrBlank() -> ImportPrimaryCard(
                school.name, listOfNotNull(
                    entry?.guide ?: "在学校官网登录，打开课表后点「读取课表」",
                    "这个网站没有加密，别在公共 Wi‑Fi 下登录".takeIf { url.startsWith("http://") },
                ).joinToString("\n"), "打开教务",
                { open(url, school.name, school.jwSystem ?: "UNKNOWN") }, enabled = !busy,
            )
            options.pickSchool != null -> ImportPrimaryCard(
                "先选择学校，再从教务导入", null, "选择学校", options.pickSchool,
            )
        }
        Text("其他方式", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        AppSurface {
            ImportMethodRow("从其他课表导入", "WakeUp、拾光等课表软件导出的文件，或教务网页", file)
            if (options.showJw) {
                HorizontalDivider(Modifier.padding(horizontal = 18.dp))
                ImportMethodRow("其他学校教务", "选学校，或填写教务网址", otherSchools)
            }
        }
    }
}

@Composable
private fun ImportPrimaryCard(title: String, detail: String?, label: String, action: () -> Unit, enabled: Boolean = true) {
    AppSurface {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (detail != null) Text(detail, color = AppColors.TextSecondary)
            Button(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
                Text(label, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ImportMethodRow(title: String, detail: String, action: () -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = action)
        .padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = AppColors.TextSecondary)
    }
}

/** 学校入口和文件导入共用预览；仅用户确认后保存，不安装/执行远端适配脚本。 */
@Composable
fun ScheduleImportScreen(
    onClose: () -> Unit,
    onSave: (List<ParsedCourse>, Boolean, (Boolean, String) -> Unit) -> Unit,
    onSaveExternal: (ExternalSchedule, Boolean, (Boolean, String) -> Unit) -> Unit,
    onChildVisibilityChanged: (Boolean) -> Unit = {},
    startWithFile: Boolean = false,
    startWithScan: Boolean = false,
    session: ScheduleImportSession = remember { ScheduleImportSession() },
    onMetadata: () -> Unit = {},
    onFailure: (String) -> Unit = {},
    onViewSchedule: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val owner = SessionStore.currentOwner(context)
    val schools = LocalSchoolNavigation.current
    val schoolContext = schools?.school
    val options = scheduleImportOptions(schoolContext) { schools?.changeOpen = true }
    val (_, showJw, showLegacy) = options
    val prefs = remember { context.getSharedPreferences("schedule_school", android.content.Context.MODE_PRIVATE) }
    var route by rememberSaveable { mutableStateOf(if (startWithScan && showLegacy) "liaodong" else "home") }
    var page by rememberSaveable(startWithFile) { mutableStateOf(if (startWithFile) "file" else "home") }
    var imported by rememberSaveable { mutableStateOf<Int?>(null) }
    var resultPage by rememberSaveable { mutableStateOf("home") }
    var browserUrl by rememberSaveable { mutableStateOf("") }
    var browserTitle by rememberSaveable { mutableStateOf("") }
    var browserSystem by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(route, page, showJw, showLegacy) {
        if (page == "schools" && !showJw) page = "home"
        if (route == "liaodong" && !showLegacy || route == "browser" && !showJw) route = "home"
        onChildVisibilityChanged(route != "home" || page != "home")
    }
    DisposableEffect(Unit) { onDispose { onChildVisibilityChanged(false) } }
    var showSchools by rememberSaveable { mutableStateOf(false) }
    var schoolQuery by rememberSaveable { mutableStateOf("") }
    var school by rememberSaveable(owner) { mutableStateOf(prefs.getString("name@$owner", "").orEmpty()) }
    var address by rememberSaveable(owner, stateSaver = Saver<String, String>(
        save = { runCatching { ExternalScheduleParser.officialUrl(it) }.getOrDefault("") }, restore = { it },
    )) { mutableStateOf(prefs.getString("url@$owner", "").orEmpty()) }
    var payload by rememberSaveable { mutableStateOf("") }
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    var readAttempt by remember { mutableIntStateOf(0) }
    var parsed by remember { mutableStateOf<ExternalSchedule?>(null) }
    var messagePage by rememberSaveable { mutableStateOf("home") }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var replace by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun parse(text: String, read: (String) -> ExternalSchedule = ExternalScheduleParser::parse) {
        scope.launch {
            resultPage = page
            messagePage = page
            busy = true; parsed = null; message = null
            try { parsed = withContext(Dispatchers.Default) { read(text) } }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) { message = error.message ?: "无法识别课表，请检查文件" }
            finally { busy = false }
        }
    }
    fun openSchool(rawUrl: String, title: String, system: String? = null) {
        messagePage = page
        try {
            browserUrl = JwImportPlan(rawUrl, system).url
            if (system == null) address = browserUrl
            browserTitle = title
            browserSystem = system
            message = null
            route = "browser"
        } catch (error: IllegalArgumentException) {
            message = error.message
        } catch (error: IllegalStateException) {
            message = error.message
        }
    }
    LaunchedEffect(uri, readAttempt) {
        val selected = uri ?: return@LaunchedEffect
        resultPage = "file"
        messagePage = resultPage
        busy = true; message = null; parsed = null
        try {
            parsed = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(android.net.Uri.parse(selected))?.use {
                    ExternalScheduleParser.read(it)
                } ?: error("文件无法打开，请重新选择")
            }
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) { message = error.message ?: "读取文件失败，请重新选择" }
        finally { busy = false }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        if (selected != null) {
            uri = selected.toString()
            readAttempt++
        }
    }
    if (page == "schools" && showSchools && showJw) OriginAlertDialog(onDismissRequest = { showSchools = false }, title = { Text("辽宁高校") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextField(schoolQuery, { schoolQuery = it.take(80) }, label = { Text("搜索学校") }, singleLine = true,
                shape = OutlinedTextFieldDefaults.shape, colors = filledSearchFieldColors())
            Text("没有列出的学校，可以填写教务网址，或导入课表文件。", style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(SchoolDirectory.search(schoolQuery)) { entry ->
                    TextButton(onClick = { closeWith { school = entry.name; address = entry.url; showSchools = false; if (messagePage == page) message = null } }, modifier = Modifier.fillMaxWidth()) { Text(entry.name) }
                }
                if (SchoolDirectory.search(schoolQuery).isEmpty()) item { Text("未找到，可在下方填写学校官方地址") }
            }
        } }, confirmButton = { TextButton(onClick = this::dismiss) { Text("关闭") } })
    @Composable
    fun ImportPage(name: String, back: () -> Unit) {
        val listState = rememberLazyListState()
        val preview = parsed.takeIf { resultPage == name }
        LaunchedEffect(preview) {
            if (preview != null) listState.scrollToItem(1)
        }
        val surface = if (name == page) Modifier else Modifier.clearAndSetSemantics {}
        Surface(surface.fillMaxSize(), color = AppColors.CanvasOpaque) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
                    BackButton(onClick = back)
                    val title = when (name) {
                        "file" -> "从其他课表导入"
                        "schools" -> "其他学校教务"
                        else -> "导入课表"
                    }
                    Text(title, fontWeight = FontWeight.SemiBold)
                }
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (name == "home") item {
                        ScheduleImportChoices(
                            schoolContext, options, scan = { route = "liaodong" },
                            open = ::openSchool,
                            file = { page = "file" }, otherSchools = { page = "schools" }, busy = busy, imported = imported,
                            importedAction = if (onViewSchedule == null) "接着导入成绩" else "去看课表",
                            afterImport = onViewSchedule ?: back,
                        )
                    }
                    if (name == "schools" && showJw) item {
                        AppSurface {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(onClick = { showSchools = true }) { Text("选择辽宁高校") }
                                AppTextField(school, { school = it.take(80) }, label = { Text("学校名称") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                AppTextField(address, { address = it.take(2048) }, label = { Text("学校官方教务 HTTPS 地址") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                SchoolDirectory.liaoning.firstOrNull { it.name == school && it.url == address }?.let { entry ->
                                    Text(entry.guide, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                                }
                                Text("在官方页面自行登录，打开课表后点「读取课表」。无法识别时可使用导出文件。", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                                Button(enabled = !busy, onClick = {
                                    openSchool(address, school.ifBlank { "学校教务" })
                                }) { Text("打开学校教务") }
                            }
                        }
                    }
                    if (name == "file") item {
                        Text("支持 WakeUp 课程表（.wakeup_schedule、.csv）、拾光课程表（单课表 JSON），以及金智、正方、URP 教务的 JSON 和 HTML。文件只在本机解析，最多 2 MB。", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                        Text("迁移课程、周次、固定作息和开学日期；颜色、备注与学分暂不迁移。", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                        FilledTonalButton(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text("选择课表文件") }
                        AppTextField(payload, { payload = it.take(64_000) }, label = { Text("或粘贴课表 JSON / HTML") }, modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp), minLines = 2, maxLines = 5)
                        TextButton(enabled = !busy && payload.isNotBlank(), onClick = { uri = null; parse(payload) }) { Text("解析并预览") }
                    }
                    if (resultPage == name && busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (messagePage == name) message?.let { text -> item { Text(text, color = AppColors.TextSecondary) } }
                    preview?.let { data ->
                        item {
                            val wakeUpBackup = data.format == WakeUpImport.BACKUP_FORMAT
                            Text("导入预览 · ${data.courses.size} 条课程", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            if (data.courses.any { it.source == "demo" }) Text("示例课表 · 仅用于体验", color = AppColors.Accent)
                            Text(data.format + " · " + (if (data.periods.isEmpty()) "沿用当前作息，请核对下方时间" else "包含 ${data.periods.size} 节作息") +
                                (data.termStart?.let { " · 开学 $it" } ?: " · 沿用当前开学日期"), color = AppColors.TextSecondary)
                            if (data.periods.isNotEmpty()) Text(data.periods.joinToString("\n") { "第${it.period}节 ${it.start}–${it.end}" }, style = MaterialTheme.typography.bodySmall)
                            if (wakeUpBackup && data.periods.isNotEmpty()) Text("备份作息仅供预览，导入后沿用当前作息。", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                            data.warning?.let { Text(it, color = AppColors.TextSecondary) }
                            data.note?.let { Text(it, color = AppColors.TextSecondary) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(replace && data.warning == null, { replace = it }, enabled = !busy && data.warning == null)
                                Text(if (data.warning == null) "替换原导入课程（手动课程保留）" else "这份文件有无效记录，本次仅添加有效课程", modifier = Modifier.weight(1f))
                            }
                            Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                                busy = true
                                val savedData = if (wakeUpBackup) data.copy(periods = emptyList()) else data
                                onSaveExternal(savedData, replace && data.warning == null) { ok, result ->
                                    busy = false; messagePage = name; message = result
                                    if (ok) {
                                        val safeAddress = runCatching { ExternalScheduleParser.officialUrl(address) }.getOrDefault("")
                                        val saved = prefs.edit().putString("name@$owner", school).putString("url@$owner", safeAddress).commit()
                                        if (!saved) message = "$result；学校入口未记住，请重新填写"
                                        parsed = null; uri = null; payload = ""
                                    }
                                }
                            }) { Text(if (data.courses.any { it.source == "demo" }) "导入示例课表（${data.courses.size}条）" else "确认导入 ${data.courses.size} 条课程") }
                        }
                        items(data.courses) { course ->
                            Card(colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceOpaque)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(course.name, fontWeight = FontWeight.SemiBold)
                                    Text("${ScheduleText.weekdayLabel(course.weekday)} · ${course.startPeriod}-${course.endPeriod}节 · ${course.weekLabel()}")
                                    val slots = data.periods.ifEmpty { PeriodTable.slots() }
                                    Text("${slots.firstOrNull { it.period == course.startPeriod }?.start ?: "?"}–${slots.firstOrNull { it.period == course.endPeriod }?.end ?: "?"} · ${course.location ?: "未填写教室"}", color = AppColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ImportPage("home", onClose)
        if (page == "file" || page == "schools" && showJw) {
            ScheduleImportChild(onClose = {
                if (scheduleImportBackTarget(page, startWithFile) == ScheduleImportBackTarget.Close) onClose()
                else page = "home"
            }) { requestClose ->
                ImportPage(page, requestClose)
            }
        }
        when (route) {
            "liaodong" -> if (showLegacy) ScheduleImportChild(
                onClose = { if (startWithScan) onClose() else route = "home" },
                hidden = session.hidden,
            ) { requestClose ->
                LiaodongScheduleImportScreen(
                    allowBackground = !startWithScan,
                    onClose = requestClose,
                    session = session,
                    onMetadata = onMetadata,
                    onFailure = onFailure,
                    onSave = { courses, replace, done ->
                        onSave(courses, replace) { ok, result ->
                            if (ok) imported = courses.courseCount()
                            done(ok, result)
                        }
                    },
                )
            }
            "browser" -> if (showJw) {
                val plan = remember(browserUrl, browserSystem) { JwImportPlan(browserUrl, browserSystem) }
                CampusBrowserScreen(plan.url, browserTitle, { route = "home" },
                    initialDesktopMode = true, onReadPage = { html ->
                        route = "home"
                        uri = null
                        parse(html, plan::parse)
                    }, onReadSchedule = { schedule ->
                        route = "home"
                        uri = null
                        resultPage = page
                        message = null
                        parsed = schedule
                    })
            }
        }
    }
}

/** Keep the import chooser underneath; this child owns its own back progress and exit. */
@Composable
internal fun ScheduleImportChild(
    onClose: () -> Unit,
    hidden: Boolean = false,
    content: @Composable (() -> Unit) -> Unit,
) {
    val motion = if (hidden) null else rememberOverlayMotion(onClose = onClose, predictive = OverlayMotion.enabledState, selfDrag = false)
    val surfaceModifier = if (hidden) Modifier.fillMaxSize()
        else Modifier.fillMaxSize().overlayMotion(motion!!, fade = false, enter = OverlayEnter.Right)
    val requestClose: () -> Unit = if (motion == null) ({}) else motion::requestClose
    Surface(surfaceModifier, color = AppColors.CanvasOpaque) {
        content(requestClose)
    }
}
