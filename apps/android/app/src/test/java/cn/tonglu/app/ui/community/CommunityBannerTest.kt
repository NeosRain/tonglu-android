package cn.tonglu.app.ui.community

import cn.tonglu.app.data.PostDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommunityBannerTest {
    @Test fun 仅头条空搜索时横幅上移到搜索下方() {
        // 场景：社区默认打开头条，顶部轮播在搜索下方，切换频道或搜索后不占位（用户需求 banner-up）
        assertEquals(true, showBannerBelowSearch(CommunityHomeTab.Recommended, "", 800))
        assertEquals(false, showBannerBelowSearch(CommunityHomeTab.Following, "", 800))
        assertEquals(false, showBannerBelowSearch(CommunityHomeTab.Hot, "", 800))
        assertEquals(false, showBannerBelowSearch(CommunityHomeTab.Circles, "", 800))
        assertEquals(false, showBannerBelowSearch(CommunityHomeTab.Recommended, "社团", 800))
    }

    @Test fun 横屏窄窗口保留列表内横幅() {
        // 场景：分屏高度不足，轮播不固定在顶部以免挤掉帖子（用户需求 banner-up）
        assertEquals(false, showBannerBelowSearch(CommunityHomeTab.Recommended, "", 360))
    }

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
