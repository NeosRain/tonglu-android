package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Test

class CommunityPostMediaTest {
    @Test fun `按站内域名读取内联图 引用图 HTML 图和裸链接`() {
        val body = """
            正文第一行
            ![一](https://dl.useall.top/media/first)
            ![二][photo]
            <img src="https://useall.top/media/third">
            https://dl.useall.top/four.png?size=large

            [photo]: https://newrain.top/second.webp
        """.trimIndent()

        val media = parseCommunityPostMedia(body)
        assertEquals(listOf(
            "https://dl.useall.top/media/first",
            "https://newrain.top/second.webp",
            "https://useall.top/media/third",
            "https://dl.useall.top/four.png?size=large",
        ), media.images)
        assertEquals("正文第一行", media.markdown.lineSequence().first())
    }

    @Test fun `忽略站外图 伪装域名 普通链接与代码示例`() {
        val body = """
            ![外部](https://example.org/photo.jpg)
            ![域名后缀](https://dl.useall.top.example.org/photo.png)
            ![用户信息](https://example.org@dl.useall.top/photo.png)
            https://dl.useall.top/doc
            <!-- ![注释](https://dl.useall.top/hidden.png) -->
            `https://dl.useall.top/code.png`
        """.trimIndent()

        val media = parseCommunityPostMedia(body)
        assertEquals(emptyList<String>(), media.images)
        assertEquals(body.replace("![", "[").replace("[注释]", "![注释]"), media.markdown)
    }

    @Test fun `普通链接指向图床图片时不算图片`() {
        val body = "[看图](https://dl.useall.top/photo.png)"

        val media = parseCommunityPostMedia(body)
        assertEquals(emptyList<String>(), media.images)
        assertEquals(body, media.markdown)
    }

    @Test fun `同一张图只显示一次并保留首次出现顺序`() {
        val first = "https://dl.useall.top/first.png"
        val second = "https://dl.useall.top/second.png"
        val media = parseCommunityPostMedia("$first ![二]($second) ![一]($first)")
        assertEquals(listOf(first, second), media.images)
    }

    @Test fun `只显示前九张 并统计超出的唯一图片数`() {
        val urls = (1..11).map { "https://dl.useall.top/$it.png" }
        val media = parseCommunityPostMedia((urls + urls.first()).joinToString("\n"))
        assertEquals(urls.take(9), media.images)
        assertEquals(2, media.extraImages)
    }

    @Test fun `广场帖允许站外 https 图片并从正文移除语法`() {
        val media = parsePostMedia("正文\n![外部](https://example.org/photo.jpg)")
        assertEquals(listOf("https://example.org/photo.jpg"), media.images)
        assertEquals("正文", media.markdown)
    }

    @Test fun `广场帖裸链接仍要求图片后缀`() {
        val media = parsePostMedia("https://example.org/not-an-image")
        assertEquals(emptyList<String>(), media.images)
        assertEquals("https://example.org/not-an-image", media.markdown)
    }
}
