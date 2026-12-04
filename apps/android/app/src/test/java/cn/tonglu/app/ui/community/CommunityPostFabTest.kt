package cn.tonglu.app.ui.community

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityPostFabTest {
    @Test fun collapsesWhenScrollingTowardLaterPosts() {
        assertFalse(communityPostFabExpanded(canScrollBackward = true, lastScrolledForward = true))
    }

    @Test fun expandsWhenScrollingBackTowardEarlierPosts() {
        assertTrue(communityPostFabExpanded(canScrollBackward = true, lastScrolledForward = false))
    }

    @Test fun expandsAtTopRegardlessOfLastScrollDirection() {
        assertTrue(communityPostFabExpanded(canScrollBackward = false, lastScrolledForward = true))
        assertTrue(communityPostFabExpanded(canScrollBackward = false, lastScrolledForward = false))
    }
}
