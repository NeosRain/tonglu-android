package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.relativeIsoTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class ProfileHistoryTextTest {
    @Test
    fun `first post image takes precedence over later images and the avatar`() {
        val thumbnail = profileHistoryThumbnail(
            "![首图](https://example.com/first.png) ![次图](https://example.com/second.png)",
            "https://example.com/avatar.png", "小林",
        )
        assertEquals("https://example.com/first.png", thumbnail.url)
    }

    @Test
    fun `avatar is used when the post has no image`() {
        assertEquals("https://example.com/avatar.png",
            profileHistoryThumbnail("没有图片", "https://example.com/avatar.png", "小林").url)
    }

    @Test
    fun `missing images use the authors first Unicode character`() {
        assertEquals(ProfileHistoryThumbnail(null, "🌲"), profileHistoryThumbnail("没有图片", null, " 🌲小林"))
    }

    @Test
    fun `only a blank title falls back to the author name`() {
        assertEquals("校园活动", profileHistoryTitle("校园活动", "小林"))
        assertEquals("小林的动态", profileHistoryTitle(" ", "小林"))
        assertEquals("小林的动态", profileHistoryTitle(null, "小林"))
    }

    @Test
    fun `summary drops images and keeps visible link labels on one line`() {
        val markdown = """
            ![海报](https://example.com/a(b).png)
            **周五见** [活动详情](https://example.com/event(a)) ![地图][pic] [路线][map]

            [pic]: https://example.com/map.png
            [map]: https://example.com/maps
        """.trimIndent()
        assertEquals("周五见 活动详情 路线", profileHistorySummary(markdown))
    }

    @Test
    fun `preview keeps the first five records in server order`() {
        val records = (7 downTo 1).toList()
        assertEquals(listOf(7, 6, 5, 4, 3), profileHistoryPreview(records))
        assertEquals(listOf(7, 6), profileHistoryPreview(records.take(2)))
    }

    @Test
    fun `compact history time uses relative labels and a short date`() {
        val now = Instant.parse("2026-12-05T12:00:00Z").toEpochMilli()
        val zone = TimeZone.getTimeZone("UTC")
        fun label(time: String?) = relativeIsoTime(time, compactDate = true, now = now, timeZone = zone)

        assertEquals("刚刚", label("2026-12-05T11:59:01.000Z"))
        assertEquals("1 分钟前", label("2026-12-05T11:59:00Z"))
        assertEquals("1 小时前", label("2026-12-05T11:00:00Z"))
        assertEquals("昨天", label("2026-12-04T11:00:00Z"))
        assertEquals("12-3", label("2026-12-03T20:00:00Z"))
        assertEquals("", label(null))
    }

    @Test
    fun `post detail default keeps the existing date labels`() {
        val now = Instant.parse("2026-12-05T12:00:00Z").toEpochMilli()
        val zone = TimeZone.getTimeZone("UTC")
        assertEquals("1 天前", relativeIsoTime("2026-12-04T11:00:00Z", now = now, timeZone = zone))
        assertEquals("2026-11-27", relativeIsoTime("2026-11-27T12:00:00Z", now = now, timeZone = zone))
    }
}
