package cn.tonglu.app.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileNavigationTest {
    @Test
    fun `edit from my tab mounts only the editor and closes back to the tab`() {
        val stack = ProfileBackStack()
        stack.openEditor("me")
        val editor = ProfileDestination.Edit("me")
        assertEquals(listOf(editor), stack.destinations)
        stack.close(editor)
        assertTrue(stack.destinations.isEmpty())
    }

    @Test
    fun `edit from a public profile returns to the existing public route`() {
        val stack = ProfileBackStack()
        stack.openProfile("me", ProfileSection.Posts)
        val public = stack.destinations.single()
        stack.openEditor("me")
        stack.close(stack.destinations.last())
        assertEquals(listOf(public), stack.destinations)
    }
}
