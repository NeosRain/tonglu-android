package cn.tonglu.app.ui.learning

import android.util.Log
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.data.listening.QuestionAttempt
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.ThemeSystemBars
import cn.tonglu.app.ui.edgeSwipeBack
import cn.tonglu.app.ui.rememberEdgeBackProgressState
import cn.tonglu.app.ui.rememberOverlayMotionImpl
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class StudyMode(val title: String, val caption: String, val icon: ImageVector, val gradient: Brush) {
    Practice("一题一屏", "日常刷", Icons.Outlined.Article, practiceGradient),
    Recite("背诵", "名词简答", Icons.Outlined.MenuBook, flashGradient),
    Exam("模拟考", "考前练", Icons.Outlined.Timer, examGradient),
}

private data class StudySession(val mode: StudyMode, val saved: SavedBank, val resume: Int? = null, val review: ReviewSet? = null)

@Composable
internal fun QuizFloor(
    owner: String, exams: ExamStore, pulled: Boolean, floorState: HomeFloorState,
    changed: () -> Unit, close: () -> Unit, onLogin: () -> Unit,
) {
    val context = LocalContext.current
    val access = courseGuestAccess(owner)
    val schoolId = access.schoolId
    val store = remember(owner) { CourseBankStore(context, owner) }
    val scope = rememberCoroutineScope()
    val motion = rememberOverlayMotionImpl(close, predictive = OverlayMotion.enabledState, selfDrag = false,
        container = false, takePending = false)
    ThemeSystemBars(dark = true)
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
    var removing by remember(schoolId) { mutableStateOf<SavedBank?>(null) }
    var downloads by remember(owner, schoolId) { mutableStateOf(emptyList<SavedBank>()) }
    var history by remember { mutableStateOf(emptyList<QuestionAttempt>()) }
    var last by remember { mutableStateOf<LastPractice?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var picking by remember(schoolId) { mutableStateOf<StudyMode?>(null) }
    var session by remember(schoolId) { mutableStateOf<StudySession?>(null) }
    // 重建后只按 ID 从当前账号可读的本机题库恢复，避免把整份题库塞进 Bundle。
    var reciting by rememberSaveable(owner, schoolId) { mutableStateOf<String?>(null) }
    var browse by remember { mutableStateOf(false) }
    var review by remember(schoolId) { mutableStateOf<ReviewTab?>(null) }
    var bookVersion by remember { mutableIntStateOf(0) }
    var course by remember { mutableStateOf<String?>(null) }
    var upload by remember { mutableStateOf(false) }
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    val available = remember(owner, schoolId) { mutableStateMapOf<String, CourseBankInfo>() }
    val recommended = remember(owner, schoolId) { mutableStateMapOf<String, CourseBankInfo>() }
    val signedIn = owner != SessionStore.LOCAL_OWNER
    val readable = signedIn || schoolId != null
    var loaded by remember { mutableStateOf(!readable) }

    fun openImport() { upload = true }
    val updates by remember(owner, schoolId) {
        derivedStateOf { bankUpdates(downloads, available.values.toList()).associateBy { it.remote.id } }
    }
    val queue = remember(store, schoolId) {
        BankUpdateQueue(scope, { update ->
            val saved = store.download(update.remote, schoolId)
            downloads = downloads.map { if (it.info.id == saved.info.id) saved else it }
            last = store.lastPractice
            saved
        }, { Toast.makeText(context, it, Toast.LENGTH_LONG).show() })
    }
    val startBank = rememberBankStart(store, updates) { prompt ->
        queue.run(listOf(prompt.update), prompt.start)
    }
    fun begin(mode: StudyMode, bank: SavedBank, resume: Int? = null) {
        if (queue.busy) {
            Toast.makeText(context, "题库更新中，请稍后再试", Toast.LENGTH_SHORT).show()
            return
        }
        picking = null
        startBank(bank) { saved ->
            if (mode == StudyMode.Recite) reciting = saved.info.id
            session = StudySession(mode, saved, resume?.coerceAtMost(saved.bank.questions.lastIndex))
        }
    }

    LaunchedEffect(refresh, upcoming, owner, schoolId) {
        recommended.clear()
        available.clear()
        if (!readable) return@LaunchedEffect
        history = withContext(Dispatchers.IO) { store.practice.attempts() }
        val local = store.downloads()
        last = store.lastPractice
        downloads = local
        reciting?.let { id ->
            val saved = local.find { it.info.id == id }
            if (saved == null) reciting = null
            else session = StudySession(StudyMode.Recite, saved)
        }
        loaded = true
        // 与课程页一致：在线以可见列表为准，断网仍能做本机题。各门课独立加载。
        val courses = (upcoming.map { it.course } + local.map { it.info.courseName }).distinctBy(::courseKeyOf)
        courses.forEach { name ->
            launch {
                val key = courseKeyOf(name)
                try {
                    val remote = store.api.courseBanks(store.readBearer(schoolId), name, schoolId)
                    remote.forEach { available[it.id] = it }
                    topCourseBank(remote)?.let { recommended[key] = it }
                    val ids = remote.mapTo(mutableSetOf()) { it.id }
                    // 查询期间可能已更新，按可见性过滤当前列表，不写回查询前的旧版本。
                    downloads = downloads.filter {
                        courseKeyOf(it.info.courseName) != key || it.info.id in ids || it.info.id.startsWith("local:")
                    }
                } catch (e: IOException) {
                    Log.w("QuizFloor", "课程题库离线（${e.javaClass.simpleName}）")
                } catch (e: Exception) {
                    Log.w("QuizFloor", "课程题库不可见：${e.courseMessage()}")
                }
            }
        }
    }

    fun download(row: CourseBankInfo) {
        loading[row.id] = true
        message = null
        scope.launch {
            try {
                val saved = store.download(row, schoolId)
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
    val book = remember(banks, history, refresh, bookVersion) { ReviewBook.of(banks, history, store::favorites, store::guessed) }
    val progress = last?.available(ids)
    val emptyAction = floorEmptyAction(readable, banks.isNotEmpty())
    val papers = remember(banks, refresh) { banks.mapNotNull { bank -> store.mockExam(bank.info)?.let { bank to it } } }
    val list = rememberLazyListState()
    val exit = motion::requestClose
    val exitState = remember { FloorExitState() }
    val edge = rememberEdgeBackProgressState(motion.edge, holdOnCommit = true)
    val releasePx = remember { floorState.heldFrame?.paperPx ?: 0f }
    var entered by remember { mutableStateOf(false) }
    var interruptedAt by remember { mutableFloatStateOf(0f) }
    SideEffect {
        motion.beforeClose = {
            exitState.rebound?.cancel()
            if (pulled && !entered) interruptedAt = motion.enterState.value
            true
        }
    }
    LaunchedEffect(motion) {
        snapshotFlow { motion.enterState.value }.first { it == 1f }
        entered = true
        floorState.heldFrame = null
    }
    // 点击时先在首页上方滑入。完全遮住首页后再交换层级，上推和系统返回共用同一张纸。
    val behind = pulled || entered
    val frame by rememberUpdatedState<(Float) -> FloorTransition> { height ->
        val progress = motion.enterState.value
        when {
            interruptedAt > 0f -> floorReverse(releasePx, height, interruptedAt, progress)
            !entered -> floorEnter(pulled, releasePx, height, progress)
            else -> floorReturn(height, maxOf(exitState.shift, edge.value * height), 1f - progress)
        }
    }
    DisposableEffect(floorState, behind) {
        if (behind) floorState.transition = { frame(it) }
        onDispose {
            floorState.transition = null
            floorState.heldFrame = null
        }
    }
    Surface(Modifier.fillMaxSize().zIndex(if (behind) -1f else 0f)
        .edgeSwipeBack(motion.edge, enabled = motion.predictive && !motion.isClosing,
            preview = motion.predictive && !motion.reducedMotion)
        .graphicsLayer {
            val current = frame(size.height)
            translationY = current.floorPx
            alpha = current.floorAlpha
        }, color = floorInk, contentColor = floorColors.textPrimary) {
        Column(Modifier.fillMaxSize().background(floorGradient)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            FloorTitleRow(back = exit, browse = { browse = true }) {
                openImport()
            }
            QuizFloorExitList(list, exitState, pulled, isClosing = { motion.isClosing }, exit = exit) {
                if (updates.isNotEmpty()) item { BankUpdateBar(updates.values.toList(), queue) }
                item { FloorStatsRow(if (pulled && (!entered || !loaded)) floorState.overview.stats else stats) { review = ReviewTab.Wrong } }
                message?.let { item { Text(it, color = floorColors.textPrimary) } }
                if (emptyAction != null) item {
                    FloorPanel {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("📚", fontSize = 30.sp)
                            Text("还没有题库", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (readable) {
                                FloorLabel("按课程下载同学分享的题库")
                                FloorAction(emptyAction.title) { openImport() }
                            } else GuestBankActions(access, onLogin)
                        }
                    }
                }
                if (progress != null) item {
                    val saved = banks.first()
                    val resume = {
                        begin(StudyMode.Practice, saved, progress.startIndex)
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(resumeGradient)
                        .clickable(onClick = resume).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("继续上次", fontSize = 13.sp)
                            Text(progress.course, Modifier.weight(1f), fontSize = 13.sp,
                                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(progress.position, fontSize = 13.sp)
                        }
                        Text("第 ${progress.number} 题 · ${saved.info.title}", fontSize = 18.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(progress = { progress.number.toFloat() / progress.total },
                            modifier = Modifier.fillMaxWidth(), color = floorColors.accentInk,
                            trackColor = floorColors.textPrimary.copy(alpha = .18f))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FloorAction("继续刷", resume)
                            Spacer(Modifier.weight(1f))
                            Text(SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(progress.time)), fontSize = 12.sp)
                        }
                    }
                }
                if (banks.isNotEmpty()) item { ReviewBookEntry(book) { review = it } }
                item {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudyMode.entries.forEach { mode ->
                            Column(Modifier.weight(1f).fillMaxHeight().alpha(if (emptyAction == null) 1f else .5f)
                                .clip(RoundedCornerShape(16.dp)).background(mode.gradient).clickable {
                                    if (emptyAction == null) startQuizMode(banks, { picking = mode }) { begin(mode, it) }
                                    else Toast.makeText(context, "请先下载一份课程题库", Toast.LENGTH_SHORT).show()
                                }.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Icon(mode.icon, null, Modifier.size(26.dp), tint = floorColors.onAccent)
                                Spacer(Modifier.height(6.dp))
                                Text(mode.title, color = floorColors.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(if (emptyAction == null) mode.caption else "需先下载",
                                    color = floorColors.onAccent, fontSize = 12.sp, lineHeight = 17.sp)
                            }
                        }
                    }
                }
                items(papers) { (bank, paper) ->
                    FloorPanel(Modifier.clickable { begin(StudyMode.Exam, bank) }) {
                        val ended = paper.submitted || paper.remaining(System.currentTimeMillis()) == 0L
                        FloorLabel(if (ended) "模拟考 · 已交卷" else "进行中 · 模拟考")
                        Text(bank.info.title, fontWeight = FontWeight.Bold)
                        Text("已答 ${paper.answers.size}/${paper.ids.size}   ·   ${if (ended) "查看试卷" else "回到试卷"}  ›")
                    }
                }
                if (banks.isNotEmpty() || upcoming.isNotEmpty()) item {
                    FloorPanel {
                        Row {
                            FloorLabel(if (upcoming.isEmpty()) "我下载的题库" else "本周考试", Modifier.weight(1f))
                            if (upcoming.isNotEmpty()) FloorLabel("14 天内")
                        }
                        if (upcoming.isEmpty()) {
                            banks.forEach { bank ->
                                BankRow(bank.info, null, true, queue.busy, updates[bank.info.id],
                                    { queue.run(listOf(it)) }) { begin(StudyMode.Practice, bank) }
                            }
                        }
                        upcoming.forEach { exam ->
                            val row = recommended[courseKeyOf(exam.course)]
                            val saved = banks.find { it.info.id == row?.id }
                            val whenText = (if (exam.days == 0) "今天" else "${exam.days} 天后") + " " + exam.time.orEmpty()
                            if (row == null) Text("${exam.course}    $whenText", fontSize = 14.sp)
                            else BankRow(row, whenText, saved != null, loading[row.id] == true || (saved != null && queue.busy),
                                updates[row.id], { queue.run(listOf(it)) }) {
                                if (saved == null) download(row) else begin(StudyMode.Practice, saved)
                            }
                        }
                    }
                }
            }
        }
    }
    picking?.let { mode ->
        PickBank(mode, banks, { picking = null }, { picking = null; openImport() }) {
            begin(mode, it)
        }
    }
    review?.let { tab ->
        ReviewBookPage(book, tab, close = { review = null }, removeFavorite = { item ->
            val id = item.saved.info.id
            store.saveFavorites(id, store.favorites(id) - item.question.id)
            bookVersion++
        }) { set -> session = StudySession(StudyMode.Practice, set.saved, review = set) }
    }
    if (browse) MyBanksPage(banks, { browse = false; refresh++ }, { course = it }, { removing = it }, ::openImport,
        updates, queue.busy, { queue.run(listOf(it)) }, { begin(StudyMode.Practice, it) })
    removing?.let { bank ->
        RemoveBankDialog(bank, { removing = null }) {
            removing = null
            scope.launch { store.removeDownload(bank.info.id); refresh++ }
        }
    }
    if (upload && !signedIn) CourseBankPage("导入题库", { upload = false; refresh++ }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            CourseBankEntry(owner, store.api, null, onPracticeChanged = changed, onLogin = onLogin)
        }
    }
    if (upload && signedIn) CourseUpload(store, "", null, close = { upload = false; refresh++ }, onPracticeChanged = changed, published = {
        upload = false
        course = it
    })
    course?.let { CourseBankScreen(owner, it, changed, close = { course = null; refresh++ }, onLogin = onLogin) }
    session?.let { round ->
        val done = { session = null; refresh++; Unit }
        when (round.mode) {
            StudyMode.Practice -> CoursePractice(store, round.saved, false, history, changed, round.resume, round.review, done)
            StudyMode.Recite -> ReciteScreen(store, round.saved, changed) { reciting = null; done() }
            StudyMode.Exam -> MockExamScreen(store, round.saved, changed, done)
        }
    }
}

private fun LazyListState.remainingToBottomPx(): Float {
    if (!canScrollForward) return 0f
    val layout = layoutInfo
    val last = layout.visibleItemsInfo.lastOrNull()
    if (last == null || last.index != layout.totalItemsCount - 1) return Float.POSITIVE_INFINITY
    return (last.offset + last.size + layout.afterContentPadding - layout.viewportEndOffset).toFloat()
}

internal class FloorExitState {
    var shift by mutableFloatStateOf(0f)
    var rebound: Job? = null
}

@Composable
internal fun ColumnScope.QuizFloorExitList(
    list: LazyListState, state: FloorExitState, pulled: Boolean,
    isClosing: () -> Boolean, exit: () -> Unit, content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val velocityThreshold = ViewConfiguration.get(LocalContext.current).scaledMinimumFlingVelocity * 4f
    val push = remember(density, velocityThreshold) {
        with(density) { FloorExit(48.dp.toPx(), velocityThreshold, 24.dp.toPx()) }
    }
    val closing by rememberUpdatedState(isClosing)
    val onExit by rememberUpdatedState(exit)

    fun drag(delta: Float, canScrollForward: Boolean): Float {
        if (closing()) return 0f
        val consumed = push.drag(delta, canScrollForward)
        if (consumed != 0f) {
            state.rebound?.cancel()
            state.rebound = null
            state.shift = push.offsetPx
        }
        return consumed
    }

    val exitScroll = remember(list, push, state) {
        object : NestedScrollConnection {
            // 下拉先还原首页，上推只接列表滚到底后的余量。
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0f)
                    Offset(0f, drag(available.y, list.canScrollForward)) else Offset.Zero

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y < 0f)
                    Offset(0f, drag(available.y, list.canScrollForward)) else Offset.Zero

            override suspend fun onPreFling(available: Velocity): Velocity =
                if (state.shift > 0f) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    fun Modifier.exitGesture(fromBar: Boolean) = pointerInput(push, list, state, fromBar) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            push.start(if (fromBar) 0f else list.remainingToBottomPx())
            var dragging = false
            var cancelled = true
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (change.isConsumed) break
                    tracker.addPointerInputChange(change)
                    if (!change.pressed) {
                        cancelled = false
                        break
                    }
                    if (fromBar) {
                        // 越过触摸容差后接管点击，并把起推的那段距离一起交给首页。
                        val origin = if (dragging) change.previousPosition else down.position
                        val delta = change.position.y - origin.y
                        if (!dragging && abs(delta) <= viewConfiguration.touchSlop) continue
                        dragging = true
                        change.consume()
                        drag(delta, canScrollForward = false)
                    }
                }
            } finally {
                val moved = push.offsetPx > 0f
                val velocityY = if (moved && !cancelled) tracker.calculateVelocity().y else 0f
                val commit = push.release(velocityY)
                if (commit && !cancelled && !closing()) {
                    // 保留松手帧的位移，首页从这里继续上升。
                    onExit()
                } else if (moved && !closing()) {
                    state.rebound = scope.launch {
                        Animatable(state.shift).animateTo(0f, spring(
                            dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium,
                        )) { state.shift = value }
                    }
                }
            }
        }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().nestedScroll(exitScroll).exitGesture(fromBar = false),
        state = list, verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), content = content)
    Column(Modifier.fillMaxWidth().exitGesture(fromBar = true).clickable(onClick = exit)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
        .heightIn(min = 56.dp).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(44.dp, 4.dp).background(floorColors.textSecondary, RoundedCornerShape(2.dp)))
        FloorLabel(if (pulled) "上推回到首页" else "上推返回")
    }
}

@Composable
private fun FloorAction(title: String, click: () -> Unit) {
    Button(onClick = click, colors = ButtonDefaults.buttonColors(
        containerColor = floorColors.onAccent, contentColor = floorInk,
    )) { Text(title, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun FloorPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = floorColors.textPrimary.copy(alpha = .075f),
        contentColor = floorColors.textPrimary, border = BorderStroke(1.dp, floorColors.textPrimary.copy(alpha = .14f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
internal fun FloorLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = floorColors.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
}

@Composable
internal fun BankRow(row: CourseBankInfo, time: String?, local: Boolean, busy: Boolean,
                     update: BankUpdate? = null, onUpdate: (BankUpdate) -> Unit = {}, click: () -> Unit) {
    val rowClick = if (local) Modifier.clickable(enabled = !busy, onClick = click) else Modifier
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).then(rowClick), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(bankLabel(row.courseName, time ?: row.title), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (update != null) FloorLabel("${update.local.info.count} 题 · ${update.detail}")
            else FloorLabel("★ ${row.starCount} · ${row.authorName ?: "同学"} · ${row.count} 题")
        }
        Button(onClick = { if (update != null) onUpdate(update) else click() }, enabled = !busy, contentPadding = PaddingValues(horizontal = 14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = floorColors.accentInk, contentColor = floorColors.canvas)) {
            Text(if (update != null) "更新" else if (local) "已下载" else if (busy) "下载中" else "下载")
        }
    }
}

@Composable
internal fun PickBank(mode: StudyMode, banks: List<SavedBank>, dismiss: () -> Unit, browse: () -> Unit, start: (SavedBank) -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("${mode.title} · 选择题库") }, text = {
        if (banks.isEmpty()) Text("请先下载一份课程题库") else LazyColumn {
            items(banks) { bank ->
                Text(bankLabel(bank.info.courseName, bank.info.title), Modifier.fillMaxWidth()
                    .clickable { start(bank) }.padding(vertical = 14.dp))
            }
        }
    }, confirmButton = {
        if (banks.isEmpty()) TextButton(onClick = browse) { Text("导入题库") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("取消") } })
}

@Composable
internal fun MyBanksPage(banks: List<SavedBank>, close: () -> Unit, open: (String) -> Unit,
                         remove: (SavedBank) -> Unit, importBanks: () -> Unit,
                         updates: Map<String, BankUpdate> = emptyMap(), busy: Boolean = false,
                         update: (BankUpdate) -> Unit = {}, practice: (SavedBank) -> Unit = {}) {
    CourseBankPage("我的题库", close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (banks.isNotEmpty()) CourseBankCard {
                Text("我下载和导入的", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                banks.forEach { bank ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val next = updates[bank.info.id]
                        if (next != null) {
                            Column(Modifier.weight(1f).clickable(enabled = !busy) { practice(bank) }.padding(vertical = 10.dp)) {
                                Text(bankLabel(bank.info.courseName, bank.info.title))
                                Text("${bank.info.count} 题 · ${next.detail}", color = AppColors.TextSecondary)
                            }
                            Button(onClick = { update(next) }, enabled = !busy) { Text("更新") }
                        } else Text("${bank.info.title} · ${bank.info.count} 题  ›", Modifier.weight(1f)
                            .clickable(enabled = !busy) { open(bank.info.courseName) }.padding(vertical = 14.dp))
                        TextButton(enabled = !busy, onClick = { remove(bank) }) { Text("删除", color = AppColors.Danger) }
                    }
                }
            } else CourseBankCard {
                Text("还没有下载或导入的题库。")
                Button(onClick = importBanks, modifier = Modifier.fillMaxWidth()) { Text("导入题库") }
            }
        }
    }
}
