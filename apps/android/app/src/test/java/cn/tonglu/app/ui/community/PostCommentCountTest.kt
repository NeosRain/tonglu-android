package cn.tonglu.app.ui.community

import cn.tonglu.app.data.PostCountDto
import cn.tonglu.app.data.PostDto
import org.junit.Assert.assertEquals
import org.junit.Test

class PostCommentCountTest {
    private fun post(comments: Int) = PostDto("p1", "WALL", body = "正文", _count = PostCountDto(comments = comments))

    @Test
    fun `发评论后列表评论数加一`() {
        // 场景：头条打开评论 1 的帖子发一条评论，返回列表显示评论 2（issue #135）
        val counts = PostCommentCounts()
        assertEquals(1, counts.of(post(1)))
        counts.sync("p1", 2)
        assertEquals(2, counts.of(post(1)))
    }

    @Test
    fun `删评论后列表评论数减一`() {
        // 场景：帖子详情删除一条评论，返回列表显示评论数减一（issue #135）
        val counts = PostCommentCounts()
        counts.sync("p1", 1)
        assertEquals(1, counts.of(post(2)))
    }

    @Test
    fun `刷新后以服务端为准`() {
        // 场景：列表重新拉取后，帖子的评论数以服务端返回为准（issue #135）
        val counts = PostCommentCounts()
        counts.sync("p1", 2)
        assertEquals(5, counts.of(counts.refreshed(listOf(post(5))).single()))
    }
}
