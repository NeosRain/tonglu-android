package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.AppPalette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityHomeTest {
    @Test fun textCardPaletteIsStableForPositiveAndNegativeHashes() {
        val names = listOf("食堂", "吐槽", "校园学习资料互助")
        val expected = listOf(AppPalette.Moss, AppPalette.Ember, AppPalette.Mist)
        assertEquals(expected, names.map(::communityTextCardPalette))
    }

    @Test fun restoresCurrentCommunityTabs() {
        assertEquals(CommunityHomeTab.Following, restoreCommunityHomeTab("following"))
        assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab("recommended"))
        assertEquals(CommunityHomeTab.Circles, restoreCommunityHomeTab("circles"))
    }

    @Test fun restoresRemovedAndUnknownTabsToRecommended() {
        listOf("latest", "topic:食堂", "", null).forEach {
            assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab(it))
        }
    }

    @Test fun filteredOutItemsStillAdvanceTheFeedCursor() = runBlocking {
        val feed = CommunityList(2, { it: String -> it }, "加载失败", include = { it == "followed" }) { cursor, page ->
            when (page) {
                0 -> listOf("circle-only", "topic-only")
                1 -> {
                    assertEquals("topic-only", cursor)
                    listOf("followed")
                }
                else -> error("Unexpected page: $page")
            }
        }
        feed.load()
        assertTrue(feed.items.isEmpty())
        assertTrue(feed.hasMore)
        feed.load()
        assertEquals(listOf("followed"), feed.items)
    }
}
