package cn.tonglu.app.data.campus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChsiPageReaderTest {
    private val report = checkNotNull(javaClass.getResource("/campus/chsi-report.html")).readText()

    @Test fun readsReportFieldsAndLeavesImageNameBlank() {
        val fields = checkNotNull(ChsiPageReader.parse(report))
        assertFalse(fields.containsKey("name"))
        assertEquals("辽东学院", fields["school"])
        assertEquals("测试学院", fields["college"])
        assertEquals("测试专业", fields["major"])
        assertEquals("本科", fields["level"])
        assertEquals("在籍（注册学籍）", fields["status"])
        assertEquals("2024-09-01", fields["enrolledOn"])
        assertEquals("2028-06-30", fields["graduationOn"])
        assertEquals("2026-12-04", fields["updatedOn"])
        assertEquals("2027-06-30", fields["validUntil"])
        assertEquals("012345678901", fields["reportCode"])
    }

    @Test fun preservesSuspendedStatusForStaffReview() {
        assertEquals("休学", ChsiPageReader.parse(report.replace("在籍（注册学籍）", "休学"))?.get("status"))
    }

    @Test fun extractsPastExpiryAsDisplayed() {
        assertEquals("2020-06-30", ChsiPageReader.parse(report.replace("2027年6月30日", "2020年6月30日"))?.get("validUntil"))
    }

    @Test fun invalidDateRemainsUnread() {
        val fields = ChsiPageReader.parse(report.replace("2027年6月30日", "2027年2月30日"))
        assertNotNull(fields)
        assertNull(fields?.get("validUntil"))
    }

    @Test fun changedPairStructureRequiresManualScreenshot() {
        assertNull(ChsiPageReader.parse(report.replace("<td>辽东学院</td>", "<article>辽东学院</article>")))
    }

    @Test fun challengePageCannotBeMistakenForReport() {
        assertNull(ChsiPageReader.parse("<title>教育部学籍在线验证报告</title><main>请输入图形验证码</main>"))
    }
}
