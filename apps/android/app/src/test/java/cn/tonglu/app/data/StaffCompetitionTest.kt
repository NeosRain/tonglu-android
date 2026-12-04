package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffCompetitionTest {
    private val row = StaffCompetition(
        id = "race", title = "竞赛", updatedAt = "", organizer = null, evidenceId = "source",
        sourceChanged = false, removed = false, sourceExcerpt = null, publishedAt = null, period = null,
        candidates = listOf(
            StaffCompetitionCandidate("2026-12-08", null, "比赛日期：2026-12-08"),
            StaffCompetitionCandidate("2026-12-07", null, null),
        ),
        defaultEnd = 0, defaultRegistration = null,
    )

    @Test fun selectionRequiresEvidenceForEachDate() {
        assertTrue(StaffCompetitionDates(null, 0).canPublish(row))
        assertFalse(StaffCompetitionDates(1, 0).canPublish(row))
    }

    @Test fun removedSourceCannotBePublished() {
        assertFalse(StaffCompetitionDates(null, 0).canPublish(row.copy(removed = true)))
    }

    @Test fun reviewBadgeIncludesCompetitions() {
        assertEquals(11, StaffCountsDto(2, 3, 1, 5).total)
    }
}
