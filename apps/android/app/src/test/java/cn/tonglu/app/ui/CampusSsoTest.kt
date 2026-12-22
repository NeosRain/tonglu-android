package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CampusSsoTest {
    @Test fun `导入课表和成绩打开学校新的统一认证`() {
        // 场景：学校停用 ldxy.cn 后导入成绩，登录页打开新域名且登录后回到成绩页（issue #113）
        assertEquals(
            "https://sso.liaodongu.edu.cn/sso/cas3/APP028/login?service=" +
                "https%3A%2F%2Fjw.liaodongu.edu.cn%2Fjwapp%2Fsys%2Fcjcx%2F%2Adefault%2Findex.do",
            ssoLoginUrl(SCORE_PAGE),
        )
    }

    @Test fun `登录页和教务页能分清`() {
        // 场景：登录页地址里带着教务域名，也要认成登录页而不是已经登录（issue #113）
        val login = ssoLoginUrl(SCORE_PAGE)
        assertTrue(isSsoUrl(login))
        assertFalse(isJwUrl(login))
        assertTrue(isJwUrl("https://jw.liaodongu.edu.cn/jwapp/sys/homeapp/index.do"))
    }
}
