package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardHomeTest {
    @Test
    fun coverKeepsItsColorsAndMotifForTheSameName() {
        assertEquals(boardCoverStyle("AI 自习室"), boardCoverStyle("  ai 自习室  "))
    }

    @Test
    fun similarlyNamedCirclesUseDifferentHues() {
        assertNotEquals(boardCoverStyle("英语角一群").hue, boardCoverStyle("英语角二群").hue)
    }

    @Test
    fun restoresChosenTab() {
        assertEquals(BoardTab.Featured, restoreBoardTab("featured", supportsHot = true))
        assertEquals(BoardTab.Latest, restoreBoardTab("latest", supportsHot = true))
    }

    @Test
    fun defaultsToHotWhenTheSavedTabWasRemoved() {
        assertEquals(BoardTab.Hot, restoreBoardTab("pinned", supportsHot = true))
    }

    @Test
    fun olderServerUsesLatestWhenItDoesNotSupportHot() {
        assertEquals(BoardTab.Latest, restoreBoardTab("hot", supportsHot = false))
    }

    @Test
    fun joiningDoesNotRequireConfirmation() {
        assertEquals(true, boardMembershipTarget(joined = false))
    }

    @Test
    fun leavingRequiresConfirmationBeforeSendingTheRequest() {
        assertNull(boardMembershipTarget(joined = true))
        assertEquals(false, boardMembershipTarget(joined = true, confirmed = true))
    }
}
