package cn.tonglu.app.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChsiReportLinkTest {
    @Test
    fun buildsOfficialReportUrlForBothSubmittedFormats() {
        assertEquals(
            "https://www.chsi.com.cn/xlcx/bg.do?vcode=012345678901&srcid=bgcx",
            chsiReportUrl("012345678901"),
        )
        assertEquals(
            "https://www.chsi.com.cn/xlcx/bg.do?vcode=XABCDEF012345678&srcid=bgcx",
            chsiReportUrl("Xabcdef012345678"),
        )
    }

    @Test
    fun rejectsCodesOutsideTheSubmissionFormat() {
        for (code in listOf(null, "", "01234567890", "0123456789012345", "Babcdef012345678", "Aabcdef01234567&", "012345678901\n")) {
            assertNull(code, chsiReportUrl(code))
        }
    }
}
