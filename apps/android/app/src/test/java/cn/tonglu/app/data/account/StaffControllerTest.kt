package cn.tonglu.app.data.account

import cn.tonglu.app.data.StaffAccessDto
import cn.tonglu.app.data.StaffAction
import cn.tonglu.app.data.StaffAppealRequest
import cn.tonglu.app.data.StaffAppealResultDto
import cn.tonglu.app.data.StaffCommentResultDto
import cn.tonglu.app.data.StaffCountsDto
import cn.tonglu.app.data.StaffDecisionRequest
import cn.tonglu.app.data.StaffMuteRequest
import cn.tonglu.app.data.StaffOperation
import cn.tonglu.app.data.StaffPostResultDto
import cn.tonglu.app.data.StaffTarget
import cn.tonglu.app.data.StaffTargetKind
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class StaffControllerTest {
    @Test fun `test 计数接口返回403时重新确认权限`() = runTest {
        // 场景：计数查询返回 403，控制器根据权限接口的结果更新本机会话角色（vm-split-account）
        val fixture = Fixture()
        fixture.remote.fetchCounts = { throw HttpException(Response.error<StaffCountsDto>(403, "".toResponseBody())) }
        fixture.remote.access = StaffAccessDto("ADMIN", "SUPER_ADMIN")

        fixture.controller.refreshStaffCounts("session-a")

        assertEquals("SUPER_ADMIN", fixture.sessionAccess.staffRole)
        assertNull(fixture.controller.state.value.staffCounts)
    }

    @Test fun `test 失去审核权限后清掉计数`() = runTest {
        // 场景：先加载管理员计数，权限刷新降为普通用户后，旧计数清空（vm-split-account）
        val fixture = Fixture()
        fixture.controller.refreshStaffCounts("session-a")
        assertEquals(9, fixture.controller.state.value.staffCounts?.total)
        fixture.remote.access = StaffAccessDto("USER", null)

        fixture.controller.refreshStaffAccess("session-a")

        assertEquals("USER", fixture.sessionAccess.role)
        assertNull(fixture.controller.state.value.staffCounts)
    }

    @Test fun `test 隐藏评论后递增版本号并通知社区移除`() = runTest {
        // 场景：管理员隐藏一条可见评论，服务端确认后通知社区移除，并通过社区变更回调增加版本号（vm-split-account）
        val fixture = Fixture()
        val operation = StaffOperation(StaffTarget(StaffTargetKind.Comment, "comment", "post", "before"), StaffAction.Hide)
        assertEquals(0, fixture.controller.state.value.staffRevision)

        val result = fixture.controller.applyStaffOperation("session-a", operation, " 原因 ", 1)

        assertEquals("after", result?.updatedAt)
        assertEquals(listOf("other"), fixture.visibleComments)
        assertEquals(1, fixture.controller.state.value.staffRevision)
    }

    @Test fun `test 退出登录后计数清空`() = runTest {
        // 场景：管理员已有待处理计数和审核版本号，退出登录时两项都复位（vm-split-account）
        val fixture = Fixture()
        fixture.controller.refreshStaffCounts("session-a")
        fixture.controller.onStaffChanged()
        assertEquals(9, fixture.controller.state.value.staffCounts?.total)
        assertEquals(1, fixture.controller.state.value.staffRevision)

        fixture.sessionId = null
        fixture.controller.reset()

        assertNull(fixture.controller.state.value.staffCounts)
        assertEquals(0, fixture.controller.state.value.staffRevision)
    }

    private class Fixture {
        var sessionId: String? = "session-a"
        var sessionAccess = StaffAccessDto("ADMIN", "MODERATOR")
        val visibleComments = mutableListOf("comment", "other")
        val remote = FakeRemote()
        val controller: StaffController = StaffController(
            remote = remote,
            sessionId = { sessionId },
            updateStaffAccess = { _, access -> sessionAccess = access },
            onPostChanged = { _, _, _, _ -> error("未预期的帖子变更") },
            onCommentRemoved = ::applyCommunityChange,
            onRequestFailure = {},
        )

        private fun applyCommunityChange(sessionId: String, postId: String, commentId: String, removed: Boolean) {
            if (sessionId == this.sessionId && postId == "post") {
                if (removed) visibleComments.remove(commentId)
                controller.onStaffChanged()
            }
        }
    }

    private class FakeRemote : StaffRemote {
        var access = StaffAccessDto("ADMIN", "MODERATOR")
        var fetchCounts: suspend () -> StaffCountsDto = { StaffCountsDto(2, 3, 4) }

        override suspend fun staffAccess(sessionId: String) = access
        override suspend fun staffCounts(sessionId: String) = fetchCounts()
        override suspend fun staffPostDecision(sessionId: String, id: String, request: StaffDecisionRequest): StaffPostResultDto =
            error("未预期的帖子审核")
        override suspend fun staffCommentDecision(sessionId: String, id: String, request: StaffDecisionRequest): StaffCommentResultDto {
            check(sessionId == "session-a" && id == "comment" && request == StaffDecisionRequest("QUARANTINE", "原因", "before"))
            return StaffCommentResultDto("after")
        }
        override suspend fun staffAppealDecision(sessionId: String, id: String, request: StaffAppealRequest): StaffAppealResultDto =
            error("未预期的申诉审核")
        override suspend fun staffMute(sessionId: String, id: String, request: StaffMuteRequest): Unit = error("未预期的禁言")
    }
}
