package cn.tonglu.app.ui

import org.junit.Assert.*
import org.junit.Test

class ScoreImportProgressTest {
    private val progress = ScoreImportProgress()

    /** 每一页给不同的内容。 */
    private fun ScoreImportProgress.received(request: ScoreImportProgress.Request) =
        received(request, listOf("第${request.page}页的成绩"))

    @Test
    fun `登录后已经在成绩页就不重新加载`() {
        // 场景：登录后已经在成绩页就不重新加载（issue #175）
        assertFalse(progress.shouldJump("/jwapp/sys/cjcx/*default/index.do"))
    }

    @Test
    fun `登录后落在教务首页会跳一次成绩页`() {
        // 场景：登录后落在教务首页会跳一次成绩页（issue #175）
        assertTrue(progress.shouldJump("/jwapp/sys/homeapp/home/index.html"))
        assertFalse(progress.shouldJump("/jwapp/sys/homeapp/home/index.html"))
    }

    @Test
    fun `共64条每页10条会依次读完7页`() {
        // 场景：共64条每页10条会依次读完7页（issue #175）
        progress.firstPage(64, 10)
        progress.templateReady()
        for (page in listOf(2, 3, 4, 5, 6, 7)) {
            val request = progress.next()!!
            assertEquals(page, request.page)
            assertNull(progress.next())
            progress.received(request)
        }
        assertNull(progress.next())
        assertTrue(progress.takeAutoSave())
    }

    @Test
    fun `某一页全是重复记录也算读到并继续下一页`() {
        // 场景：某一页全是重复记录也算读到并继续下一页（issue #175）
        progress.firstPage(30, 10)
        progress.templateReady()
        progress.received(progress.next()!!)
        assertEquals(3, progress.next()?.page)
    }

    @Test
    fun `查询信息还没准备好时先等着不算失败`() {
        // 场景：查询信息还没准备好时先等着不算失败（issue #175）
        progress.firstPage(20, 10)
        repeat(3) {
            assertNull(progress.next())
            progress.templateReady()
            progress.templateLost(progress.next()!!)
        }
        progress.templateReady()
        progress.failed(progress.next()!!)
        assertEquals(2, progress.next()?.page)
    }

    @Test
    fun `读到一半页面重新加载会从缺的那页接着读`() {
        // 场景：读到一半页面重新加载会从缺的那页接着读（issue #175）
        progress.firstPage(30, 10)
        progress.templateReady()
        progress.received(progress.next()!!)
        progress.next()
        progress.reload()
        progress.firstPage(30, 10)
        assertNull(progress.next())
        progress.templateReady()
        assertEquals(3, progress.next()?.page)
    }

    @Test
    fun `一页失败两次后说明缺哪页并能继续`() {
        // 场景：一页失败两次后说明缺哪页并能继续（issue #175）
        progress.firstPage(30, 10)
        progress.templateReady()
        repeat(2) { progress.failed(progress.next()!!) }
        assertNull(progress.next())
        assertEquals(listOf(2, 3), progress.missing)
        assertFalse(progress.takeAutoSave())
        progress.resume()
        assertEquals(2, progress.next()?.page)
    }

    @Test
    fun `全部读完只自动保存一次`() {
        // 场景：全部读完只自动保存一次（issue #175）
        progress.firstPage(6, 10)
        assertTrue(progress.takeAutoSave())
        progress.firstPage(6, 10)
        assertFalse(progress.takeAutoSave())
    }

    @Test
    fun `教务没报总数时不自动保存`() {
        // 场景：教务没报总数时不自动保存（issue #175）
        progress.firstPage(-1, 10)
        assertFalse(progress.reading)
        assertFalse(progress.takeAutoSave())
    }

    @Test
    fun `示例数据不自动保存`() {
        // 场景：示例数据不自动保存（issue #175）
        progress.firstPage(6, 10, demo = true)
        assertFalse(progress.takeAutoSave())
    }

    @Test
    fun `页面重载后迟到的旧响应不能完成新请求`() {
        // 场景：页面重载后迟到的旧响应不能完成新请求（issue #175）
        progress.firstPage(20, 10)
        progress.templateReady()
        val stale = progress.next()!!
        progress.reload()
        progress.templateReady()
        progress.firstPage(20, 10)
        val current = progress.next()!!
        progress.received(stale)
        assertFalse(progress.takeAutoSave())
        progress.received(current)
        assertTrue(progress.takeAutoSave())
    }

    @Test
    fun `页面重载后模板先出现仍等第 1 页到达再续读`() {
        // 场景：读到一半页面重载，新页面的查询模板先出现也不抢先请求，等第 1 页到达后再接着读缺页（issue #175）
        progress.firstPage(30, 10)
        progress.templateReady()
        progress.received(progress.next()!!)
        progress.reload()
        progress.templateReady()
        assertNull(progress.next())
        progress.firstPage(30, 10)
        assertEquals(3, progress.next()?.page)
    }

    @Test
    fun `教务回了成功但没有成绩不算读到`() {
        // 场景：登录过期，教务用成功状态返回一个登录页，这一页算失败，不能把残缺成绩当成读完（issue #175）
        progress.firstPage(20, 10)
        progress.templateReady()
        repeat(2) { progress.received(progress.next()!!, emptyList()) }
        assertFalse(progress.takeAutoSave())
        assertEquals(listOf(2), progress.missing)
    }

    @Test
    fun `教务每次都给第一页时不算读到`() {
        // 场景：教务没理会页码，第 2 页回来的还是第 1 页的内容，不能算读完（issue #175）
        progress.firstPage(20, 10, content = listOf("高数 90"))
        progress.templateReady()
        repeat(2) { progress.received(progress.next()!!, listOf("高数 90")) }
        assertFalse(progress.takeAutoSave())
        assertEquals(listOf(2), progress.missing)
    }

    @Test
    fun `教务一直没回应时停下来让用户决定`() {
        // 场景：读到第 2 页时页面没了，停止等待并列出缺的页（issue #175）
        progress.firstPage(30, 10)
        progress.templateReady()
        progress.next()
        progress.stalled()
        assertFalse(progress.reading)
        assertEquals(listOf(2, 3), progress.missing)
        assertFalse(progress.takeAutoSave())
    }
}
