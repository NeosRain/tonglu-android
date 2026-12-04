package cn.tonglu.app.ui.community

import cn.tonglu.app.data.PostDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityBannerTest {
    private fun post(id: String, featuredAt: String? = "2026-12-03T10:00:00Z", visibility: String = "PUBLIC") =
        PostDto(id = id, category = "WALL", body = "话题内容", featuredAt = featuredAt, visibility = visibility)

    @Test fun includesOnlyPublicPostsMarkedFeatured() {
        val posts = listOf(post("featured"), post("ordinary", featuredAt = null), post("members", visibility = "MEMBERS"),
            post("cohort", visibility = "COHORT"))
        assertEquals(listOf("featured"), communityFeaturedPosts(posts).map(PostDto::id))
    }

    @Test fun displaysTheFiveMostRecentlyFeaturedPosts() {
        val posts = (1..6).map { day -> post("$day", "2026-12-0${day}T10:00:00Z") }
        assertEquals(listOf("6", "5", "4", "3", "2"), communityFeaturedPosts(posts).map(PostDto::id))
    }

    @Test fun usesLargeBannerWithFirstAcceptedImage() {
        val media = parseCommunityPostMedia("![封面](https://newrain.top/cover.webp)\n![内页](https://newrain.top/page.webp)")
        assertEquals("https://newrain.top/cover.webp", featuredBannerCover(media))
    }

    @Test fun usesCompactBannerWithoutAnAcceptedImage() {
        val media = parseCommunityPostMedia("正文见[链接](https://newrain.top/page)")
        assertNull(featuredBannerCover(media))
    }
}
