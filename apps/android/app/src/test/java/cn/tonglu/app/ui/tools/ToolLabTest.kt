package cn.tonglu.app.ui.tools

import androidx.compose.ui.graphics.Color
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.ToolPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolLabTest {
    private val school = SchoolInfo("ld", CampusServices.LEGACY_SCHOOL_NAME, "丹东",
        features = listOf("map", "classroom", "site", "score", "jw"))

    @Test fun `实验室默认关时全部工具不含八项`() {
        // 场景：新装打开全部工具，保留原分组和组内顺序，隐藏八项实验功能（issue #094）。
        val tools = ToolPreferences(memoryPreferences(), school).visibleEntries
        assertEquals(mapOf(
            "学习" to listOf("考试日历", "竞赛"),
            "生活" to listOf("二手书", "网盘", "不做清单", "生活缴费"),
            "校园" to listOf("校园地图", "空教室", "校园网站", "教务导入", "成绩"),
        ), tools.groupBy({ it.group.title }, { it.title }))
    }

    @Test fun `升级后旧快捷入口里的书库默认隐藏且不能直接固定`() {
        // 场景：旧版固定了书库的用户升级，未开启实验时首页与入口管理都不提供书库（issue #094）。
        val prefs = ToolPreferences(memoryPreferences(mapOf("home_shortcuts" to setOf("library"))), school)
        assertEquals(emptyList<String>(), prefs.shortcuts.map { it.id })
        assertFalse(prefs.canPin(ToolCatalog.entries.single { it.id == "library" }))
    }

    @Test fun `打开刷题后刷题回到学习分组且不在实验室`() {
        // 场景：打开刷题后重建偏好，学习分组恢复刷题，实验室待开启列表少一项（issue #094）。
        val storage = memoryPreferences()
        ToolPreferences(storage, school).setLabEnabled("questions", true)
        val prefs = ToolPreferences(storage, school)
        assertEquals(ToolGroup.Study, prefs.visibleEntries.single { it.id == "questions" }.group)
        assertFalse(ToolLab.labItems(prefs.labEnabled).any { it.id == "questions" })
        assertEquals("7 个还在打磨的功能，抢先试", prefs.labCardText)
        prefs.toggleShortcut(ToolCatalog.entries.single { it.id == "books" })
        assertTrue(prefs.canPin(prefs.visibleEntries.single { it.id == "questions" }))
    }

    @Test fun `关掉已在快捷入口的番茄钟后快捷入口不显示它但偏好保留`() {
        // 场景：关闭已固定的番茄钟后修改其他常用工具，重启再开启时恢复原位（issue #094）。
        val storage = memoryPreferences(mapOf("home_shortcuts" to setOf("exam-calendar", "pomodoro", "netdisk")))
        val prefs = ToolPreferences(storage, school)
        prefs.setLabEnabled("pomodoro", true)
        assertEquals(listOf("考试日历", "番茄钟", "网盘"), prefs.shortcuts.map { it.title })
        prefs.setLabEnabled("pomodoro", false)
        assertEquals(listOf("考试日历", "网盘"), prefs.shortcuts.map { it.title })
        prefs.toggleShortcut(ToolCatalog.campusWebsites)
        val restored = ToolPreferences(storage, school)
        assertEquals(listOf("考试日历", "网盘", "校园网站"), restored.shortcuts.map { it.title })
        restored.setLabEnabled("pomodoro", true)
        assertEquals(listOf("考试日历", "番茄钟", "网盘", "校园网站"), restored.shortcuts.map { it.title })
    }

    @Test fun `实验室按三组排列且组内顺序固定`() {
        // 场景：首次打开实验室，按指定顺序列出三组八项（issue #094）。
        assertEquals(listOf("学习", "计划与效率", "工具"), ToolLab.groups.map { it.title })
        assertEquals(listOf(
            listOf("questions", "english", "library"),
            listOf("study-plan", "pomodoro", "diary-plans", "course-notes"),
            listOf("localsend"),
        ), ToolLab.groups.map { group -> group.items.map { it.id } })
    }

    @Test fun `搜索英语时关着也能搜到并标实验室`() {
        // 场景：搜索关闭的英语时指向实验室，开启后同一关键词直达工具（issue #094）。
        val prefs = ToolPreferences(memoryPreferences(), school)
        assertFalse(prefs.search(" ").any { it.id == "english" })
        val entry = prefs.search(" 英语 ").single()
        assertEquals("english", entry.id)
        assertEquals("实验室", prefs.labLabel(entry))
        prefs.setLabEnabled("english", true)
        assertEquals(null, prefs.labLabel(prefs.search("英语").single()))
    }

    @Test fun `全部打开后实验室入口卡隐藏`() {
        // 场景：从默认八项逐一开启，到零隐藏卡片，再关闭文件互传恢复一项（issue #094）。
        val prefs = ToolPreferences(memoryPreferences(), school)
        assertEquals("8 个还在打磨的功能，抢先试", prefs.labCardText)
        ToolLab.labIds.forEach { prefs.setLabEnabled(it, true) }
        assertEquals(null, prefs.labCardText)
        prefs.setLabEnabled("localsend", false)
        assertEquals("1 个还在打磨的功能，抢先试", prefs.labCardText)
    }

    @Test fun `每个工具都有不重复的实心底色`() {
        // 场景：默认目录和实验室分别使用不重复的实心底色，跨页沿用指定色（issue #093）。
        val entries = ToolCatalog.entries
        val regular = ToolLab.visibleTools(entries, emptySet())
        val lab = entries.filter { it.id in ToolLab.labIds }
        assertEquals(11, regular.map { it.tint }.distinct().size)
        assertEquals(8, lab.map { it.tint }.distinct().size)
        assertTrue(entries.all { it.tint.alpha == 1f })
        assertEquals(Color(0xFF3B82F6), entries.single { it.id == "exam-calendar" }.tint)
        assertEquals(Color(0xFFF59E0B), entries.single { it.id == "competitions" }.tint)
        assertEquals(Color(0xFF6366F1), entries.single { it.id == "questions" }.tint)
        assertEquals(Color(0xFF0EA5E9), entries.single { it.id == "localsend" }.tint)
    }

    @Test fun `深色模式底色压暗一成且保持实心`() {
        // 场景：切换深色时各通道降低一成，浅色保留原色（issue #093）。
        val color = Color(0xFF6432C8)
        assertEquals(color, toolIconColor(color, dark = false))
        assertEquals(Color(0xFF5A2DB4), toolIconColor(color, dark = true))
    }
}
