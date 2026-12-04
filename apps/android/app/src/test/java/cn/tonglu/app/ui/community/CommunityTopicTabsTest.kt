package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.TopicDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityTopicTabsTest {
    private fun topic(id: String, name: String) = TopicDto(id, name, description = null, postCount = null)

    @Test fun leadingHashAndSpacesAreIgnored() {
        val canteen = topic("t1", "食堂")
        assertEquals(canteen, findTopicByName(listOf(canteen), "  # 食堂 "))
    }

    @Test fun comparisonIsCaseInsensitive() {
        val reading = topic("t2", "Reading Club")
        assertEquals(reading, findTopicByName(listOf(reading), " #reading CLUB "))
    }

    @Test fun leadingHashIsRemovedFromBothSides() {
        val canteen = topic("t3", "#食堂")
        assertEquals(canteen, findTopicByName(listOf(canteen), "食堂"))
    }

    @Test fun missingTopicReturnsNull() {
        val topics = listOf(topic("t1", "食堂"), topic("t2", "吐槽"))
        assertNull(findTopicByName(topics, "找搭子"))
    }

    @Test fun blankNamesNeverMatch() {
        val topics = listOf(topic("t1", "食堂"))
        assertNull(findTopicByName(topics, ""))
        assertNull(findTopicByName(topics, "   "))
        assertNull(findTopicByName(topics, "#"))
        assertNull(findTopicByName(emptyList(), "食堂"))
    }

    @Test fun topicTabRoundTrips() {
        val tab = topicTab("找搭子")
        assertEquals("topic:找搭子", tab)
        assertEquals("找搭子", feedTopicNameOf(tab))
        assertNull(feedTopicNameOf("recommended"))
        assertNull(feedTopicNameOf("topic:"))
    }

    @Test fun normalizeKeepsInnerSpaces() {
        assertEquals("reading club", normalizeTopicName("# Reading Club "))
    }

    @Test fun composeUsesTheExistingTopicId() {
        val canteen = topic("t1", "食堂")
        assertEquals(CommunityComposeTarget(topic = canteen), feedComposeTarget("食堂", canteen))
    }

    @Test fun composeKeepsTheTabNameBeforeTheTopicExists() {
        assertEquals(CommunityComposeTarget(topicName = "找搭子"), feedComposeTarget("找搭子", null))
    }

    @Test fun composeLeavesTheTopicBlankOnGeneralFeedTabs() {
        assertEquals(CommunityComposeTarget(), feedComposeTarget(null, null))
    }
}
