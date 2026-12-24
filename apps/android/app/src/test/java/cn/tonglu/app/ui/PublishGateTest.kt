package cn.tonglu.app.ui

import cn.tonglu.app.data.CampusApplicationDto
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.LocalSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublishGateTest {
    private val session = LocalSession(token = "t", username = "a", displayName = "a")

    private fun identity(verified: Boolean, vararg statuses: String) = CampusIdentityDto(
        schoolName = "辽东学院", campusEmailDomains = emptyList(), emailAvailable = false, manualAvailable = true,
        email = null, emailAssociated = false, studentVerified = verified, validUntil = null,
        applications = statuses.map { CampusApplicationDto("1", "辽东学院", "CHSI", it, null, null, null, "2026-12-23") },
        publishRequiresVerification = true,
    )

    @Test fun `没认证时先提示去认证`() {
        // 场景：没提交过认证，或上次被拒绝，点发布，应提示去认证（issue #137）
        assertEquals(PublishBlock.Unverified, publishBlock(session, identity(false)))
        assertEquals(PublishBlock.Unverified, publishBlock(session, identity(false, "REJECTED")))
    }

    @Test fun `服务器不要求认证时没认证也能发布`() {
        // 场景：服务器没有打开认证开关，没认证或审核中的同学点发布，应直接放行
        assertNull(publishBlock(session, identity(false).copy(publishRequiresVerification = false)))
        assertNull(publishBlock(session, identity(false, "PENDING").copy(publishRequiresVerification = false)))
    }

    @Test fun `认证审核中时说明在等审核`() {
        // 场景：认证已提交还没审核，点发布，应说明在审核中（issue #137）
        assertEquals(PublishBlock.Pending, publishBlock(session, identity(false, "PENDING")))
    }

    @Test fun `已认证和工作人员直接发布`() {
        // 场景：认证有效、平台工作人员、或认证状态还没查到，点发布，应直接放行（issue #137）
        assertNull(publishBlock(session, identity(true, "APPROVED")))
        assertNull(publishBlock(session.copy(staffRole = "OPERATOR"), identity(false)))
        assertNull(publishBlock(session.copy(role = "ADMIN"), identity(false)))
        assertNull(publishBlock(session, null))
    }

    @Test fun `认证完成后再点发布不再提示`() {
        // 场景：第一次点发布被提示，认证完成后再点，应放行且提示消失（issue #137）
        var block: PublishBlock? = PublishBlock.Unverified
        val gate = PublishGate { block }
        assertFalse(gate.pass())
        assertEquals(PublishBlock.Unverified, gate.asking)
        block = null
        assertTrue(gate.pass())
        assertNull(gate.asking)
    }
}
