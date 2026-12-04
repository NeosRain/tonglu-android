package cn.tonglu.app.ui.tools

import android.content.SharedPreferences
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.ui.ToolPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class ToolPreferencesTest {
    private val books = ToolCatalog.entries.first { it.id == CampusServices.BOOKS }
    private val library = ToolCatalog.entries.first { it.destination == ToolDestination.Page.Library }

    @Test
    fun hidingPinnedEntryFreesASlotForAnotherTool() {
        val storage = memoryPreferences()
        val preferences = ToolPreferences(storage)
        preferences.setShortcut(books, true)
        assertTrue(preferences.isShortcut(books))
        assertFalse(preferences.canPin(library))

        preferences.setVisible(books, false)

        assertTrue(preferences.canPin(library))
        preferences.setShortcut(library, true)
        assertTrue(ToolPreferences(storage).isShortcut(library))
    }

    @Test
    fun showingHiddenEntryAgainKeepsTheFourVisiblePins() {
        val storage = memoryPreferences()
        val preferences = ToolPreferences(storage)
        preferences.setShortcut(books, true)
        preferences.setVisible(books, false)
        preferences.setShortcut(library, true)
        val pinnedBeforeShowing = preferences.shortcuts

        preferences.setVisible(books, true)

        val restored = ToolPreferences(storage)
        assertTrue(restored.isVisible(books))
        assertFalse(restored.isShortcut(books))
        assertEquals(4, restored.shortcuts.size)
        assertEquals(pinnedBeforeShowing, restored.shortcuts)
    }

    @Test
    fun oldSavedHiddenPinDoesNotReturnWhenShown() {
        val storage = memoryPreferences(mapOf(books.id to false, "home_shortcuts" to setOf(books.id)))
        val preferences = ToolPreferences(storage)
        assertFalse(preferences.isShortcut(books))

        preferences.setVisible(books, true)

        assertFalse(ToolPreferences(storage).isShortcut(books))
    }

    @Test
    fun mergedPinsCollapseToVisibleGroupsAndRemovedTimetableFreesItsSlot() {
        val storage = memoryPreferences(mapOf("home_shortcuts" to
            setOf("personal-library", "resume-reading", "jw", "portal", "timetable")))
        val preferences = ToolPreferences(storage)
        assertEquals(setOf("library", "campus-websites"), preferences.shortcuts.map { it.id }.toSet())
        assertTrue(preferences.canPin(books))
    }

    @Test
    fun hiddenWebsiteStaysHiddenAndDoesNotPinTheGroup() {
        val storage = memoryPreferences(mapOf("jw" to false, "home_shortcuts" to setOf("jw")))
        val preferences = ToolPreferences(storage)
        val academic = ToolCatalog.websiteEntries.first { it.id == "jw" }
        assertFalse(preferences.isVisible(academic))
        assertFalse(preferences.isShortcut(ToolCatalog.campusWebsites))
        assertTrue(preferences.isVisible(ToolCatalog.campusWebsites))
    }

    private fun memoryPreferences(initial: Map<String, Any> = emptyMap()): SharedPreferences {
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
}
