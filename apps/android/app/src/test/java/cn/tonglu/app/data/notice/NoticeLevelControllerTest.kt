package cn.tonglu.app.data.notice

import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.MyLevelDto
import cn.tonglu.app.data.NoticeDto
import cn.tonglu.app.data.NoticesDto
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeLevelControllerTest {
    @Test fun `test 点开已读过的消息不减未读数`() = runTest {
        // 场景：已有两条未读，点开一条读过的通知，未读数和原已读时间都保持原值（vm-split-notices）
        val fixture = Fixture(this)
        fixture.controller.loadNotices().getOrThrow()
        fixture.controller.markNoticeRead("read").getOrThrow()

        val state = fixture.controller.state.value
        assertEquals(2, state.noticeUnread)
        assertEquals("2026-12-10T08:00:00Z", state.notices.single { it.id == "read" }.readAt)
    }

    @Test fun `test 点开未读消息未读数减一且写入已读时间`() = runTest {
        // 场景：已有两条未读，点开其中一条后只减一，并写入固定时钟给出的已读时间（vm-split-notices）
        val fixture = Fixture(this)
        fixture.controller.loadNotices().getOrThrow()
        fixture.controller.markNoticeRead("unread").getOrThrow()

        val state = fixture.controller.state.value
        assertEquals(1, state.noticeUnread)
        assertEquals("2026-12-11T08:00:00Z", state.notices.single { it.id == "unread" }.readAt)
        assertNull(state.notices.single { it.id == "other" }.readAt)
    }

    @Test fun `test 普通通知标记已读后列表该条readAt非空`() = runTest {
        // 场景：普通通知没有二手书引用，标记已读成功后当前通知列表立即更新该行（issue #007）
        val fixture = Fixture(this)
        fixture.remote.fetchNotices = {
            NoticesDto(listOf(NoticeDto("rule", "RULE_UPDATE", "社区规则已更新", "")), unread = 1)
        }
        fixture.controller.loadNotices().getOrThrow()
        assertNull(fixture.controller.state.value.notices.single().readAt)

        fixture.controller.markNoticeRead("rule").getOrThrow()

        assertEquals("2026-12-11T08:00:00Z", fixture.controller.state.value.notices.single().readAt)
    }

    @Test fun `test 未读数不会减成负数`() = runTest {
        // 场景：服务端给出的未读数为零但列表仍有未读项，点开后未读数仍为零（vm-split-notices）
        val fixture = Fixture(this)
        fixture.remote.fetchNotices = { NoticesDto(listOf(NoticeDto("unread", "TEST", "通知", "")), unread = 0) }
        fixture.controller.loadNotices().getOrThrow()
        fixture.controller.markNoticeRead("unread").getOrThrow()

        assertEquals(0, fixture.controller.state.value.noticeUnread)
    }

    @Test fun `test 消息拉取失败只记自己的错误并结束加载`() = runTest {
        // 场景：已有通知列表，刷新失败后保留列表与未读数，结束加载并只更新通知错误（vm-split-notices）
        val fixture = Fixture(this)
        fixture.controller.loadNotices().getOrThrow()
        val response = CompletableDeferred<NoticesDto>()
        fixture.remote.fetchNotices = { response.await() }
        val error = IllegalStateException("消息请求失败")
        val request = launch { assertEquals("消息请求失败", fixture.controller.loadNotices().exceptionOrNull()?.message) }
        runCurrent()
        assertTrue(fixture.controller.state.value.noticesLoading)

        response.completeExceptionally(error)
        request.join()

        val state = fixture.controller.state.value
        assertFalse(state.noticesLoading)
        assertEquals("消息请求失败", state.noticesError)
        assertNull(state.levelError)
        assertEquals(listOf("read", "unread", "other"), state.notices.map { it.id })
        assertEquals(2, state.noticeUnread)
        assertEquals("消息请求失败", fixture.failure?.message)
        assertEquals("account-a", fixture.failedSessionId)
    }

    @Test fun `test 关闭成长等级后本机也停止累计`() = runTest {
        // 场景：本人已加载等级，服务端确认关闭成长等级后，本机停止累计并更新等级缓存（vm-split-notices）
        val fixture = Fixture(this)
        fixture.controller.loadMyLevel().getOrThrow()
        fixture.controller.setGrowthOptOut(true).getOrThrow()

        assertEquals(true, fixture.localGrowthOptOut)
        assertEquals(true, fixture.controller.state.value.myLevel?.growthOptedOut)
    }

    @Test fun `test 未登录查看等级返回失败文案`() = runTest {
        // 场景：未登录时请求本人等级，直接返回原有登录提示（vm-split-notices）
        val fixture = Fixture(this)
        fixture.session = null

        assertEquals("登录后才能查看等级", fixture.controller.loadMyLevel().exceptionOrNull()?.message)
    }

    @Test fun `test 退出登录后通知与等级全部清空`() = runTest {
        // 场景：已加载本人等级和通知，退出并复位后清空，迟到的通知响应也不恢复缓存（vm-split-notices）
        val fixture = Fixture(this)
        fixture.controller.loadMyLevel().getOrThrow()
        fixture.controller.loadNotices().getOrThrow()
        val response = CompletableDeferred<NoticesDto>()
        fixture.remote.fetchNotices = { response.await() }
        val request = launch { fixture.controller.loadNotices() }
        runCurrent()
        assertEquals(3, fixture.controller.state.value.myLevel?.level)
        assertEquals(2, fixture.controller.state.value.noticeUnread)
        assertTrue(fixture.controller.state.value.noticesLoading)

        fixture.session = null
        fixture.controller.reset()
        assertEquals(NoticeLevelUiState(), fixture.controller.state.value)
        response.complete(NoticesDto(listOf(NoticeDto("late", "TEST", "迟到的通知", "")), unread = 1))
        request.join()
        assertEquals(NoticeLevelUiState(), fixture.controller.state.value)
    }

    private class Fixture(scope: TestScope) {
        var session: LocalSession? = LocalSession("fixture-token", "a", "甲", sessionId = "account-a")
        var failure: Throwable? = null
        var failedSessionId: String? = null
        var localGrowthOptOut: Boolean? = null
        val remote = FakeRemote()
        val controller = NoticeLevelController(
            remote = remote,
            session = { session },
            onFailure = { error, sessionId ->
                failure = error
                failedSessionId = sessionId
            },
            onGrowthOptOut = { localGrowthOptOut = it },
            clock = { Instant.parse("2026-12-11T08:00:00Z") },
            scope = scope,
        )
    }

    private class FakeRemote : NoticeLevelRemote {
        var fetchNotices: suspend () -> NoticesDto = {
            NoticesDto(
                items = listOf(
                    NoticeDto("read", "TEST", "已读通知", "", readAt = "2026-12-10T08:00:00Z"),
                    NoticeDto("unread", "TEST", "未读通知", ""),
                    NoticeDto("other", "TEST", "另一条未读通知", ""),
                ),
                unread = 2,
            )
        }

        override suspend fun myLevel(sessionId: String) = MyLevelDto(level = 3)
        override suspend fun setGrowthOptOut(sessionId: String, optedOut: Boolean) = Unit
        override suspend fun notices(sessionId: String) = fetchNotices()
        override suspend fun readNotice(sessionId: String, id: String) = Unit
    }
}
