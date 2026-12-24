package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.Accuracy
import cn.tonglu.app.data.coursebank.CourseBankInfo
import cn.tonglu.app.data.coursebank.SavedBank
import cn.tonglu.app.data.coursebank.courseKeyOf
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.exam.ExamSubjects
import cn.tonglu.app.data.listening.QuestionAttempt

internal data class FloorExam(val course: String, val days: Int, val time: String? = null)
internal data class FloorStats(val wrong: Int, val streak: Int, val weekly: String)

internal enum class QuizReturnAction { None, Open, PickSchool, Clear }

internal fun quizReturnAction(
    pending: Boolean, needsSchool: Boolean, waitingSchool: Boolean, pickerOpen: Boolean,
): QuizReturnAction = when {
    !pending -> QuizReturnAction.None
    !needsSchool -> QuizReturnAction.Open
    !waitingSchool -> QuizReturnAction.PickSchool
    !pickerOpen -> QuizReturnAction.Clear
    else -> QuizReturnAction.None
}

internal fun bankLabel(course: String, title: String): String {
    val courseName = course.trim()
    val bankTitle = title.trim()
    return if (courseName == bankTitle) courseName else "$courseName · $bankTitle"
}

internal fun startQuizMode(banks: List<SavedBank>, pick: () -> Unit, start: (SavedBank) -> Unit) {
    val only = banks.singleOrNull()
    if (only != null) start(only) else pick()
}

internal class FloorExit(
    private val thresholdPx: Float,
    private val velocityThreshold: Float,
    private val bottomTolerancePx: Float,
) {
    private var eligible = false
    var offsetPx = 0f
        private set

    fun start(remainingPx: Float) {
        eligible = remainingPx < bottomTolerancePx
        offsetPx = 0f
    }

    fun drag(remainingY: Float, canScrollForward: Boolean): Float {
        if (!eligible || canScrollForward) return 0f
        val consumed = remainingY.coerceAtMost(offsetPx)
        offsetPx -= consumed
        if (remainingY > 0f && offsetPx == 0f) eligible = false
        return consumed
    }

    fun release(velocityY: Float = 0f): Boolean {
        val exit = when {
            offsetPx == 0f -> false
            velocityY < -velocityThreshold -> true
            velocityY > velocityThreshold -> false
            else -> offsetPx > thresholdPx
        }
        eligible = false
        offsetPx = 0f
        return exit
    }
}

internal enum class FloorEmptyAction(val title: String) {
    Login("去登录"), Browse("按课程找题库"),
}

internal fun floorEmptyAction(signedIn: Boolean, hasBanks: Boolean) = when {
    !signedIn -> FloorEmptyAction.Login
    !hasBanks -> FloorEmptyAction.Browse
    else -> null
}

internal fun quizFloorHint(wrong: Int, exam: FloorExam?) = when {
    wrong > 0 -> "$wrong 道错题待复习"
    exam != null && exam.days in 0..14 -> "${exam.course} 还有 ${exam.days} 天"
    else -> null
}

internal fun claimFloorGuide(shown: Boolean, markShown: () -> Unit): Boolean {
    if (shown) return false
    markShown()
    return true
}

internal fun quizFloorStats(rows: List<QuestionAttempt>, downloaded: Set<String>, today: Long): FloorStats {
    val days = mutableSetOf<Long>()
    val latest = mutableMapOf<String, QuestionAttempt>()
    val monday = today - (today + 3) % 7 // epoch 第一天是周四
    var count = 0
    var correct = 0
    for (row in rows) {
        // 本机题库 ID 自带冒号（local:课程），不能按第一个冒号切。
        if (row.questionKey.removeSuffix(":${row.questionId}") !in downloaded) continue
        val day = ExamCountdown.todayEpochDay(row.answeredAt, fixedUtcPlus8 = false)
        days.add(day)
        if (day == today && (latest[row.questionKey]?.answeredAt ?: 0) < row.answeredAt)
            latest[row.questionKey] = row
        if (day in monday..today) {
            count++
            if (row.correct) correct++
        }
    }
    var day = if (today in days) today else today - 1
    var streak = 0
    while (day in days) {
        streak++
        day--
    }
    return FloorStats(latest.values.count { !it.correct }, streak,
        if (count == 0) "—" else "${Accuracy(correct, count).percent}%")
}

internal fun floorExams(events: List<ExamEvent>, today: Long) = events.mapNotNull { event ->
    if (!event.preparing) return@mapNotNull null
    val days = (ExamCountdown.dateToEpochDay(event.date) ?: return@mapNotNull null) - today
    if (days !in 0L..14L) return@mapNotNull null
    FloorExam(event.title.ifBlank { ExamSubjects.labelOf(event.subjectKey) }, days.toInt(), event.timeText)
}.sortedBy { it.days }.distinctBy { courseKeyOf(it.course) }

internal fun topCourseBank(rows: List<CourseBankInfo>) =
    rows.maxWithOrNull(compareBy<CourseBankInfo> { it.starCount }.thenBy { it.downloadCount })
