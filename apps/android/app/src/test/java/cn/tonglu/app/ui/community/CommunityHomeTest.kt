package cn.tonglu.app.ui.community

import cn.tonglu.app.data.PostCountDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.ui.AppPalette
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityHomeTest {
    @Test fun `正负哈希的社区文字卡稳定选择两种预设`() {
        // 场景：按名称生成社区文字卡，正负哈希都稳定映射到新主题。
        val names = listOf("食堂", "吐槽", "校园学习资料互助")
        val expected = listOf(AppPalette.Persimmon, AppPalette.Persimmon, AppPalette.Porcelain)
        assertEquals(expected, names.map(::communityTextCardPalette))
    }

    @Test fun restoresCurrentCommunityTabs() {
        assertEquals(CommunityHomeTab.Following, restoreCommunityHomeTab("following"))
        assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab("recommended"))
        assertEquals(CommunityHomeTab.Hot, restoreCommunityHomeTab("hot"))
        assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab("topics"))
        assertEquals(CommunityHomeTab.Circles, restoreCommunityHomeTab("circles"))
    }

    @Test fun channelsUseTheRequestedSwipeOrder() {
        assertEquals(
            listOf(CommunityHomeTab.Following, CommunityHomeTab.Recommended, CommunityHomeTab.Hot,
                CommunityHomeTab.Circles),
            communityFeedTabs,
        )
    }

    @Test fun newCommunityHomeStartsOnHeadlines() {
        assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab(null))
    }

    @Test fun hotBoardUsesTodayHotWithoutFallback() = runBlocking {
        val hot = listOf(PostDto("hot-1", "GENERAL", "今日热门", "正文"),
            PostDto("hot-2", "GENERAL", "今日热门", "正文", _count = PostCountDto(likes = 500)))
        var fellBack = false
        val result = loadHotWithFallback({ hot }, { error("不应请求推荐流") }) { fellBack = true }
        assertEquals(hot, result)
        assertFalse(fellBack)
    }

    @Test fun hotBoardFallsBackToRecommendedWhenTheEndpointFails() = runBlocking {
        val recommended = listOf(PostDto("recommended-1", "GENERAL", "推荐", "正文"))
        var failure: Throwable? = null
        val result = loadHotWithFallback({ throw IllegalStateException("404") }, { recommended }) {
            failure = it
        }
        assertEquals(recommended, result)
        assertNotNull(failure)
    }

    @Test fun emptyHotBoardRanksOnlyTheFirstTwentyRecommendationsByEngagement() = runBlocking {
        val posts = List(21) { PostDto(id = "post-$it", category = "GENERAL", body = "正文") }.toMutableList()
        posts[2] = posts[2].copy(_count = PostCountDto(likes = 3))
        posts[3] = posts[3].copy(_count = PostCountDto(comments = 2, favorites = 1))
        posts[4] = posts[4].copy(_count = PostCountDto(favorites = 3))
        posts[20] = posts[20].copy(_count = PostCountDto(likes = 500))

        val result = loadHotWithFallback({ emptyList() }, { posts }) { error("空榜是正常响应") }

        val expected = listOf(3, 2, 4, 0, 1) + (5..19)
        assertEquals(expected.map { "post-$it" }, result.map(PostDto::id))
    }

    @Test fun recommendedBoardPagesByNumberWithoutCursor() = runBlocking {
        val sorts = mutableListOf<String>()
        val cursors = mutableListOf<String?>()
        val pages = mutableListOf<Int?>()
        loadCommunityFeedPage({ sort, cursor, page ->
            sorts += sort
            cursors += cursor
            pages += page
            emptyList()
        }, "recommended", "ignored", page = 3)
        assertEquals(listOf("recommended"), sorts)
        assertEquals(listOf<String?>(null), cursors)
        assertEquals(listOf<Int?>(3), pages)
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
