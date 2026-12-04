package cn.tonglu.app.data

import com.google.gson.Gson
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 管理员重置密码后的强制改密标记（openspec/changes/admin-accounts 第 10 条）。
 * 关键兼容口径：**旧后端不带这个字段时视为 false**，不能把老用户挡在改密页。
 */
class AuthResponseMustChangePasswordTest {
    private val gson = Gson()

    private fun response(extra: String = "") = gson.fromJson(
        """{"accessToken":"t","user":{"id":"u1","username":"alice","displayName":"Alice"}$extra}""",
        AuthResponse::class.java,
    )

    @Test fun `missing mustChangePassword is false`() {
        assertFalse(response().mustChangePassword)
        assertFalse(LocalSession("t", "alice", "Alice").mustChangePassword)
    }

    @Test fun `true mustChangePassword is kept for login and refresh wiring`() {
        assertTrue(response(""","mustChangePassword":true""").mustChangePassword)
    }
}
