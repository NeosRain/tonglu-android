package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.*
import org.junit.Test

class HomePullFrameTest {
    private fun frame(offset: Float) = homePullFrame(offset, 52f, 156f, 84f)

    @Test
    fun `短拉时只有一言区露出首页不整体下沉`() {
        // 场景：尚未到刷新线，下拉只展开一言，刷题室不可见（issue #067）
        val short = frame(32f)
        assertEquals(0f, short.paperPx)
        assertEquals(0f, short.previewAlpha)
        assertEquals(32f, short.contentTopPx)
        assertEquals(-52f, short.quoteTopPx)
    }

    @Test
    fun `过刷新线后一言和课表之间距离不变`() {
        // 场景：从刷新线继续拉过二楼线，出处始终贴在横条上方（issue #067/#069）
        for (offset in listOf(53f, 104f, 156f, 205f)) {
            val f = frame(offset)
            assertEquals(52f, f.contentTopPx)
            assertEquals(0f, f.contentTopPx - (f.quoteTopPx + 84f))
        }
    }

    @Test
    fun `过刷新线后一言不淡出`() {
        // 场景：预览逐渐显现直到完全展开，一言仍然可见（issue #069）
        assertEquals(.5f, frame(104f).previewAlpha)
        assertEquals(1f, frame(156f).previewAlpha)
        for (offset in listOf(52f, 104f, 156f, 180f)) assertEquals(1f, frame(offset).quoteAlpha)
    }

    @Test
    fun `纸的总位移随手指单调增加`() {
        // 场景：每次多拉 10px，跨两条线都不倒退或跳变（issue #069）
        var previous = 0f
        for (offset in 0..310 step 10) {
            val f = frame(offset.toFloat())
            val total = f.paperPx + f.contentTopPx
            assertTrue("offset=$offset", total - previous in 0f..30f)
            previous = total
        }
        val end = frame(312f)
        assertTrue(end.paperPx + end.contentTopPx - previous in 0f..6f)
        assertEquals(312f, frame(156f).paperPx)
    }
}
