package cn.tonglu.app.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolDirectoryTest {
    @Test fun `安装包只对目录里的学校放行未加密网址`() {
        // 场景：学校教务只有 http，安装包要能打开它，同时不放行别的网站
        val config = File("src/main/res/xml/network_security_config.xml").readText()
        val allowed = Regex("<domain [^>]*>([^<]+)</domain>").findAll(config).map { it.groupValues[1] }.toSet()
        assertEquals(insecureSchoolHosts(), allowed)
        assertEquals(1, Regex("<base-config cleartextTrafficPermitted=\"false\"").findAll(config).count())
    }

    @Test fun `目录网址可以打开而手填的未加密网址不行`() {
        // 场景：用户选目录里的 http 学校可以打开；自己填 http 地址仍提示要 HTTPS
        SchoolDirectory.liaoning.forEach { assertEquals(it.url, ExternalScheduleParser.officialUrl(it.url)) }
        assertThrows(IllegalArgumentException::class.java) { ExternalScheduleParser.officialUrl("http://jw.example.edu.cn/") }
    }

    @Test fun `每所学校只出现一次`() {
        // 场景：搜索学校时，不出现重名或两个学校指向同一入口
        assertEquals(SchoolDirectory.liaoning.size, SchoolDirectory.liaoning.map { it.name }.toSet().size)
        assertEquals(SchoolDirectory.liaoning.size, SchoolDirectory.liaoning.map { it.url }.toSet().size)
    }

    @Test fun 企业微信扫码提示只给辽东学院() {
        // 场景：打开别校的教务登录页，不出现辽东学院的企业微信扫码提示
        assertTrue(cn.tonglu.app.ui.needsWeComScan("https://sso.liaodongu.edu.cn/login?service=x"))
        assertFalse(cn.tonglu.app.ui.needsWeComScan("http://jw.cmu.edu.cn/jwglxt/xtgl/login_slogin.html"))
        assertFalse(cn.tonglu.app.ui.needsWeComScan("https://a.edu.cn/login?service=https://jw.liaodongu.edu.cn"))
    }

    @Test fun 周次写成一眼能看懂的样子() {
        // 场景：导入预览里单双周和跳周不逐个列出周次
        assertEquals("1-15周(单)", WeekSpec.label((1..15 step 2).toList(), 1, 15))
        assertEquals("2-16周(双)", WeekSpec.label((2..16 step 2).toList(), 2, 16))
        assertEquals("1-8,10-16周", WeekSpec.label((1..8) + (10..16), 1, 16))
        assertEquals("5周", WeekSpec.label(listOf(5), 5, 5))
        assertEquals("1-16周", WeekSpec.label(emptyList(), 1, 16))
    }
}
