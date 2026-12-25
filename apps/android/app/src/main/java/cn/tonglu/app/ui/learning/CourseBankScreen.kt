package cn.tonglu.app.ui.learning

import cn.tonglu.app.ui.components.AppTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.listening.QuestionAttempt
import cn.tonglu.app.data.ScheduleStore
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.data.toFriendlyMessage
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

internal fun Exception.courseMessage(): String = when (this) {
    is CancellationException -> throw this
    is HttpException -> when (code()) {
        401 -> "请先登录"
        403 -> toFriendlyMessage().takeIf { text -> text.any { it in '\u4e00'..'\u9fff' } && !text.startsWith("请求失败") }
            ?: "请先绑定本校，或检查操作权限"
        429 -> "操作太频繁，请稍后再试"
        409 -> "你已经举报过这份题库"
        404 -> "题库不存在或已下架"
        else -> "请求失败（HTTP ${code()}）"
    }
    is IllegalStateException -> message ?: "操作失败"
    else -> "操作失败（${javaClass.simpleName}）"
}

/** 没输搜索词时列出本机课表和本校有题库的课，有题库的在前。 */
internal fun sharedCourseNames(schedule: List<String>, shared: List<String>): List<String> {
    val keys = shared.mapTo(mutableSetOf(), ::courseKeyOf)
    return (schedule + shared).distinctBy(::courseKeyOf).sortedByDescending { courseKeyOf(it) in keys }
}

@Composable
internal fun courseGuestAccess(owner: String): GuestAccess {
    val schools = LocalSchoolNavigation.current
    return if (owner == SessionStore.LOCAL_OWNER) guestAccess(schools?.school, schools?.scan)
    else GuestAccess(false, null)
}

@Composable
internal fun GuestBankActions(access: GuestAccess, onLogin: (() -> Unit)? = null) {
    val schools = LocalSchoolNavigation.current ?: return
    if (access.canScan) Button(onClick = { schools.requestScan = true }) {
        Text("企业微信扫码，免注册使用")
    }
    // 刷题室是深色面板，默认的灰字在浅色主题下看不见（#120）。
    OutlinedButton(onClick = onLogin ?: schools.login,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current)) {
        Text("去登录")
    }
}

@Composable
internal fun CourseBankEntry(owner: String, api: CourseBankApi, bearer: String?,
                             afterSchedule: @Composable () -> Unit = {}, onLogin: (() -> Unit)? = null,
                             onPracticeChanged: () -> Unit) {
    val access = courseGuestAccess(owner)
    val schoolId = access.schoolId
    val opened = remember(owner, schoolId) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var query by rememberSaveable(owner) { mutableStateOf("") }
    val store = remember(owner) { CourseBankStore(context, owner, api) }
    val term = query.trim()
    var names by remember(owner, schoolId, bearer, term) { mutableStateOf(listOf(term).filter(String::isNotBlank)) }
    var counts by remember(owner, schoolId, bearer, term) { mutableStateOf(emptyMap<String, Int>()) }
    var banks by remember(owner, schoolId, bearer, term) { mutableStateOf<ScheduleBanks?>(null) }
    var failures by remember(owner, schoolId, bearer, term) { mutableStateOf(emptyMap<String, String>()) }
    var error by remember(owner, schoolId, bearer, term) { mutableStateOf<String?>(null) }
    LaunchedEffect(owner, term, opened.value, schoolId, bearer) {
        if (opened.value != null || (bearer == null && schoolId == null)) return@LaunchedEffect
        error = null
        banks = null
        failures = emptyMap()
        counts = emptyMap()
        try {
            val schedule = if (term.isEmpty()) ScheduleStore(context, owner).loadCourses()
                .map { it.name }.distinctBy(::courseKeyOf) else emptyList()
            names = if (term.isEmpty()) schedule else listOf(term)
            if (term.isNotEmpty()) delay(300)
            val rows = api.bankCourses(bearer, term, schoolId)
            counts = rows.associate { courseKeyOf(it.courseName) to it.count }
            val shared = rows.map { it.courseName }
            if (term.isNotEmpty()) {
                names = (names + shared).distinctBy(::courseKeyOf)
                val key = courseKeyOf(term)
                if (key !in counts) {
                    val count = if (rows.size < 50) 0 else api.courseBanks(bearer, term, schoolId).size
                    counts = counts + (key to count)
                }
                return@LaunchedEffect
            }
            val keys = schedule.mapTo(mutableSetOf(), ::courseKeyOf)
            names = sharedCourseNames(schedule, shared).filterNot { courseKeyOf(it) in keys }
            val details = api.scheduleBankDetails(bearer, schoolId, schedule, rows) { name, e ->
                failures = failures + (name to e.courseMessage())
            }
            banks = scheduleBanks(schedule.filterNot { it in failures }, details, store::downloadedIds)
        } catch (e: Exception) {
            error = e.courseMessage()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        banks?.let { result ->
            key(owner, schoolId, bearer) {
                ScheduleBankCard(result.rows, schoolId, { opened.value = it }, onPracticeChanged) { info, school ->
                    store.download(info, school)
                }
                if (result.missing.isNotEmpty()) MissingCourses(result.missing) { opened.value = it }
            }
        }
        afterSchedule()
        CourseBankCard {
            Text("从全校分享导入", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (bearer == null && schoolId == null) GuestBankActions(access, onLogin) else {
                AppTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("搜索课程名") })
                error?.let { Text(it, color = AppColors.Danger) }
                failures.forEach { (name, reason) ->
                    Text("$name · 查询失败 · $reason", Modifier.fillMaxWidth().clickable { opened.value = name }
                        .padding(vertical = 10.dp), color = AppColors.Danger)
                }
                val result = banks
                val loading = term.isEmpty() && result == null && error == null
                when {
                    loading -> Text("正在查询本校题库…")
                    names.isEmpty() -> Text("输入任意课程名开始刷题或导入题库", color = AppColors.TextSecondary)
                    result != null && (result.rows.isNotEmpty() || result.missing.isNotEmpty() || failures.isNotEmpty()) ->
                        Text("本校其他课", fontWeight = FontWeight.Bold)
                }
                SharedCourses(owner, if (loading) emptyList() else names, counts, opened, onLogin, onPracticeChanged)
            }
        }
    }
}

@Composable
private fun MissingCourses(names: List<String>, open: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    CourseBankCard {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("另外 ${names.size} 门课还没有题库")
                Text("有资料？导入后能分享给同学", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (expanded) "收起" else "›")
        }
        if (expanded) names.forEach { name ->
            Text(name, Modifier.fillMaxWidth().clickable { open(name) }.padding(vertical = 10.dp))
        }
    }
}

@Composable
internal fun ScheduleBankCard(initial: List<ScheduleBank>, schoolId: String?, open: (String) -> Unit,
                              onPracticeChanged: () -> Unit, download: suspend (CourseBankInfo, String?) -> Unit) {
    if (initial.isEmpty()) return
    val scope = rememberCoroutineScope()
    var rows by remember(initial) { mutableStateOf(initial) }
    var progress by remember(initial) { mutableStateOf<String?>(null) }
    var failed by remember(initial) { mutableStateOf(emptyList<String>()) }
    val changed by rememberUpdatedState(onPracticeChanged)
    val pending = rows.filterNot { it.downloaded }
    CourseBankCard {
        Text("你的课表有 ${rows.size} 门课能刷", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("同学分享 · 共 ${rows.sumOf { it.info.count }} 题", color = AppColors.TextSecondary)
        rows.forEachIndexed { index, row ->
            if (index > 0) HorizontalDivider(color = AppColors.Divider)
            Row(Modifier.fillMaxWidth().clickable { open(row.name) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(row.name, Modifier.weight(1f))
                Text(row.label, color = if (row.downloaded) AppColors.AccentInk else AppColors.TextSecondary)
            }
        }
        if (failed.isNotEmpty()) Text("${failed.size} 门没下成 · ${failed.joinToString("、")}", color = AppColors.Danger)
        if (pending.isEmpty()) {
            Text("课表上的题库都下好了")
        } else {
            Button(modifier = Modifier.fillMaxWidth(), enabled = progress == null, onClick = {
                if (progress != null) return@Button
                scope.launch {
                    failed = emptyList()
                    val errors = mutableListOf<String>()
                    var saved = false
                    try {
                        pending.forEachIndexed { index, row ->
                            progress = "正在下载 ${index + 1}/${pending.size}"
                            try {
                                download(row.info, schoolId)
                                saved = true
                                rows = rows.map { if (it == row) it.copy(downloaded = true) else it }
                            } catch (e: Exception) {
                                errors += "${row.name}（${e.courseMessage()}）"
                            }
                        }
                    } finally {
                        if (saved) changed()
                    }
                    failed = errors
                    progress = null
                }
            }) {
                Text(progress ?: when {
                    failed.isNotEmpty() -> "重试"
                    pending.size == rows.size -> "一键下载 ${pending.size} 门"
                    else -> "一键下载其余 ${pending.size} 门"
                })
            }
        }
    }
}

@Composable
internal fun SharedCourses(owner: String, names: List<String>, counts: Map<String, Int>,
                           opened: MutableState<String?>, onLogin: (() -> Unit)? = null,
                           onPracticeChanged: () -> Unit) {
    names.forEach { name ->
        Row(Modifier.fillMaxWidth().clickable { opened.value = name }.padding(vertical = 10.dp)) {
            Text(name, Modifier.weight(1f))
            Text("本校 ${counts[courseKeyOf(name)] ?: "—"} 份  ›", color = AppColors.TextSecondary)
        }
    }
    opened.value?.let { course ->
        CourseBankScreen(owner, course, onPracticeChanged, onLogin) { opened.value = null }
    }
}

@Composable
internal fun CourseBankCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = AppColors.Surface,
        contentColor = AppColors.TextPrimary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
internal fun CourseBankPage(title: String, close: () -> Unit, actions: @Composable RowScope.() -> Unit = {},
                      content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
            Column(Modifier.safeDrawingPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 880.dp).fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onClick = close, contentDescription = "返回")
                    Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                    actions()
                }
                Column(Modifier.widthIn(max = 880.dp).fillMaxSize(), content = content)
            }
        }
    }
}

private fun CourseBankInfo.distribution() = typeCounts.entries.joinToString("  ") {
    "${courseTypes[it.key]} ${it.value}"
}

@Composable
internal fun CourseBankScreen(owner: String, course: String, onPracticeChanged: () -> Unit,
                              onLogin: (() -> Unit)? = null, close: () -> Unit) {
    val access = courseGuestAccess(owner)
    if (owner == SessionStore.LOCAL_OWNER && access.schoolId == null) {
        CourseBankPage(course, close) {
            CourseBankCard(Modifier.padding(16.dp)) { GuestBankActions(access, onLogin) }
        }
        return
    }
    key(owner, course, access.schoolId) {
        ReadableCourseBank(owner, course, access.schoolId, onPracticeChanged, close)
    }
}

@Composable
private fun ReadableCourseBank(owner: String, course: String, schoolId: String?, onPracticeChanged: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember(owner) { CourseBankStore(context, owner) }
    val scope = rememberCoroutineScope()
    var remote by remember { mutableStateOf(emptyList<CourseBankInfo>()) }
    var local by remember { mutableStateOf(emptyList<SavedBank>()) }
    var attempts by remember { mutableStateOf(emptyList<QuestionAttempt>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<CourseBankInfo?>(null) }
    var practice by remember { mutableStateOf<SavedBank?>(null) }
    var summary by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedBank?>(null) }
    var mine by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<SavedBank?>(null) }
    var proofing by remember { mutableStateOf<SavedBank?>(null) }
    val jobs by CourseImportJob.states.collectAsState()
    val importing = jobs[owner]?.running == true

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                message = e.courseMessage()
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(refresh) {
        busy = true
        try {
            attempts = withContext(Dispatchers.IO) { store.practice.attempts() }
            val downloads = store.downloads(course)
            remote = try {
                store.api.courseBanks(store.readBearer(schoolId), course, schoolId)
            } catch (e: java.io.IOException) {
                local = downloads
                message = "网络不可用，显示本机下载的题库（${e.javaClass.simpleName}）"
                remote = emptyList()
                return@LaunchedEffect
            }
            val visible = remote.map { it.id }.toSet()
            local = downloads.filter { it.info.id in visible || it.info.id.startsWith("local:") }
        } catch (e: Exception) {
            local = emptyList()
            remote = emptyList()
            message = e.courseMessage()
        } finally {
            busy = false
        }
    }

    suspend fun fetch(row: CourseBankInfo): SavedBank {
        val saved = store.download(row, schoolId)
        local = local.filterNot { it.info.id == row.id } + saved
        remote = remote.map { if (it.id == row.id) it.copy(downloadCount = it.downloadCount + 1) else it }
        return saved
    }

    fun download(row: CourseBankInfo, edit: Boolean = false) = runAction {
        val saved = fetch(row)
        if (edit) { editing = saved; uploading = true }
    }

    val updates = bankUpdates(local, remote).associateBy { it.remote.id }
    val startBank = rememberBankStart(store, updates) { prompt ->
        runAction {
            val saved = try {
                fetch(prompt.update.remote)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, e.courseMessage(), android.widget.Toast.LENGTH_LONG).show()
                prompt.update.local
            }
            prompt.start(saved)
        }
    }
    fun open(saved: SavedBank, showSummary: Boolean) {
        summary = showSummary
        if (showSummary) practice = saved else startBank(saved) { practice = it }
    }

    CourseBankPage(course, close, actions = {
        TextButton(onClick = { if (schoolId == null) mine = !mine else message = "请先登录" }) { Text(if (mine) "全部" else "我的上传") }
        TextButton(onClick = { message = null; refresh++ }, enabled = !busy) { Text("刷新") }
    }) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it, Modifier.padding(16.dp)) }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!mine) {
                    item { Text("我已下载", fontWeight = FontWeight.Bold) }
                    if (local.isEmpty()) item { Text("下载本课题库后即可练习", color = AppColors.TextSecondary) }
                    items(local) { saved ->
                        val stats = remember(saved, attempts) {
                            PracticeSummary.of(saved.info.id, saved.bank, emptyList(), attempts)
                        }
                        val done = remember(saved, attempts) {
                            val keys = attempts.map { it.questionKey }.toSet()
                            saved.bank.questions.count { "${saved.info.id}:${it.id}" in keys }
                        }
                        CourseBankCard {
                            Text(saved.info.title + if (saved.info.id.startsWith("local:")) " · 本机" else "", fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(progress = { done.toFloat() / saved.info.count }, modifier = Modifier.fillMaxWidth())
                            Text("$done / ${saved.info.count} · 正确率 ${stats.total.percent}%")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { removing = saved }, enabled = !busy) { Text("删除", color = AppColors.Danger) }
                                // 导入结果只在内存里；草稿还在就能从这里回去校对和发布（#101）。
                                if (!importing && store.canReview(saved.info)) TextButton(onClick = { proofing = saved }, enabled = !busy) { Text("校对") }
                                Spacer(Modifier.weight(1f))
                                TextButton(enabled = !busy, onClick = { open(saved, true) }) { Text("总结") }
                                Button(enabled = !busy, onClick = { open(saved, false) }) { Text("刷题") }
                            }
                        }
                    }
                }
                item { Text(if (mine) "我的上传" else "本校热门", fontWeight = FontWeight.Bold) }
                val rows = remote.filter { !mine || it.mine }
                if (rows.isEmpty() && !busy) item { Text("暂无题库", color = AppColors.TextSecondary) }
                items(rows) { row ->
                    val saved = local.find { it.info.id == row.id }
                    CourseBankCard(Modifier.clickable(enabled = !busy) { detail = row }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(row.title, fontWeight = FontWeight.Bold)
                                Text("${row.authorName ?: "同学"} · ${row.count} 题 · v${row.version}" +
                                    if (row.status == "REVIEWING") " · 审核中" else "", color = AppColors.TextSecondary)
                            }
                            val latest = row.id !in updates
                            Button(enabled = !busy, onClick = {
                                if (saved != null && latest) open(saved, false) else download(row)
                            }) { Text(if (saved == null) "下载" else if (latest) "刷题" else "更新") }
                        }
                        Text(row.distribution(), style = MaterialTheme.typography.bodySmall)
                        Text("${if (row.starred) "★" else "☆"} ${row.starCount}   ·   下载 ${row.downloadCount}   ·   详情 ›",
                            color = AppColors.TextSecondary)
                    }
                }
            }
            Button(onClick = {
                if (schoolId != null) message = "请先登录" else { editing = null; uploading = true }
            },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                Text(if (importing) "查看导入进度" else "＋ 导入题库")
            }
        }
    }

    detail?.let { row ->
        BankDetail(row, { detail = null }, edit = {
            detail = null
            val saved = local.find { it.info.id == row.id && it.info.version == row.version }
            if (saved == null) download(row, true) else { editing = saved; uploading = true }
        }, delete = {
            detail = null
            runAction {
                store.delete(row.id)
                remote = remote.filterNot { it.id == row.id }
                local = local.filterNot { it.info.id == row.id }
                message = "已删除"
            }
        }, star = {
            detail = null
            runAction { store.toggleStar(row); refresh++ }
        }, report = { reason ->
            detail = null
            runAction { store.api.reportBank(store.bearer, row.id, BankReport(reason)); message = "已提交举报" }
        })
    }
    proofing?.let { saved ->
        CourseDraftPage(store, saved.info.courseName, null, close = { proofing = null; refresh++ }, published = {
            proofing = null
            message = "已提交到「$it」，审核通过后同学可见"
            refresh++
        })
    }
    removing?.let { saved ->
        RemoveBankDialog(saved, { removing = null }) {
            removing = null
            runAction {
                store.removeDownload(saved.info.id)
                local = local.filterNot { it.info.id == saved.info.id }
                message = "已从本机删除"
            }
        }
    }
    practice?.let { saved ->
        val current = remote.find { it.id == saved.info.id && it.version == saved.info.version } ?: saved.info
        CoursePractice(store, saved.copy(info = current), summary, attempts, onPracticeChanged) {
            practice = null
            message = null
            refresh++
        }
    }
    if (uploading) CourseUpload(store, course, editing, close = { uploading = false; refresh++ }, onPracticeChanged = onPracticeChanged, published = {
        uploading = false
        message = "已提交到「$it」，审核通过后同学可见"
        refresh++
    })
}

@Composable
internal fun RemoveBankDialog(saved: SavedBank, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text("删除「${saved.info.title}」？") },
        text = {
            Text(if (saved.info.id.startsWith("local:")) "这份题库和它的校对草稿只存在本机，删除后不能恢复。已经发布给同学的不受影响。"
                else "只删除本机的下载，之后可以重新下载。")
        },
        confirmButton = { TextButton(onClick = confirm) { Text("删除", color = AppColors.Danger) } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } })
}

internal suspend fun CourseBankStore.toggleStar(row: CourseBankInfo): CourseBankInfo {
    val result = if (row.starred) api.unstarBank(bearer, row.id) else api.starBank(bearer, row.id)
    return row.copy(starred = result.starred, starCount = result.starCount)
}

@Composable
private fun BankDetail(row: CourseBankInfo, close: () -> Unit, edit: () -> Unit, delete: () -> Unit,
                       star: () -> Unit, report: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text(row.title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("${row.authorName ?: "同学"} · ${row.count} 题 · v${row.version}")
            Text(row.distribution())
            row.description?.let { Text(it) }
            Row {
                TextButton(onClick = star) { Text("${if (row.starred) "★" else "☆"} ${row.starCount}") }
                Box {
                    TextButton(onClick = { menu = true }) { Text("…") }
                    DropdownMenu(menu, { menu = false }) {
                        mapOf("COPYRIGHT" to "侵权", "WRONG_ANSWER" to "答案错误", "SPAM" to "广告", "OTHER" to "其他")
                            .forEach { entry ->
                                DropdownMenuItem(text = { Text("举报 · ${entry.value}") },
                                    onClick = { menu = false; reason = entry.key })
                            }
                    }
                }
            }
            if (row.mine) Row {
                TextButton(onClick = edit) { Text("编辑新版本") }
                TextButton(onClick = { deleting = true }) { Text("删除", color = AppColors.Danger) }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("关闭") } })
    if (deleting || reason != null) AlertDialog(onDismissRequest = close,
        title = { Text(if (deleting) "确认删除这份题库？" else "确认举报这份题库？") },
        confirmButton = { TextButton(onClick = { if (deleting) delete() else reason?.let(report) }) { Text("确认") } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } })
}
