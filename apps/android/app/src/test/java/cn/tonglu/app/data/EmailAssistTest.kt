package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class EmailAssistTest {
    @Test fun `输入几个字后列出常用后缀，继续输入按字母筛选`() {
        // 场景：注册时刚打完 QQ 号，直接点 @qq.com；打了 @1 就只剩 163、126、139。
        assertEquals(listOf("21853@qq.com", "21853@163.com", "21853@126.com", "21853@gmail.com"), emailAssist("21853").options)
        assertEquals(listOf("21853@163.com", "21853@126.com", "21853@139.com"), emailAssist("21853@1").options)
        assertEquals(EmailAssist(), emailAssist("21"))
    }

    @Test fun `后缀打错时给出改正后的邮箱`() {
        // 场景：2026-12-23 有同学注册时把 qq.com 打成 qq.con，一直收不到验证码。
        assertEquals("liu@qq.com", emailAssist("liu@qq.con").fix)
        assertEquals("liu@qq.com", emailAssist("liu@qqq.com").fix)
        assertEquals("liu@gmail.com", emailAssist("liu@gmial.com").fix)
        assertEquals("liu@163.com", emailAssist("liu@163.cmo").fix)
        assertEquals("liu@outlook.com", emailAssist("liu@outlok.com").fix)
        assertEquals("liu@company.com", emailAssist("liu@company.con").fix)
    }

    @Test fun `填对的和真实存在的其他邮箱不打扰`() {
        // 场景：学校邮箱、企业邮箱，以及和 gmail 只差一个字母但真实存在的 mail.com。
        listOf("liu@qq.com", "liu@mail.com", "liu@sina.cn", "liu@liaodongu.edu.cn", "liu@vip.qq.com", "a b@qq.con", "@qq.con", "a@b@qq.con")
            .forEach { assertEquals(it, EmailAssist(), emailAssist(it)) }
    }

    @Test fun `用户名和邮箱共用的登录框，输到 at 符号才提示`() {
        // 场景：用用户名登录的人不该看到邮箱后缀。
        assertEquals(EmailAssist(), emailAssist("neosrain", emailOnly = false))
        assertEquals("neosrain@qq.com", emailAssist("neosrain@q", emailOnly = false).options.first())
    }

    @Test fun `学校邮箱只列本校后缀`() {
        // 场景：校园认证时填学校邮箱，只能用学校的后缀。
        val school = listOf("example.edu.cn")
        assertEquals(listOf("2023001@example.edu.cn"), emailAssist("2023001", domains = school).options)
        assertEquals("2023001@example.edu.cn", emailAssist("2023001@exmaple.edu.cn", domains = school).fix)
    }
}
