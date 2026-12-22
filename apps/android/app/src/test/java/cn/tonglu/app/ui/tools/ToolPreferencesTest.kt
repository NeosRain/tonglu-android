package cn.tonglu.app.ui.tools

import android.content.SharedPreferences
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.ToolPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class ToolPreferencesTest {
    private val school = SchoolInfo("ld", CampusServices.LEGACY_SCHOOL_NAME, "丹东",
        features = listOf("map", "classroom", "site", "score"))

    @Test
    fun `题库改名刷题`() {
        // 场景：工具目录的原题库入口保留标识，显示刷题。
        assertEquals("刷题", ToolCatalog.entries.single { it.id == "questions" }.title)
    }

    private val books = ToolCatalog.entries.first { it.id == CampusServices.BOOKS }
    private val library = ToolCatalog.entries.first { it.destination == ToolDestination.Page.Library }

    @Test
    fun hidingPinnedEntryFreesASlotForAnotherTool() {
        val storage = memoryPreferences()
        val preferences = ToolPreferences(storage, school)
        preferences.setLabEnabled(library.id, true)
        preferences.setShortcut(books, true)
        assertTrue(preferences.isShortcut(books))
        assertFalse(preferences.canPin(library))

        preferences.setVisible(books, false)

        assertTrue(preferences.canPin(library))
        preferences.setShortcut(library, true)
        assertTrue(ToolPreferences(storage, school).isShortcut(library))
    }

    @Test
    fun showingHiddenEntryAgainKeepsTheFourVisiblePins() {
        val storage = memoryPreferences()
        val preferences = ToolPreferences(storage, school)
        preferences.setLabEnabled(library.id, true)
        preferences.setShortcut(books, true)
        preferences.setVisible(books, false)
        preferences.setShortcut(library, true)
        val pinnedBeforeShowing = preferences.shortcuts

        preferences.setVisible(books, true)

        val restored = ToolPreferences(storage, school)
        assertTrue(restored.isVisible(books))
        assertFalse(restored.isShortcut(books))
        assertEquals(4, restored.shortcuts.size)
        assertEquals(pinnedBeforeShowing, restored.shortcuts)
    }

    @Test
    fun oldSavedHiddenPinDoesNotReturnWhenShown() {
        val storage = memoryPreferences(mapOf(books.id to false, "home_shortcuts" to setOf(books.id)))
        val preferences = ToolPreferences(storage, school)
        assertFalse(preferences.isShortcut(books))

        preferences.setVisible(books, true)

        assertFalse(ToolPreferences(storage, school).isShortcut(books))
    }

    @Test
    fun mergedPinsCollapseToVisibleGroupsAndRemovedTimetableFreesItsSlot() {
        val storage = memoryPreferences(mapOf("home_shortcuts" to
            setOf("personal-library", "resume-reading", "jw", "portal", "timetable")))
        val preferences = ToolPreferences(storage, school)
        preferences.setLabEnabled(library.id, true)
        assertEquals(setOf("library", "campus-websites"), preferences.shortcuts.map { it.id }.toSet())
        assertTrue(preferences.canPin(books))
    }

    @Test
    fun hiddenWebsiteStaysHiddenAndDoesNotPinTheGroup() {
        val storage = memoryPreferences(mapOf("jw" to false, "home_shortcuts" to setOf("jw")))
        val preferences = ToolPreferences(storage, school)
        val academic = ToolCatalog.websiteEntries.first { it.id == "jw" }
        assertFalse(preferences.isVisible(academic))
        assertFalse(preferences.isShortcut(ToolCatalog.campusWebsites))
        assertTrue(preferences.isVisible(ToolCatalog.campusWebsites))
    }

    @Test fun `搜索按功能名过滤`() {
        // 场景：在全部工具输入关键词，即时匹配功能名和自习别名，没有命中返回空列表。
        val preferences = ToolPreferences(memoryPreferences(), school)
        fun results(query: String) = preferences.search(query).map { it.title }
        assertEquals(listOf("成绩"), results("成绩"))
        assertEquals(listOf("空教室"), results("自习"))
        assertEquals(listOf("空教室"), results("找自习室"))
        assertTrue(results("不存在").isEmpty())
    }

    @Test fun `搜索和首页不显示本校未开通的功能`() {
        // 场景：切换到未开通地图与空教室的学校，搜索和已固定的入口均不暴露功能。
        val storage = memoryPreferences(mapOf("home_shortcuts" to setOf("campus-map", "empty-classroom", "library")))
        val preferences = ToolPreferences(storage, school.copy(features = emptyList()))
        preferences.setLabEnabled(library.id, true)
        assertTrue(preferences.search("自习").isEmpty())
        assertTrue(preferences.search("地图").isEmpty())
        assertEquals(listOf("library"), preferences.shortcuts.map { it.id })
        assertEquals(3, ToolPreferences(storage, school).shortcuts.size)
    }

    @Test fun `在别校调整常用时保留本校专属入口`() {
        // 场景：逛别校时移除书库，切回本校后原来固定的地图还在。
        val storage = memoryPreferences(mapOf("home_shortcuts" to setOf("campus-map", "library")))
        val preferences = ToolPreferences(storage, school.copy(features = emptyList()))
        preferences.setLabEnabled(library.id, true)
        preferences.toggleShortcut(library)
        assertEquals(listOf("校园地图"), ToolPreferences(storage, school).shortcuts.map { it.title })
    }

    @Test fun `长按固定已满不替换`() {
        // 场景：已有四个常用工具，长按第五个提示已满，移除一个后可固定并持久保存。
        val storage = memoryPreferences()
        val preferences = ToolPreferences(storage, school)
        assertEquals("首页常用已满，先移除一个", preferences.toggleShortcut(ToolCatalog.classroom))
        assertEquals(listOf("考试日历", "竞赛", "校园地图", "二手书"), preferences.shortcuts.map { it.title })
        preferences.toggleShortcut(books)
        preferences.toggleShortcut(ToolCatalog.classroom)
        assertEquals(listOf("考试日历", "竞赛", "校园地图", "空教室"), ToolPreferences(storage, school).shortcuts.map { it.title })
    }
}

internal fun memoryPreferences(initial: Map<String, Any> = emptyMap()): SharedPreferences {
    val values = initial.toMutableMap<String, Any?>()
    return proxy { _, method, args ->
        when (method) {
            "getBoolean", "getStringSet" -> values[args[0]] ?: args[1]
            "edit" -> {
                val changes = mutableMapOf<String, Any?>()
                proxy<SharedPreferences.Editor> { editor, editMethod, editArgs ->
                    when (editMethod) {
                        "putBoolean", "putStringSet" -> {
                            changes[editArgs[0] as String] = editArgs[1]
                            editor
                        }
                        "apply" -> values.putAll(changes)
                        else -> error("Unexpected editor method $editMethod")
                    }
                }
            }
            else -> error("Unexpected preferences method $method")
        }
    }
}

private inline fun <reified T : Any> proxy(crossinline invoke: (Any, String, Array<out Any?>) -> Any?): T {
    val type = T::class.java
    return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { instance, method, args ->
        invoke(instance, method.name, args.orEmpty())
    } as T
}
