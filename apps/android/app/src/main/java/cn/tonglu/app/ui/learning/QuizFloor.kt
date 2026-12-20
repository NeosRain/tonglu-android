package cn.tonglu.app.ui.learning

import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.data.listening.QuestionAttempt
import cn.tonglu.app.ui.OverlayEnter
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberOverlayMotionImpl
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class StudyMode(val title: String, val caption: String, val icon: ImageVector) {
    Practice("一题一屏", "日常刷", Icons.Outlined.Article),
    Flash("闪卡", "背概念", Icons.Outlined.Style),
    Exam("模拟考", "考前练", Icons.Outlined.Timer),
}

private data class StudySession(val mode: StudyMode, val saved: SavedBank, val resume: Int? = null)

@Composable
internal fun QuizFloor(owner: String, exams: ExamStore, pulled: Boolean, changed: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val store = remember(owner) { CourseBankStore(context, owner) }
    val scope = rememberCoroutineScope()
    val motion = rememberOverlayMotionImpl(close, predictive = OverlayMotion.enabledState, selfDrag = false,
        container = !pulled, takePending = !pulled)
    val events by exams.events.collectAsState()
    var today by remember { mutableLongStateOf(ExamCountdown.todayEpochDay(fixedUtcPlus8 = false)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            today = ExamCountdown.todayEpochDay(fixedUtcPlus8 = false)
        }
    }
    val upcoming = remember(events, today) { floorExams(events, today) }
    var refresh by remember { mutableIntStateOf(0) }
    var downloads by remember { mutableStateOf(emptyList<SavedBank>()) }
    var history by remember { mutableStateOf(emptyList<QuestionAttempt>()) }
    var last by remember { mutableStateOf<LastPractice?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<StudyMode?>(null) }
    var session by remember { mutableStateOf<StudySession?>(null) }
    var browse by remember { mutableStateOf(false) }
    var course by remember { mutableStateOf<String?>(null) }
    var upload by remember { mutableStateOf(false) }
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    val recommended = remember { mutableStateMapOf<String, CourseBankInfo>() }
    val signedIn = owner != SessionStore.LOCAL_OWNER

    LaunchedEffect(refresh, upcoming) {
        recommended.clear()
        if (!signedIn) return@LaunchedEffect
        history = withContext(Dispatchers.IO) { store.practice.attempts() }
        val local = store.downloads()
        last = store.lastPractice
        downloads = local
        // 与课程页一致：在线以可见列表为准，断网仍能做本机题。各门课独立加载。
        val courses = (upcoming.map { it.course } + local.map { it.info.courseName }).distinctBy(::courseKeyOf)
        courses.forEach { name ->
            launch {
                val key = courseKeyOf(name)
                val cached = local.filter { courseKeyOf(it.info.courseName) == key }
                val visible = try {
                    val remote = store.api.courseBanks(store.bearer, name)
                    topCourseBank(remote)?.let { recommended[key] = it }
                    val ids = remote.mapTo(mutableSetOf()) { it.id }
                    cached.filter { it.info.id in ids }
                } catch (e: IOException) {
                    Log.w("QuizFloor", "课程题库离线（${e.javaClass.simpleName}）")
                    cached
                } catch (e: Exception) {
                    Log.w("QuizFloor", "课程题库不可见：${e.courseMessage()}")
                    cached
                }
                downloads = downloads.filterNot { courseKeyOf(it.info.courseName) == key } + visible
            }
        }
    }

    fun download(row: CourseBankInfo) {
        loading[row.id] = true
        message = null
        scope.launch {
            try {
                val saved = store.download(row)
                downloads = downloads.filterNot { it.info.id == row.id } + saved
            } catch (e: Exception) {
                message = e.courseMessage()
            } finally {
                loading.remove(row.id)
            }
        }
    }

    val banks = remember(downloads, last) {
        downloads.sortedWith(compareByDescending<SavedBank> { it.info.id == last?.bankId }.thenBy { it.info.title })
    }
    val ids = remember(banks) { banks.mapTo(mutableSetOf()) { it.info.id } }
    val stats = remember(history, ids, today) { quizFloorStats(history, ids, today) }
    val progress = last?.available(ids)
    val papers = remember(banks, refresh) { banks.mapNotNull { bank -> store.mockExam(bank.info)?.let { bank to it } } }
    val list = rememberLazyListState()
    val exit = motion::requestClose
    Surface(Modifier.fillMaxSize().overlayMotion(motion, enter = OverlayEnter.Top, fade = false,
        systemBarsDark = true, containerColor = floorInk), color = floorInk, contentColor = floorColors.textPrimary) {
        Column(Modifier.fillMaxSize().background(floorGradient).safeDrawingPadding().padding(horizontal = 16.dp)
            .pointerInput(list) {
                var push = 0f
                detectVerticalDragGestures(onDragStart = { push = 0f }, onDragEnd = {
                    if (push > 56.dp.toPx()) exit()
                }) { _, dy -> if (!list.canScrollForward) push = (push - dy).coerceAtLeast(0f) }
            }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("刷题室", Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { browse = true }) { Text("我的题库", color = floorColors.textPrimary) }
                TextButton(onClick = {
                    if (signedIn) upload = true else message = "登录并绑定本校后可上传出题"
                }) { Text("上传出题", color = floorColors.textPrimary) }
            }
            LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp)) {
                message?.let { item { Text(it, color = floorColors.textPrimary) } }
                items(papers) { (bank, paper) ->
                    FloorPanel(Modifier.clickable { session = StudySession(StudyMode.Exam, bank) }) {
                        val ended = paper.submitted || paper.remaining(System.currentTimeMillis()) == 0L
                        FloorLabel(if (ended) "模拟考 · 已交卷" else "进行中 · 模拟考")
                        Text(bank.info.title, fontWeight = FontWeight.Bold)
                        Text("已答 ${paper.answers.size}/${paper.ids.size}   ·   ${if (ended) "查看试卷" else "回到试卷"}  ›")
                    }
                }
                if (progress != null) item {
                    val saved = banks.first()
                    FloorPanel(Modifier.clickable {
                        session = StudySession(StudyMode.Practice, saved, progress.startIndex.coerceAtMost(saved.bank.questions.lastIndex))
                    }) {
                        Row {
                            FloorLabel("继续上次", Modifier.weight(1f))
                            FloorLabel(SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(progress.time)))
                        }
                        Text("${progress.course} · ${saved.info.title}", fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { progress.number.toFloat() / progress.total },
                            modifier = Modifier.fillMaxWidth(), color = floorColors.accentInk,
                            trackColor = floorColors.textPrimary.copy(alpha = .13f))
                        Row {
                            FloorLabel("${progress.position} 题", Modifier.weight(1f))
                            Text("继续  ›", fontSize = 14.sp)
                        }
                    }
                }
                item { FloorStatsRow(stats) }
                item {
                    FloorPanel {
                        FloorLabel(if (upcoming.isEmpty()) "我下载的题库" else "本周考试的课")
                        if (upcoming.isEmpty()) {
                            banks.forEach { bank ->
                                BankRow(bank.info, null, true, false) { session = StudySession(StudyMode.Practice, bank) }
                            }
                            if (banks.isEmpty()) TextButton(onClick = { browse = true }) {
                                Text(if (signedIn) "按课程找题库  ›" else "登录并绑定本校后可使用课程题库", color = floorColors.textPrimary)
                            }
                        }
                        upcoming.forEach { exam ->
                            val row = recommended[courseKeyOf(exam.course)]
                            val saved = banks.find { it.info.id == row?.id }
                            val whenText = (if (exam.days == 0) "今天" else "${exam.days} 天后") + " " + exam.time.orEmpty()
                            if (row == null) Text("${exam.course}    $whenText", fontSize = 14.sp)
                            else BankRow(row, whenText, saved != null, loading[row.id] == true) {
                                if (saved == null) download(row) else session = StudySession(StudyMode.Practice, saved)
                            }
                        }
                    }
                }
                item {
                    FloorLabel("刷题方式", Modifier.padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudyMode.entries.forEach { mode ->
                            FloorPanel(Modifier.weight(1f).clickable { picking = mode }) {
                                Icon(mode.icon, null, Modifier.align(Alignment.CenterHorizontally))
                                Text(mode.title, Modifier.align(Alignment.CenterHorizontally), fontSize = 14.sp)
                                FloorLabel(mode.caption, Modifier.align(Alignment.CenterHorizontally))
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clickable { exit() }.padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp, 4.dp).background(floorColors.textSecondary, RoundedCornerShape(2.dp)))
                FloorLabel(if (pulled) "上推回到首页" else "上推返回")
            }
        }
    }
    picking?.let { mode ->
        PickBank(mode, banks, { picking = null }, { picking = null; browse = true }) {
            session = StudySession(mode, it)
            picking = null
        }
    }
    if (browse) CourseBankPage("我的题库", { browse = false; refresh++ }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            CourseBankEntry(owner, store.api, if (signedIn) store.bearer else null, course) { course = it }
            banks.map { it.info.courseName }.distinctBy(::courseKeyOf).forEach { name ->
                TextButton(onClick = { course = name }) { Text("$name · 已下载  ›") }
            }
        }
    }
    if (upload) CourseUpload(store, "", null, close = { upload = false }, published = {
        upload = false
        course = it
    })
    course?.let { CourseBankScreen(owner, it, changed) { course = null; refresh++ } }
    session?.let { round ->
        val done = { session = null; refresh++; Unit }
        when (round.mode) {
            StudyMode.Practice -> CoursePractice(store, round.saved, false, history, changed, round.resume, done)
            StudyMode.Flash -> FlashcardScreen(store, round.saved, changed, done)
            StudyMode.Exam -> MockExamScreen(store, round.saved, changed, done)
        }
    }
}

@Composable
private fun FloorPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = floorColors.textPrimary.copy(alpha = .075f),
        contentColor = floorColors.textPrimary, border = BorderStroke(1.dp, floorColors.textPrimary.copy(alpha = .14f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun FloorLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = floorColors.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
private fun FloorStatsRow(stats: FloorStats) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("今日错题" to stats.wrong.toString(), "连续刷题" to "${stats.streak} 天", "本周正确率" to stats.weekly)
            .forEachIndexed { index, (label, value) ->
                FloorPanel(Modifier.weight(1f)) {
                    Text(value, Modifier.align(Alignment.CenterHorizontally), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        color = if (index == 0 && stats.wrong > 0) floorColors.danger else floorColors.textPrimary)
                    FloorLabel(label, Modifier.align(Alignment.CenterHorizontally))
                }
            }
    }
}

@Composable
private fun BankRow(row: CourseBankInfo, time: String?, local: Boolean, busy: Boolean, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${row.courseName} · ${time ?: row.title}", maxLines = 2, overflow = TextOverflow.Ellipsis)
            FloorLabel("★ ${row.starCount} · ${row.authorName ?: "同学"} · ${row.count} 题")
        }
        Button(onClick = click, enabled = !busy, contentPadding = PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = floorColors.accentInk, contentColor = floorColors.canvas)) {
            Text(if (local) "已下载" else if (busy) "下载中" else "下载")
        }
    }
}

@Composable
private fun PickBank(mode: StudyMode, banks: List<SavedBank>, dismiss: () -> Unit, browse: () -> Unit, start: (SavedBank) -> Unit) {
    var id by remember { mutableStateOf<String?>(null) }
    val selected = banks.find { it.info.id == id } ?: banks.firstOrNull()
    AlertDialog(onDismissRequest = dismiss, title = { Text("${mode.title} · 选择题库") }, text = {
        if (banks.isEmpty()) Text("请先下载一份课程题库") else LazyColumn {
            items(banks) { bank ->
                Row(Modifier.fillMaxWidth().clickable { id = bank.info.id }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(bank == selected, onClick = null)
                    Text("${bank.info.courseName} · ${bank.info.title}", Modifier.padding(start = 10.dp))
                }
            }
        }
    }, confirmButton = {
        if (selected == null) TextButton(onClick = browse) { Text("找题库") }
        else TextButton(onClick = { start(selected) }) { Text("开始") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}
