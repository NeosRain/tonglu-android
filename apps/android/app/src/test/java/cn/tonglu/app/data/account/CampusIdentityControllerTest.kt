package cn.tonglu.app.data.account

import cn.tonglu.app.data.BindEmailRequest
import cn.tonglu.app.data.CampusApplicationDto
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.EmailCodeRequest
import cn.tonglu.app.data.EmailCodeResponse
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CampusIdentityControllerTest {
    @Test fun `test 换号后迟到的认证状态不写入`() = runTest {
        // 场景：甲的认证请求尚未返回，换号并加载乙的状态后，甲迟到的响应不能覆盖乙（vm-split-account）
        val fixture = Fixture(this)
        lateinit var oldRequest: Continuation<CampusIdentityDto>
        fixture.remote.fetchIdentity = { sessionId ->
            if (sessionId == "session-a") suspendCoroutine { oldRequest = it }
            else identity("乙学校")
        }
        fixture.controller.loadCampusIdentity()
        runCurrent()
        assertTrue(fixture.controller.state.value.identityLoading)

        fixture.sessionId = "session-b"
        fixture.controller.reset()
        fixture.controller.loadCampusIdentity()
        runCurrent()
        oldRequest.resume(identity("甲学校"))
        runCurrent()

        assertEquals("乙学校", fixture.controller.state.value.campusIdentity?.schoolName)
        assertFalse(fixture.controller.state.value.identityLoading)
    }

    @Test fun `test 认证操作进行中再点不会重复提交`() = runTest {
        // 场景：第一笔撤回还在等待服务器，点击另一笔撤回，只提交第一笔（vm-split-account）
        val fixture = Fixture(this)
        val response = CompletableDeferred<Unit>()
        val withdrawn = mutableListOf<String>()
        fixture.remote.withdraw = { id ->
            response.await()
            withdrawn.add(id)
        }
        fixture.controller.withdrawCampusVerification("first")
        runCurrent()
        assertTrue(fixture.controller.state.value.identityBusy)

        fixture.controller.withdrawCampusVerification("second")
        response.complete(Unit)
        runCurrent()

        assertEquals(listOf("first"), withdrawn)
        assertFalse(fixture.controller.state.value.identityBusy)
    }

    @Test fun `test 操作成功但刷新状态失败时提示稍后刷新`() = runTest {
        // 场景：删除请求已经成功，紧接着的认证状态查询失败，保留成功结果并提示稍后刷新（vm-split-account）
        val fixture = Fixture(this)
        fixture.controller.loadCampusIdentity()
        runCurrent()
        assertEquals(true, fixture.controller.state.value.campusIdentity?.studentVerified)
        fixture.remote.fetchIdentity = { error("认证状态读取失败") }
        var result: Boolean? = null

        fixture.controller.deleteCampusVerification { result = it }
        runCurrent()

        val state = fixture.controller.state.value
        assertEquals(true, result)
        assertEquals(false, state.campusIdentity?.studentVerified)
        assertNull(state.campusIdentity?.validUntil)
        assertEquals("认证记录已删除。状态暂未更新，可稍后刷新", state.identityMessage)
        assertFalse(state.identityBusy)
    }

    @Test fun `test 删除成功后迟到的旧查询不恢复已核验`() = runTest {
        // 场景：删除在途时发起的查询带回旧认证快照，晚于删除成功后的刷新时不得恢复已核验（issue #011）
        val fixture = Fixture(this)
        fixture.controller.loadCampusIdentity()
        runCurrent()
        val deletion = CompletableDeferred<Unit>()
        fixture.remote.delete = { deletion.await() }
        fixture.controller.deleteCampusVerification {}
        runCurrent()
        lateinit var oldRead: Continuation<CampusIdentityDto>
        fixture.remote.fetchIdentity = { suspendCoroutine { oldRead = it } }
        fixture.controller.loadCampusIdentity()
        runCurrent()

        fixture.remote.fetchIdentity = { identity("甲学校").copy(studentVerified = false, validUntil = null) }
        deletion.complete(Unit)
        runCurrent()
        assertEquals(false, fixture.controller.state.value.campusIdentity?.studentVerified)

        oldRead.resume(identity("甲学校"))
        runCurrent()

        assertEquals(false, fixture.controller.state.value.campusIdentity?.studentVerified)
        assertNull(fixture.controller.state.value.campusIdentity?.validUntil)
        assertFalse(fixture.controller.state.value.identityLoading)
    }

    @Test fun `test 退出登录后认证状态清空`() = runTest {
        // 场景：本机已有认证状态，退出登录时复位，清空认证信息和操作状态（vm-split-account）
        val fixture = Fixture(this)
        fixture.controller.loadCampusIdentity()
        runCurrent()
        fixture.controller.withdrawCampusVerification("application")
        runCurrent()
        assertNotNull(fixture.controller.state.value.campusIdentity)
        assertEquals("申请已撤回，原始材料已移除", fixture.controller.state.value.identityMessage)

        fixture.sessionId = null
        fixture.controller.reset()

        val state = fixture.controller.state.value
        assertNull(state.campusIdentity)
        assertNull(state.identityMessage)
        assertFalse(state.identityBusy)
        assertFalse(state.identityLoading)
    }

    private class Fixture(scope: TestScope) {
        var sessionId: String? = "session-a"
        val remote = FakeRemote()
        val controller = CampusIdentityController(
            remote = remote,
            sessionId = { sessionId },
            onSessionExpired = { error, _ -> throw error },
            scope = scope,
        )
    }

    private class FakeRemote : CampusIdentityRemote {
        var fetchIdentity: suspend (String) -> CampusIdentityDto = { identity("甲学校") }
        var withdraw: suspend (String) -> Unit = {}
        var delete: suspend () -> Unit = {}

        override suspend fun campusIdentity(sessionId: String) = fetchIdentity(sessionId)
        override suspend fun requestEmailCode(sessionId: String, request: EmailCodeRequest): EmailCodeResponse = error("未预期的验证码请求")
        override suspend fun bindEmail(sessionId: String, request: BindEmailRequest): Unit = error("未预期的邮箱验证")
        override suspend fun submitVerification(sessionId: String, fields: Map<String, String>, photos: List<ByteArray>): CampusApplicationDto =
            error("未预期的材料提交")
        override suspend fun withdrawVerification(sessionId: String, id: String) = withdraw(id)
        override suspend fun deleteCampusVerification(sessionId: String) = delete()
    }

    private companion object {
        fun identity(schoolName: String) = CampusIdentityDto(
            schoolName, listOf("example.edu"), emailAvailable = true, manualAvailable = true,
            email = null, emailAssociated = false, studentVerified = true,
            validUntil = "2027-01-01T00:00:00Z", applications = emptyList(),
        )
    }
}
