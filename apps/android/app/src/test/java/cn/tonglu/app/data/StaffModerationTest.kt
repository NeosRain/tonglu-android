package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StaffModerationTest {
    @Test fun `社区操作要求平台管理员身份与内容审核角色`() {
        assertTrue(canReviewCommunity("ADMIN", "SUPER_ADMIN"))
        assertTrue(canReviewCommunity("ADMIN", "MODERATOR"))
        assertFalse(canReviewCommunity("ADMIN", "CLUB_ADMIN"))
        assertFalse(canReviewCommunity("ADMIN", null))
        assertFalse(canReviewCommunity("USER", "SUPER_ADMIN"))
        assertFalse(canReviewCommunity(null, "MODERATOR"))
    }

    @Test fun `只有超级管理员能禁言作者`() {
        val session = LocalSession("", "staff", "员工", role = "ADMIN", staffRole = "SUPER_ADMIN")
        assertTrue(session.canMuteCommunity)
        assertFalse(session.copy(staffRole = "MODERATOR").canMuteCommunity)
        assertFalse(session.copy(mustChangePassword = true).canMuteCommunity)
    }

    @Test fun `帖子和评论处置映射携带原因和读取时的版本`() {
        val version = "2026-12-04T01:20:00.000Z"
        val actions = mapOf(
            StaffAction.Approve to "APPROVE", StaffAction.Reject to "REJECT", StaffAction.Hide to "QUARANTINE",
            StaffAction.Restore to "APPROVE", StaffAction.Delete to "DELETE", StaffAction.RestoreDeleted to "RESTORE",
            StaffAction.Feature to "FEATURE", StaffAction.Unfeature to "UNFEATURE",
        )
        actions.forEach { (action, wireValue) ->
            assertEquals(StaffDecisionRequest(wireValue, "复核原因", version), action.decision(" 复核原因 ", version))
        }
    }

    @Test fun `申诉使用裁定状态与说明字段`() {
        assertEquals(StaffAppealRequest("ACCEPTED", "复核通过"), StaffAction.AcceptAppeal.appeal(" 复核通过 "))
        assertEquals(StaffAppealRequest("REJECTED", "维持原判"), StaffAction.RejectAppeal.appeal("维持原判"))
    }

    @Test fun `禁言截止时间按选定的天数换算为 UTC`() {
        val now = Instant.parse("2026-12-04T01:00:00Z")
        assertEquals(
            StaffMuteRequest("2026-12-11T01:00:00Z", "违反社区规范"),
            staffMuteRequest("违反社区规范", 7, now),
        )
    }

    @Test fun `员工入口角标汇总服务端真实总数`() {
        assertEquals(238, StaffCountsDto(posts = 137, comments = 100, appeals = 1).total)
        assertEquals(0, StaffCountsDto(posts = 0, comments = 0, appeals = 0).total)
    }
}
