package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CampusIdentityTest {
    private val emailOnly = CampusIdentityDto(
        schoolName = "辽东学院", campusEmailDomains = emptyList(), emailAvailable = false, manualAvailable = true,
        email = "student@example.test", emailAssociated = true, studentVerified = false,
        validUntil = null, applications = emptyList(),
    )

    @Test
    fun `an associated email alone is unverified`() {
        assertEquals("校园身份尚未认证", emailOnly.summary())
    }

    @Test
    fun `an associated email does not mask a pending application`() {
        val pending = CampusApplicationDto(
            "request", "辽东学院", "MANUAL", "PENDING", null, null, null, "2026-12-03",
        )
        assertEquals("校园身份审核中", emailOnly.copy(applications = listOf(pending)).summary())
    }

    @Test
    fun `verified student status is shown without an associated email`() {
        val verified = emailOnly.copy(email = null, emailAssociated = false, studentVerified = true)
        assertEquals("辽东学院 · 在读身份已核验", verified.summary())
    }
}
