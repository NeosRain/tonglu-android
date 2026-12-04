package cn.tonglu.app.data

import cn.tonglu.app.data.competition.CompetitionYear
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class StaffCompetitionCandidate(
    val deadlineDate: String?, val deadlineAt: String?, val sourceExcerpt: String?,
) {
    val label: String get() = deadlineAt?.let { DATE_TIME.format(Instant.parse(it)) } ?: deadlineDate.orEmpty()
}

private val DATE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))

data class StaffCompetition(
    val id: String, val title: String, val organizer: String?, val updatedAt: String, val evidenceId: String?,
    val sourceChanged: Boolean, val removed: Boolean, val sourceExcerpt: String?, val publishedAt: String?,
    val period: String?, val candidates: List<StaffCompetitionCandidate>, val defaultEnd: Int?, val defaultRegistration: Int?,
    val needsTitle: Boolean = false,
)

data class StaffCompetitionSummary(
    val added: Int, val changed: Int, val removed: Int, val at: String, val addedExpired: Int? = null,
) {
    val timeLabel: String get() = DATE_TIME.format(Instant.parse(at))
}

data class StaffCompetitionPage(
    val active: List<StaffCompetition>, val expiredByYear: List<CompetitionYear<StaffCompetition>>,
    val total: Int, val summary: StaffCompetitionSummary?,
) {
    val items: List<StaffCompetition> get() = active + expiredByYear.flatMap { it.items }
}

data class StaffCompetitionDecision(
    val action: String, val expectedUpdatedAt: String, val evidenceId: String?,
    val registration: Int? = null, val competitionEnd: Int? = null,
)

data class StaffCompetitionResult(val ok: Boolean)

internal data class StaffCompetitionDates(val registration: Int?, val competitionEnd: Int?) {
    fun canPublish(row: StaffCompetition): Boolean = !row.removed && !row.needsTitle &&
        listOfNotNull(registration, competitionEnd).let { selected ->
            selected.isNotEmpty() && selected.all { !row.candidates[it].sourceExcerpt.isNullOrBlank() }
        }
}
