package cn.tonglu.app.data.ai

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.AEADBadTagException

/**
 * issue #070：真机上 `tonglu_english_ai` 的加密 keyset 解不开（KeyStore MAC 校验失败），
 * 旧实现把异常吞成「只存内存」，填的 key 一重启（每次更新必重启）就没了。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class AiAccountStoreKeysetTest {
    private val app: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() { AiAccountStore.forgetMemory(); app.deleteSharedPreferences("tonglu_english_ai") }

    /** 打不开就抛 AEADBadTag，直到容器文件被删掉——模拟坏 keyset。 */
    private fun brokenUntilDeleted(): (Context, String) -> SharedPreferences = { ctx, name ->
        val file = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
        if (file.getString("__broken", null) != null) throw RuntimeException("open", AEADBadTagException("decryption failed"))
        file
    }

    @Test fun 坏keyset会重建容器_保存的key重启后还在() {
        // 场景：旧容器坏了（解不开），用户重新填 key 保存
        app.getSharedPreferences("tonglu_english_ai", Context.MODE_PRIVATE).edit().putString("__broken", "x").commit()
        val store = AiAccountStore(app, brokenUntilDeleted())
        assertTrue("坏容器重建后应能落盘", store.save(AiAccountConfig("deepseek", "https://api.deepseek.com", "deepseek-flash", "sk-fixture")))
        // 场景：App 更新/重启（内存缓存清空），再读
        AiAccountStore.forgetMemory()
        assertEquals("sk-fixture", AiAccountStore(app, brokenUntilDeleted()).load().apiKey)
    }

    @Test fun 存储真不可用时保存要告诉调用方失败() {
        // 场景：非 keyset 损坏的故障（比如设备锁着），不能删用户数据，也不能假装存好了
        val store = AiAccountStore(app) { _, _ -> throw IllegalStateException("keystore locked") }
        assertFalse(store.save(AiAccountConfig("deepseek", "https://api.deepseek.com", "deepseek-flash", "sk-fixture")))
    }
}
