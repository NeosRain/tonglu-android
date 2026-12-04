package cn.tonglu.app.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帖子分享 / 深链规则（[PostShareLinks]）。
 *
 * 这些规则和网页版 `apps/web/utils/appLinks.ts` 是同一套契约：
 * 分享出去的链接必须能被 App 自己解析回来，解析规则又必须够严 ——
 * 否则 `%2F` 这类编码值会在解码后拼出别的 path。
 */
class PostShareLinksTest {

    private val id = "clx1234567"

    // ------------------------- 分享文案 -------------------------

    @Test
    fun `有标题时用标题，第二行是帖子链接`() {
        assertEquals(
            "【瓶盖校区】期末复习资料\nhttps://www.newrain.top/post/clx1234567",
            PostShareLinks.buildPostShareText("期末复习资料", "正文不参与", id),
        )
    }

    @Test
    fun `标题为空时用正文前 30 字`() {
        val body = "一".repeat(40)
        assertEquals(
            "【瓶盖校区】${"一".repeat(30)}\nhttps://www.newrain.top/post/clx1234567",
            PostShareLinks.buildPostShareText(null, body, id),
        )
    }

    @Test
    fun `标题只有空白也算空，仍然回退到正文`() {
        assertEquals(
            "【瓶盖校区】正文标题\nhttps://www.newrain.top/post/clx1234567",
            PostShareLinks.buildPostShareText("  \n ", "正文标题", id),
        )
    }

    @Test
    fun `标题超长不截断`() {
        val title = "长".repeat(100)
        val text = PostShareLinks.buildPostShareText(title, "正文", id)
        assertTrue(text.startsWith("【瓶盖校区】$title\n"))
        assertTrue(text.endsWith("https://www.newrain.top/post/clx1234567"))
    }

    @Test
    fun `标题里的换行不会破坏格式`() {
        val text = PostShareLinks.buildPostShareText("第一行\n第二行", null, id)
        assertEquals("【瓶盖校区】第一行 第二行\nhttps://www.newrain.top/post/clx1234567", text)
        // 只允许链接前那一个换行
        assertEquals(1, text.count { it == '\n' })
    }

    @Test
    fun `正文回退时也会去掉换行再取前 30 字`() {
        val body = "开头\n" + "二".repeat(40)
        val expected = "开头 " + "二".repeat(27)
        assertEquals(
            "【瓶盖校区】$expected\nhttps://www.newrain.top/post/clx1234567",
            PostShareLinks.buildPostShareText("", body, id),
        )
    }

    @Test
    fun `正文也没有时只有标题前缀和链接`() {
        assertEquals(
            "【瓶盖校区】\nhttps://www.newrain.top/post/clx1234567",
            PostShareLinks.buildPostShareText(null, null, id),
        )
    }

    @Test
    fun `网页地址固定是正式站`() {
        assertEquals("https://www.newrain.top/post/clx1234567", PostShareLinks.postWebUrl(id))
    }

    // ------------------------- 深链解析 -------------------------

    @Test
    fun `合法 https 链接`() {
        assertEquals(id, PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567"))
    }

    @Test
    fun `https 可带 query、hash 和末尾斜杠`() {
        assertEquals(id, PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567?from=wechat"))
        assertEquals(id, PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567#reply"))
        assertEquals(id, PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567/"))
        assertEquals(
            id,
            PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567/?a=1#b"),
        )
    }

    @Test
    fun `taimilin scheme`() {
        assertEquals(id, PostShareLinks.parsePostId("taimilin://post/clx1234567"))
        assertEquals(id, PostShareLinks.parsePostId("taimilin://post/clx1234567?x=1"))
        assertEquals(id, PostShareLinks.parsePostId("taimilin://post/clx1234567/"))
    }

    @Test
    fun `前后空白会被忽略`() {
        assertEquals(id, PostShareLinks.parsePostId("  https://www.newrain.top/post/clx1234567  "))
    }

    @Test
    fun `http 拒绝`() {
        assertNull(PostShareLinks.parsePostId("http://www.newrain.top/post/clx1234567"))
    }

    @Test
    fun `其它 host 拒绝`() {
        assertNull(PostShareLinks.parsePostId("https://newrain.top/post/clx1234567"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top.evil.com/post/clx1234567"))
        assertNull(PostShareLinks.parsePostId("https://evil.com/?u=https://www.newrain.top/post/clx1234567"))
    }

    @Test
    fun `其它 path 拒绝`() {
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/posts/clx1234567"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567/extra"))
    }

    @Test
    fun `taimilin 的 host 必须是 post`() {
        assertNull(PostShareLinks.parsePostId("taimilin://user/clx1234567"))
        assertNull(PostShareLinks.parsePostId("taimilin://post"))
        assertNull(PostShareLinks.parsePostId("taimilin:post/clx1234567"))
    }

    @Test
    fun `非法 id 拒绝`() {
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/short"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/${"a".repeat(65)}"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx 1234567"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx.1234567"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx/1234567"))
    }

    @Test
    fun `编码绕过拒绝，不做二次解码`() {
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567%2Fextra"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/clx1234567%2fextra"))
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post%2Fclx1234567"))
        // %63 = 'c'，解码后是一个合法 id；这里必须仍按非法处理
        assertNull(PostShareLinks.parsePostId("https://www.newrain.top/post/%63lx1234567"))
        assertNull(PostShareLinks.parsePostId("taimilin://post/clx1234567%2F..%2Fadmin"))
    }

    @Test
    fun `空值和非 URL 拒绝`() {
        assertNull(PostShareLinks.parsePostId(null))
        assertNull(PostShareLinks.parsePostId(""))
        assertNull(PostShareLinks.parsePostId("   "))
        assertNull(PostShareLinks.parsePostId("not a url"))
        assertNull(PostShareLinks.parsePostId("www.newrain.top/post/clx1234567"))
    }
}
