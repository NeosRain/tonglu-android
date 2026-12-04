package cn.tonglu.app.ui.theme

import cn.tonglu.app.ui.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一次性外观迁移的三条硬规则（2026-12-03 真机走查）：
 * 1. 老用户首次启动 → 苔林绿 + 清自定义色 + 磨砂关；
 * 2. 二次启动不再覆盖 —— 用户迁移后改的设置必须保留；
 * 3. 新用户默认外观不变（苔林绿、磨砂关本来就是默认）。
 *
 * 用纯决策 [AppearanceMigration.pendingWrites] 钉住，不依赖 SharedPreferences。
 */
class AppearanceMigrationTest {

    @Test
    fun `首次迁移把老用户切到苔林绿并关闭液态玻璃`() {
        val writes = AppearanceMigration.pendingWrites(storedVersion = 0)
        requireNotNull(writes) { "未迁移过时必须产出写入计划" }

        assertEquals(AppearanceMigration.VERSION, writes[AppearanceMigration.VERSION_KEY])
        assertEquals(AppPalette.Moss.name, writes[AppearanceMigration.PALETTE_KEY])
        assertEquals(false, writes[AppearanceMigration.CUSTOM_KEY])
        assertEquals(0, writes[AppearanceMigration.ACCENT_KEY])
        assertEquals(false, writes[AppearanceMigration.GLASS_KEY])
    }

    @Test
    fun `主题模式属于用户明暗选择 不参与迁移`() {
        val writes = requireNotNull(AppearanceMigration.pendingWrites(0))
        assertFalse("跟随系统/浅/深不能被迁移改写", writes.containsKey("theme_mode"))
        assertFalse("旧 dark_theme 开关也不能被迁移改写", writes.containsKey("dark_theme"))
    }

    @Test
    fun `二次启动不再覆盖用户迁移后改的设置`() {
        assertNull(
            "版本已到 2 时哪怕用户改回雾蓝/自定义色/开玻璃，也不许覆盖",
            AppearanceMigration.pendingWrites(AppearanceMigration.VERSION),
        )
        assertNull(
            "更高版本标记同理",
            AppearanceMigration.pendingWrites(AppearanceMigration.VERSION + 1),
        )
    }

    @Test
    fun `新用户默认外观不变`() {
        // 新装用户本来就没有偏好：写入的值必须正好等于默认值，不能出现「首次启动变了个样」。
        val writes = requireNotNull(AppearanceMigration.pendingWrites(0))
        assertEquals(AppPalette.Moss.name, writes[AppearanceMigration.PALETTE_KEY])
        assertEquals(false, writes[AppearanceMigration.CUSTOM_KEY])
        assertEquals(false, writes[AppearanceMigration.GLASS_KEY])
        assertTrue(
            "迁移只写版本标记和外观键，不动其它偏好",
            writes.keys.all { it in setOf(
                AppearanceMigration.VERSION_KEY,
                AppearanceMigration.PALETTE_KEY,
                AppearanceMigration.CUSTOM_KEY,
                AppearanceMigration.ACCENT_KEY,
                AppearanceMigration.GLASS_KEY,
            ) },
        )
    }
}
