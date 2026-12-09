package cn.tonglu.app.ui.notifications

import cn.tonglu.app.data.community.CommunityNotificationDto
import cn.tonglu.app.data.community.NotificationActorDto
import cn.tonglu.app.data.community.NotificationPostDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationCenterTest {
    @Test fun `badge hides zero and caps at 99 plus`() {
        assertNull(unreadBadge(0))
        assertEquals("1", unreadBadge(1))
        assertEquals("99", unreadBadge(99))
        assertEquals("99+", unreadBadge(100))
    }

    @Test fun `opening a group marks it once per visit`() = runBlocking {
        val calls = mutableListOf<NotificationGroup>()
        val visit = NotificationGroupVisit { calls.add(it) }
        visit.open(NotificationGroup.Reply)
        visit.open(NotificationGroup.Reply)
        visit.open(NotificationGroup.Like)
        visit.open(NotificationGroup.Reply)
        assertEquals(listOf(NotificationGroup.Reply, NotificationGroup.Like, NotificationGroup.Reply), calls)
    }

    @Test fun `deleted content does not navigate`() {
        val row = CommunityNotificationDto(
            id = "notification", type = "LIKE", actor = NotificationActorDto("user", "昵称", null, 1),
            post = NotificationPostDto("post", "标题", null, null, null), commentId = "comment",
            commentSummary = null, text = null, createdAt = "2026-12-09T04:00:00Z", read = false, contentDeleted = true,
        )
        assertNull(row.destination())
    }
}
