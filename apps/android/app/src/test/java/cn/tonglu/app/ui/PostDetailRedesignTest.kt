package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 详情页改版的纯逻辑：顶栏标题何时接管、评论区两个分段如何映射。
 *
 * 这些值都参与「一进页面就闪标题」「最热选中态和实际列表不一致」这类观感问题，
 * 抽成纯函数钉住，防止以后顺手改阈值时无人发现。
 */
class PostDetailRedesignTest {
    @Test
    fun restingContentCountsAsNotScrolled() {
        // 列表带 top contentPadding，静止时 topBarScrollPx 是负的 contentPadding。
        assertEquals(0f, detailContentScrollPx(-240f, 240f), 0.01f)
    }

    @Test
    fun scrollProgressStartsFromContentPadding() {
        assertEquals(120f, detailContentScrollPx(-120f, 240f), 0.01f)
    }

    @Test
    fun pullingPastTheTopClampsToZero() {
        assertEquals(0f, detailContentScrollPx(-400f, 240f), 0.01f)
    }

    @Test
    fun titleOnlyAppearsAfterItLeavesTheBar() {
        assertFalse(detailTitleInTopBar(43.9f, 44f))
        assertTrue(detailTitleInTopBar(44f, 44f))
    }

    @Test
    fun firstItemLeavingTheViewportAlsoRevealsTitle() {
        val scrolled = detailContentScrollPx(Float.POSITIVE_INFINITY, 240f)
        assertTrue(detailTitleInTopBar(scrolled, 44f))
    }

    @Test
    fun legacyOldestValueShowsTheHotTab() {
        assertEquals("hot", detailCommentOrderTab("oldest"))
        assertEquals("hot", detailCommentOrderTab("hot"))
    }

    @Test
    fun latestStaysOnTheLatestTab() {
        assertEquals("latest", detailCommentOrderTab("latest"))
    }
}
