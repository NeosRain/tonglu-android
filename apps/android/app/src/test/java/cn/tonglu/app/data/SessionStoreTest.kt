package cn.tonglu.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.AEADBadTagException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SessionStoreTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val healthy: (Context) -> SharedPreferences = { it.getSharedPreferences("tonglu_session", 0) }
    private val broken: (Context) -> SharedPreferences = { throw AEADBadTagException() }
    private val session = LocalSession(token = "t1", username = "stu", displayName = "同学甲", userId = "u1",
        refreshToken = "r1", sessionId = "s1")

    @Test fun `刷机后系统密钥失效仍保持登录`() {
        // 场景：登录后刷机，系统密钥失效，加密的登录状态解不开，打开应用仍是原账号（issue #127）
        SessionStore(app, healthy).save(session)
        assertEquals(session, SessionStore(app, broken).read())
    }

    @Test fun `旧版本已登录的账号升级后也有恢复副本`() {
        // 场景：旧版登录过、没有副本，升级后打开过一次应用再刷机，不用重新登录（issue #127）
        SessionStore(app, healthy).save(session)
        app.deleteSharedPreferences("tonglu_session_recovery")
        SessionStore(app, healthy).read()
        assertEquals(session, SessionStore(app, broken).read())
    }

    @Test fun `密钥失效期间续期后用的是新令牌`() {
        // 场景：刷机后令牌续期，之后系统密钥恢复可用，读到的是新令牌而不是旧的（issue #127）
        SessionStore(app, healthy).save(session)
        SessionStore(app, broken).save(session.copy(token = "t2", refreshToken = "r2"))
        assertEquals("r2", SessionStore(app, healthy).read()?.refreshToken)
    }

    @Test fun `退出登录后两份都清掉`() {
        // 场景：退出账号后再刷机，不会自动登录回去（issue #127）
        SessionStore(app, healthy).save(session)
        SessionStore(app, healthy).clear()
        assertNull(SessionStore(app, healthy).read())
        assertThrows(AEADBadTagException::class.java) { SessionStore(app, broken).read() }
    }

    @Test fun `密钥失效时也能退出登录`() {
        // 场景：刷机后靠副本登录着，点退出能退干净（issue #127）
        SessionStore(app, healthy).save(session)
        SessionStore(app, broken).clear()
        assertNull(SessionStore(app, healthy).read())
    }
}
