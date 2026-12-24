package cn.tonglu.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS", application = android.app.Application::class)
class AppLocaleTest {
    @Test
    fun `系统语言为英文时仍显示中文`() {
        // 场景：手机系统语言设为英文，应用名与社区精选标题仍显示中文（issue #130）
        val app = RuntimeEnvironment.getApplication()
        assertEquals("瓶盖校区", app.getString(R.string.app_name))
        assertEquals("社区精选", app.getString(R.string.community_highlights))
    }
}
