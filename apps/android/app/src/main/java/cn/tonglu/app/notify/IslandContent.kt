package cn.tonglu.app.notify

import cn.tonglu.app.data.books.BookRequestStatus
import cn.tonglu.app.data.coursebank.ImportBatch
import cn.tonglu.app.data.exam.ExamCategory
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.focus.PomodoroClock
import cn.tonglu.app.data.focus.PomodoroPhase
import cn.tonglu.app.data.focus.PomodoroState
import cn.tonglu.app.data.books.formatBookYuan
import cn.tonglu.app.data.update.UpdateTransfer
import cn.tonglu.app.data.update.UpdateUiState
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class IslandScene(val label: String) {
    Course("课程倒计时"), BookTrade("二手书交易"), Pomodoro("番茄钟"), Competition("竞赛报名截止"),
    Exam("考试当天"), Listening("听力与朗读"), Recording("课堂录音转写"),
    CourseImport("导入题库"), AppUpdate("应用更新"),
}

data class IslandLink(val destination: String, val id: String? = null, val requestId: String? = null)

internal data class IslandOpenRequest(val owner: String, val link: IslandLink)

enum class IslandAction(val label: String) {
    Contact("联系对方"), Pause("暂停"), Resume("继续"), End("结束"), StopRecording("停止"),
    CancelDownload("取消"), InstallUpdate("安装"),
}

data class IslandSpec(
    val chipLeft: String,
    val chipRight: String? = null,
    val title: String,
    val text: String,
    val progress: Int? = null,
    val progressMax: Int = 100,
    val actions: List<IslandAction> = emptyList(),
    val deepLink: IslandLink,
    val endsAt: Long? = null,
    val startedAt: Long? = null,
    val expiresAt: Long? = endsAt,
    val dismissible: Boolean = false,
)

data class IslandBook(
    val listingId: String,
    val title: String,
    val price: Int,
    val status: BookRequestStatus,
    val seller: Boolean,
    val terminalAt: Long? = null,
    val canContact: Boolean = status == BookRequestStatus.ACCEPTED,
    val requestId: String? = null,
)

internal val BookRequestStatus.unfinished: Boolean
    get() = this == BookRequestStatus.PENDING || this == BookRequestStatus.ACCEPTED

internal fun bookTradePollMinutes(loggedIn: Boolean, statuses: List<BookRequestStatus>): Long? =
    15L.takeIf { loggedIn && statuses.any { it.unfinished } }

private enum class UpdatePhase { Preparing, Delta, Full, Verifying, Ready, Failed, Idle }

private fun UpdateUiState.phase() = when {
    ready -> UpdatePhase.Ready
    !downloading -> if (error != null && transfer != null) UpdatePhase.Failed else UpdatePhase.Idle
    transfer == UpdateTransfer.CheckingBase -> UpdatePhase.Preparing
    progress == 100 -> UpdatePhase.Verifying
    transfer == UpdateTransfer.Delta -> UpdatePhase.Delta
    else -> UpdatePhase.Full
}

internal fun shouldPublishUpdate(previous: UpdateUiState?, current: UpdateUiState, elapsedMs: Long): Boolean =
    previous == null || previous.phase() != current.phase() ||
        previous.progress != current.progress && elapsedMs >= 1000

object IslandContent {
    internal fun appUpdate(state: UpdateUiState): IslandSpec? {
        val release = state.release ?: return null
        val base = IslandSpec("更新", title = "正在准备更新", text = release.versionName, deepLink = IslandLink("app-update"))
        return when (state.phase()) {
            UpdatePhase.Idle -> null
            UpdatePhase.Preparing -> base
            UpdatePhase.Verifying -> base.copy(title = "正在校验安装包")
            UpdatePhase.Ready -> base.copy(title = "新版本下好了", chipRight = "可安装",
                actions = listOf(IslandAction.InstallUpdate), dismissible = true)
            UpdatePhase.Failed -> base.copy(title = "更新没下完", text = "已保留进度，点按继续", dismissible = true)
            UpdatePhase.Full, UpdatePhase.Delta -> {
                val total = state.transferBytes ?: release.size
                val format = if (total < 10_000_000) "%.1f" else "%.0f"
                fun mb(bytes: Long) = String.format(Locale.ROOT, format, bytes / 1_000_000.0)
                base.copy(title = "正在下载新版本", chipRight = "${state.progress}%", progress = state.progress,
                    text = "${release.versionName} · ${mb(state.downloadedBytes)} / ${mb(total)} MB",
                    actions = listOf(IslandAction.CancelDownload))
            }
        }
    }

    internal const val COURSE_WINDOW = 15 * 60_000L
    private const val DAY_MS = 24 * 60 * 60_000L
    internal const val COMPETITION_WINDOW = DAY_MS
    private const val EXAM_WINDOW = 3 * 60 * 60_000L
    internal const val TRADE_WINDOW = 10 * 60_000L
    private val beijing = TimeZone.getTimeZone("GMT+08:00")
    private val utc = TimeZone.getTimeZone("UTC")
    private val examTime = Regex("""^\s*(\d{1,2})[:：](\d{2})(?!\d)""")

    private val roomAnnotation = Regex("""[(（][^)）]*[)）]""")

    internal fun shortRoom(location: String): String =
        location.replace(roomAnnotation, "").filterNot { it == '_' || it.isWhitespace() }

    internal fun courseImport(batch: ImportBatch?, now: Long = System.currentTimeMillis()): IslandSpec? {
        batch ?: return null
        val total = batch.rows.size
        val finished = batch.rows.count { !it.running }
        val progress = if (!batch.running) null else if (total == 0) 0 else
            batch.rows.sumOf { if (it.running) it.progress else 100 } / total
        val text = if (batch.running) {
            val index = batch.rows.indexOfFirst { it.running }.let { if (it < 0) batch.rows.lastIndex else it }
            val current = batch.rows.getOrNull(index)
            when {
                current == null -> "正在读取文件"
                total == 1 -> current.course
                else -> "${current.course} · 第 ${index + 1}/$total 门"
            }
        } else {
            val failed = batch.rows.count { it.failed }
            "${finished - failed} 门转完" + if (failed > 0) " · $failed 门失败" else ""
        }
        return IslandSpec(
            chipLeft = if (batch.running) "导题" else "题库导入完成",
            chipRight = progress?.let { "$it%" },
            title = if (batch.running) "正在导入题库" else "题库导入完成", text = text,
            progress = progress,
            deepLink = IslandLink("course-import"),
            expiresAt = if (batch.running) null else now + 10 * 60_000L,
        )
    }

    fun course(alarm: ClassAlarm, now: Long): IslandSpec? {
        val start = alarm.fireAt + alarm.leadMinutes * 60_000L
        if (start - now !in 1..COURSE_WINDOW) return null
        return IslandSpec(
            chipLeft = "${alarm.startText} 上课",
            chipRight = alarm.location?.let(::shortRoom)?.takeIf(String::isNotBlank),
            title = alarm.courseName,
            text = listOfNotNull("${alarm.startText} 上课", alarm.location, alarm.teacher).filter(String::isNotBlank).joinToString(" · "),
            progress = elapsedProgress(start, now, COURSE_WINDOW),
            deepLink = IslandLink("course"),
            endsAt = start,
        )
    }

    fun book(trade: IslandBook, now: Long): IslandSpec? {
        val expiry = if (trade.status.unfinished) null else (trade.terminalAt ?: return null) + TRADE_WINDOW
        if (expiry != null && now >= expiry) return null
        val state = when (trade.status) {
            BookRequestStatus.PENDING -> if (trade.seller) "待处理" else "等卖家"
            BookRequestStatus.ACCEPTED -> "待面交"
            else -> trade.status.label
        }
        val price = if (trade.price == 0) "免费" else "¥" + formatBookYuan(trade.price)
        return IslandSpec(
            chipLeft = "${shortName(trade.title)} $price",
            chipRight = state,
            title = "《${trade.title}》 · $price",
            text = state,
            progress = when (trade.status) {
                BookRequestStatus.PENDING -> 25
                BookRequestStatus.ACCEPTED -> 50
                BookRequestStatus.DONE -> 100
                else -> null
            },
            actions = if (trade.canContact && trade.status.unfinished) listOf(IslandAction.Contact) else emptyList(),
            deepLink = IslandLink("book", trade.listingId, trade.requestId),
            expiresAt = expiry,
        )
    }

    fun pomodoro(state: PomodoroState?, clock: PomodoroClock): IslandSpec? {
        state ?: return null
        val paused = state.phase == PomodoroPhase.Paused
        val phase = if (paused) state.resumePhase else state.phase
        val (label, minutes) = when (phase) {
            PomodoroPhase.Focus -> TimerPhase("专注", state.preset.focusMinutes)
            PomodoroPhase.Rest -> TimerPhase("休息", state.preset.restMinutes)
            else -> return null
        }
        val remaining = state.remaining(clock.elapsed)
        if (remaining == 0L) return null
        val seconds = (remaining + 999) / 1000
        val time = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
        return IslandSpec(
            chipLeft = "$label ${state.round}/${state.preset.rounds}",
            title = "番茄钟",
            text = if (paused) "已暂停 · 剩余 $time" else state.label,
            progress = (remaining * 100 / (minutes * 60_000L)).toInt().coerceIn(0, 100),
            actions = listOf(if (paused) IslandAction.Resume else IslandAction.Pause, IslandAction.End),
            deepLink = IslandLink("pomodoro"),
            endsAt = if (paused) null else clock.wall + remaining,
        )
    }

    fun competition(id: String, title: String, deadline: Long, subscribed: Boolean, now: Long): IslandSpec? {
        if (!subscribed || deadline - now !in 1..COMPETITION_WINDOW) return null
        return IslandSpec(title, title = title, text = "报名即将截止",
            progress = elapsedProgress(deadline, now, COMPETITION_WINDOW),
            deepLink = IslandLink("competition", id), endsAt = deadline)
    }

    internal fun validExamStart(time: String): Boolean =
        examTime.find(time)?.takeIf { it.value == time }?.let(::examStartMinutes) != null

    private fun examStartMinutes(time: MatchResult): Int? {
        val hour = time.groupValues[1].toInt()
        val minute = time.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    internal data class ExamWindow(val begins: Long, val ends: Long)

    internal fun examWindow(event: ExamEvent, deviceZone: TimeZone): ExamWindow? {
        if (event.archivedAt != null) return null
        val day = ExamCountdown.dateToEpochDay(event.date) ?: return null
        val time = examTime.find(event.timeText.orEmpty()) ?: return null
        val minutes = examStartMinutes(time) ?: return null
        val date = Calendar.getInstance(utc).apply { timeInMillis = day * DAY_MS }
        val zone = if (event.category == ExamCategory.NATIONAL) beijing else deviceZone
        val local = Calendar.getInstance(zone).apply {
            clear()
            set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH))
        }
        val midnight = local.timeInMillis
        local.set(Calendar.HOUR_OF_DAY, minutes / 60)
        local.set(Calendar.MINUTE, minutes % 60)
        val end = local.timeInMillis
        return ExamWindow((end - EXAM_WINDOW).coerceAtLeast(midnight), end)
    }

    fun exam(event: ExamEvent, now: Long, deviceZone: TimeZone = beijing): IslandSpec? {
        val window = examWindow(event, deviceZone) ?: return null
        if (now < window.begins || now >= window.ends) return null
        val location = event.location?.takeIf(String::isNotBlank) ?: "考场请以考试通知为准"
        return IslandSpec(
            chipLeft = listOfNotNull(event.title, event.location?.takeIf(String::isNotBlank)).joinToString(" "),
            title = event.title,
            text = "$location · 记得带：准考证、身份证和考试用品",
            progress = elapsedProgress(window.ends, now, window.ends - window.begins),
            deepLink = IslandLink("exam", event.id), endsAt = window.ends,
        )
    }

    fun recording(startedAt: Long?, now: Long, paused: Boolean = false): IslandSpec? {
        startedAt ?: return null
        return IslandSpec(
            chipLeft = "课堂录音", title = "课堂录音",
            text = if (paused) "已暂停" else "录音中", actions = listOf(IslandAction.StopRecording),
            deepLink = IslandLink("recording"), startedAt = if (paused) null else startedAt.coerceAtMost(now),
        )
    }

    private data class TimerPhase(val label: String, val minutes: Int)

    private fun elapsedProgress(end: Long, now: Long, window: Long): Int =
        ((window - (end - now)) * 100 / window).toInt()

    private fun shortName(title: String): String = when {
        title.startsWith("高等数学") -> "高数"
        title.startsWith("线性代数") -> "线代"
        title.codePointCount(0, title.length) > 5 -> title.substring(0, title.offsetByCodePoints(0, 4)) + "…"
        else -> title
    }
}
