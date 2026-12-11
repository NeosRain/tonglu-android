package cn.tonglu.app.data.club

import androidx.compose.runtime.BroadcastFrameClock
import cn.tonglu.app.data.ClubActivityDto
import cn.tonglu.app.data.ClubChannelDto
import cn.tonglu.app.data.ClubDto
import cn.tonglu.app.data.ClubJoinRequestDecisionDto
import cn.tonglu.app.data.ClubJoinRequestDto
import cn.tonglu.app.data.ClubMessageDto
import cn.tonglu.app.data.ClubMessagesDto
import cn.tonglu.app.data.ClubMineDto
import cn.tonglu.app.data.ClubRsvpMapDto
import cn.tonglu.app.data.ClubRsvpRequest
import cn.tonglu.app.data.ClubRsvpResponse
import cn.tonglu.app.data.CreateClubPostRequest
import cn.tonglu.app.data.CreateClubRequest
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.ReviewClubRequestRequest
import cn.tonglu.app.data.SendChannelMessageRequest
import cn.tonglu.app.ui.EdgeBackState
import cn.tonglu.app.ui.clubs.ClubWorkspaceState
import cn.tonglu.app.ui.clubs.toTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClubControllerTest {
    @Test fun `test 社团列表拉取失败保留旧列表只记自己的错误`() = runTest {
        // 场景：已有社团列表时再次拉取失败，旧列表和成员关系保留，列表记下自己的错误（vm-split-clubs）
        val fixture = Fixture(this)
        fixture.remote.fetchMembership = { ClubMineDto(ids = listOf("a")) }
        fixture.controller.refreshClubs()
        runCurrent()

        fixture.remote.fetchClubs = { error("社团列表拉取失败") }
        fixture.controller.refreshClubs()
        runCurrent()

        val state = fixture.controller.state.value
        assertEquals(listOf("a", "b"), state.clubs.map { it.id })
        assertEquals("社团列表拉取失败", state.clubsError)
        assertFalse(state.clubsLoading)
        assertEquals(setOf("a"), state.myClubIds)
        assertTrue(state.clubMembershipLoaded)
        assertEquals(emptyList<String>(), fixture.notices)
        assertEquals(listOf("社团列表拉取失败" to "session-a"), fixture.failures)
    }

    @Test fun `test 成员关系拉取失败保留旧集合且不标记已加载`() = runTest {
        // 场景：首次拉取失败时关系仍未知，成功过再失败时保留上次确认的成员关系（vm-split-clubs）
        val fixture = Fixture(this)
        fixture.remote.fetchMembership = { error("成员关系拉取失败") }
        fixture.controller.refreshMyClubsMembership()
        assertFalse(fixture.controller.state.value.clubMembershipLoaded)
        assertNull(fixture.controller.state.value.clubsError)

        fixture.remote.fetchMembership = {
            ClubMineDto(ids = listOf("a"), ownerIds = listOf("a"), pendingIds = listOf("b"))
        }
        fixture.controller.refreshMyClubsMembership()
        fixture.remote.fetchMembership = { error("成员关系拉取失败") }
        fixture.controller.refreshMyClubsMembership()

        val state = fixture.controller.state.value
        assertEquals(setOf("a"), state.myClubIds)
        assertEquals(setOf("a"), state.ownerClubIds)
        assertEquals(setOf("b"), state.pendingClubIds)
        assertTrue(state.clubMembershipLoaded)
        assertNull(state.clubsError)
    }

    @Test fun `test 申请加入后提示等待审批并刷新成员关系`() = runTest {
        // 场景：服务端受理加入申请后，界面提示等待审批，成员关系显示申请中的社团（vm-split-clubs）
        val fixture = Fixture(this)
        fixture.controller.joinClub("b")
        runCurrent()

        val state = fixture.controller.state.value
        assertEquals(listOf("已提交加入申请，等待社团负责人审批"), fixture.notices)
        assertEquals(setOf("b"), state.pendingClubIds)
        assertEquals(emptySet<String>(), state.myClubIds)
    }

    @Test fun `test 创建社团成功后排在列表最前`() = runTest {
        // 场景：已有两个社团时创建成功，新社团排在列表最前并提示「社团已创建」（issue #008）
        val fixture = Fixture(this)
        fixture.controller.refreshClubs()
        runCurrent()

        val results = mutableListOf<Pair<Boolean, String?>>()
        fixture.controller.createClub(CreateClubRequest("新社团", "", "兴趣")) { ok, message ->
            results += ok to message
        }
        runCurrent()

        assertEquals(listOf("new", "a", "b"), fixture.controller.state.value.clubs.map { it.id })
        assertEquals(listOf(true to null), results)
        assertEquals(listOf("社团已创建"), fixture.notices)
    }

    @Test fun `test 打开工作区后读到服务端已批准的成员关系`() = runTest {
        // 场景：列表已显示待审批，负责人批准后打开工作区，迟到的列表请求也不能把已加入改回待审批（issue #010）
        val fixture = Fixture(this)
        val controller = fixture.controller
        fixture.remote.fetchMembership = { ClubMineDto(pendingIds = listOf("a")) }
        controller.refreshClubs()
        runCurrent()
        assertEquals(setOf("a"), controller.state.value.pendingClubIds)

        val oldMembership = CompletableDeferred<ClubMineDto>()
        fixture.remote.fetchMembership = { oldMembership.await() }
        controller.refreshClubs()
        runCurrent()

        fixture.remote.fetchMembership = { ClubMineDto(ids = listOf("a")) }
        val workspace = ClubWorkspaceState(
            backgroundScope + BroadcastFrameClock(), EdgeBackState(), controller::refreshMyClubsMembership,
        )
        workspace.open(controller.state.value.clubs.first { it.id == "a" }.toTarget())
        runCurrent()
        oldMembership.complete(ClubMineDto(pendingIds = listOf("a")))
        runCurrent()

        assertEquals(setOf("a"), controller.state.value.myClubIds)
        assertEquals(emptySet<String>(), controller.state.value.pendingClubIds)
    }

    @Test fun `test 预览模式下不能创建社团`() = runTest {
        // 场景：已有会话但处于预览模式，提交创建表单会收到预览限制，社团列表保持为空（vm-split-clubs）
        val fixture = Fixture(this)
        fixture.preview = true
        val results = mutableListOf<Pair<Boolean, String?>>()
        fixture.controller.createClub(CreateClubRequest("新社团", "", "兴趣")) { ok, message ->
            results += ok to message
        }
        runCurrent()

        assertEquals(listOf(false to "预览模式下不能创建社团"), results)
        assertTrue(fixture.controller.state.value.clubs.isEmpty())
    }

    @Test fun `test 换号后迟到的社团列表不写入`() = runTest {
        // 场景：甲发出列表请求后切到乙，甲的响应迟到时不能覆盖乙的列表（vm-split-clubs）
        val fixture = Fixture(this)
        val response = CompletableDeferred<List<ClubDto>>()
        fixture.remote.fetchClubs = { response.await() }
        fixture.controller.refreshClubs()
        runCurrent()
        assertTrue(fixture.controller.state.value.clubsLoading)

        fixture.session = "session-b"
        fixture.controller.reset()
        fixture.remote.fetchClubs = { listOf(ClubDto("from-b", "乙的列表", "", "兴趣")) }
        fixture.controller.refreshClubs()
        runCurrent()
        response.complete(listOf(ClubDto("from-a", "甲的列表", "", "兴趣")))
        runCurrent()

        assertEquals(listOf("from-b"), fixture.controller.state.value.clubs.map { it.id })
        assertFalse(fixture.controller.state.value.clubsLoading)
    }

    @Test fun `test 退出登录后社团状态全部清空`() = runTest {
        // 场景：已有列表、成员快照及列表错误，还有请求在途，退出复位后全部清空（vm-split-clubs）
        val fixture = Fixture(this)
        fixture.remote.fetchMembership = {
            ClubMineDto(ids = listOf("a"), ownerIds = listOf("a"), pendingIds = listOf("b"))
        }
        fixture.controller.refreshClubs()
        runCurrent()
        fixture.remote.fetchClubs = { error("社团列表拉取失败") }
        fixture.controller.refreshClubs()
        runCurrent()
        val response = CompletableDeferred<List<ClubDto>>()
        fixture.remote.fetchClubs = { response.await() }
        fixture.controller.refreshClubs()
        runCurrent()

        val before = fixture.controller.state.value
        assertEquals(listOf("a", "b"), before.clubs.map { it.id })
        assertEquals("社团列表拉取失败", before.clubsError)
        assertTrue(before.clubMembershipLoaded)
        assertTrue(before.clubsLoading)
        fixture.session = null
        fixture.controller.reset()
        response.complete(listOf(ClubDto("late", "迟到的列表", "", "兴趣")))
        runCurrent()

        assertEquals(ClubUiState(), fixture.controller.state.value)
    }

    private class Fixture(scope: TestScope) {
        var session: String? = "session-a"
        var preview = false
        val notices = mutableListOf<String>()
        val failures = mutableListOf<Pair<String?, String>>()
        val remote = FakeRemote()
        val controller = ClubController(
            remote = remote,
            session = { session },
            isPreview = { preview },
            onFailure = { error, sessionId -> failures += error.message to sessionId },
            onNotice = { notices += it },
            scope = scope.backgroundScope,
        )
    }

    private class FakeRemote : ClubRemote {
        private val pending = mutableListOf<String>()
        var fetchClubs: suspend () -> List<ClubDto> = {
            listOf(ClubDto("a", "社团甲", "", "兴趣"), ClubDto("b", "社团乙", "", "兴趣"))
        }
        var fetchMembership: suspend () -> ClubMineDto = { ClubMineDto(pendingIds = pending.toList()) }

        override suspend fun clubs(): List<ClubDto> = fetchClubs()
        override suspend fun clubMine(sessionId: String): ClubMineDto = fetchMembership()
        override suspend fun joinClub(sessionId: String, id: String) { pending += id }
        override suspend fun createClub(sessionId: String, request: CreateClubRequest): ClubDto =
            ClubDto("new", request.name, request.description, request.category)

        override suspend fun clubChannels(sessionId: String, clubId: String): List<ClubChannelDto> = unexpected()
        override suspend fun clubPosts(sessionId: String, clubId: String, channelId: String?, cursor: String?): List<PostDto> = unexpected()
        override suspend fun createClubPost(sessionId: String, clubId: String, request: CreateClubPostRequest): PostDetailDto = unexpected()
        override suspend fun clubMessages(sessionId: String, channelId: String, before: String?): ClubMessagesDto = unexpected()
        override suspend fun sendClubMessage(sessionId: String, channelId: String, request: SendChannelMessageRequest): ClubMessageDto = unexpected()
        override suspend fun deleteClubMessage(sessionId: String, seq: String): Unit = unexpected()
        override suspend fun clubJoinRequests(sessionId: String, clubId: String): List<ClubJoinRequestDto> = unexpected()
        override suspend fun reviewClubJoinRequest(sessionId: String, clubId: String, requestId: String, request: ReviewClubRequestRequest): ClubJoinRequestDecisionDto = unexpected()
        override suspend fun clubActivities(clubId: String): List<ClubActivityDto> = unexpected()
        override suspend fun myClubRsvps(sessionId: String): ClubRsvpMapDto = unexpected()
        override suspend fun rsvpClubActivity(sessionId: String, activityId: String, request: ClubRsvpRequest): ClubRsvpResponse = unexpected()

        private fun unexpected(): Nothing = throw AssertionError("本场景不应访问该接口")
    }
}
