package cn.tonglu.app.ui.theme

import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.glass.NAVIGATION_GLASS_PREF_KEY
import cn.tonglu.app.ui.glass.readNavigationGlassPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 一次性外观迁移重置调色板和自定义色，明暗模式和新液态玻璃偏好独立保存。
 */
class AppearanceMigrationTest {

    @Test
    fun `首次迁移把老用户切到苔林绿并清除自定义色`() {
        val writes = AppearanceMigration.pendingWrites(storedVersion = 0)
        requireNotNull(writes) { "未迁移过时必须产出写入计划" }

        assertEquals(AppearanceMigration.VERSION, writes[AppearanceMigration.VERSION_KEY])
        assertEquals(AppPalette.Moss.name, writes[AppearanceMigration.PALETTE_KEY])
        assertEquals(false, writes[AppearanceMigration.CUSTOM_KEY])
        assertEquals(0, writes[AppearanceMigration.ACCENT_KEY])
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
    fun `迁移不写入液态玻璃偏好`() {
        val writes = requireNotNull(AppearanceMigration.pendingWrites(0))
        assertFalse(writes.containsKey("glass_nav"))
        assertFalse(writes.containsKey(NAVIGATION_GLASS_PREF_KEY))
    }

    @Test
    fun `新版液态玻璃未设置时开启 包括旧键为关闭的用户`() {
        for (saved in listOf(emptyMap(), mapOf("glass_nav" to false))) {
            assertTrue(readNavigationGlassPreference { key, default -> saved.getOrDefault(key, default) })
        }
    }

    @Test
    fun `新版设置中手动关闭液态玻璃后继续关闭`() {
        val saved = mapOf("glass_nav" to true, "glass_nav_v2" to false)
        assertFalse(readNavigationGlassPreference { key, default -> saved.getOrDefault(key, default) })
    }
}
