package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.CommunityHomeBannerDto
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBannerFilterTest {
    private fun ad(subtitle: String? = "", imageUrl: String? = "https://example.com/ad.png") =
        CommunityHomeBannerDto("ad", "广告位招租", subtitle, imageUrl, "mailto:ad@example.com")

    @Test
    fun `没配置广告时不出广告页`() {
        // 场景：后台没配置广告，服务端下发空图片空副标题的占位广告，横幅过滤掉该页（issue #136）
        assertEquals(emptyList<CommunityHomeBannerDto>(),
            visibleCommunityBanners(listOf(ad(subtitle = "", imageUrl = ""))))
    }

    @Test
    fun `配置了图片的广告照常显示`() {
        // 场景：后台给广告位配了图片，横幅保留该页（issue #136）
        val configured = ad(imageUrl = "https://example.com/banner.webp")
        assertEquals(listOf(configured), visibleCommunityBanners(listOf(configured)))
    }
}
