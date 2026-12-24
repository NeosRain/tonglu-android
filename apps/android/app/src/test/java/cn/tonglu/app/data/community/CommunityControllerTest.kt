package cn.tonglu.app.data.community

import cn.tonglu.app.data.AcceptAnswerResponse
import cn.tonglu.app.data.ClubPostRef
import cn.tonglu.app.data.CreateAppealRequest
import cn.tonglu.app.data.CreateCommentRequest
import cn.tonglu.app.data.CreatePostRequest
import cn.tonglu.app.data.CreateReportRequest
import cn.tonglu.app.data.FavoritePostDto
import cn.tonglu.app.data.FavoriteState
import cn.tonglu.app.data.LikeResponse
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.MyPostDto
import cn.tonglu.app.data.PostCommentDto
import cn.tonglu.app.data.PostCountDto
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.PostLikeState
import cn.tonglu.app.data.StaffPostResultDto
import cn.tonglu.app.data.UpdateCommentRequest
import cn.tonglu.app.data.UpdatePostRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityControllerTest {
    @Test fun `test 帖子拉取失败保留旧列表只记自己的错误`() = runTest {
        // 场景：已拉到两篇帖子，下一次拉取失败后保留列表，清掉加载标志并记录列表错误（vm-split-community）
        val fixture = Fixture(this)
        fixture.controller.refreshPostsAndAwait(null)
        fixture.remote.fetchPosts = { error("帖子请求失败") }
        fixture.controller.refreshPostsAndAwait(null)

        val state = fixture.controller.state.value
        assertEquals(listOf("p1", "p2"), state.posts.map { it.id })
        assertEquals("帖子请求失败", state.postsError)
        assertFalse(state.postsLoading)
        assertNull(state.myPostsError)
        assertNull(state.favoritesError)
    }

    @Test fun `test 换号后迟到的帖子列表不写入`() = runTest {
        // 场景：甲的帖子请求还未返回，切到乙后再收到响应，乙看不到甲的结果（vm-split-community）
        val fixture = Fixture(this)
        val response = CompletableDeferred<List<PostDto>>()
        fixture.remote.fetchPosts = { response.await() }
        fixture.controller.refreshPosts()
        runCurrent()
        assertTrue(fixture.controller.state.value.postsLoading)

        fixture.session = account("b")
        response.complete(listOf(PostDto("from-a", "talk", body = "甲的结果")))
        runCurrent()
        assertTrue(fixture.controller.state.value.posts.isEmpty())
    }

    @Test fun `test 详情返回后才加载评论`() = runTest {
        // 场景：打开帖子时详情请求挂起，评论要等详情返回后才拉取并显示（沿用拆分前的顺序，vm-split-community）
        val fixture = Fixture(this)
        val detail = CompletableDeferred<PostDetailDto>()
        fixture.remote.fetchDetail = { detail.await() }
        fixture.controller.openPost("p1")
        runCurrent()

        assertTrue(fixture.controller.state.value.postComments.isEmpty())
        assertNull(fixture.controller.state.value.activePost)

        detail.complete(PostDetailDto("p1", "talk", body = "帖子正文"))
        runCurrent()
        assertEquals("p1", fixture.controller.state.value.activePost?.id)
        assertEquals(listOf("c1"), fixture.controller.state.value.postComments.map { it.id })
    }

    @Test fun `test 关闭帖子后迟到的评论不写回`() = runTest {
        // 场景：已打开帖子且评论请求在途，关闭后等到响应，评论状态仍为空（vm-split-community）
        val fixture = Fixture(this)
        val response = CompletableDeferred<List<PostCommentDto>>()
        fixture.remote.fetchComments = { response.await() }
        fixture.controller.openPost("p1")
        runCurrent()
        assertTrue(fixture.controller.state.value.commentsLoading)

        fixture.controller.closePost()
        response.complete(listOf(PostCommentDto("late")))
        runCurrent()
        assertTrue(fixture.controller.state.value.postComments.isEmpty())
    }

    @Test fun `test 点赞后按服务端返回更新赞数`() = runTest {
        // 场景：初始未赞且有两赞，点赞收到已赞和六赞后按返回值显示（vm-split-community）
        val fixture = Fixture(this)
        fixture.controller.openPost("p1")
        runCurrent()
        assertEquals(2, fixture.controller.state.value.postLikeCount)

        fixture.controller.togglePostLike()
        runCurrent()
        assertTrue(fixture.controller.state.value.postLiked)
        assertEquals(6, fixture.controller.state.value.postLikeCount)
    }

    @Test fun `test 取消收藏后从我的收藏移除`() = runTest {
        // 场景：已收藏两篇帖子，服务端确认取消其中一篇后，我的收藏只保留另一篇（vm-split-community）
        val fixture = Fixture(this)
        fixture.controller.refreshFavorites()
        fixture.controller.openPost("p1")
        runCurrent()
        assertEquals(listOf("p1", "p2"), fixture.controller.state.value.favorites.map { it.id })
        assertTrue(fixture.controller.state.value.postFavorited)

        fixture.controller.togglePostFavorite()
        runCurrent()
        assertFalse(fixture.controller.state.value.postFavorited)
        assertEquals(listOf("p2"), fixture.controller.state.value.favorites.map { it.id })
    }

    @Test fun `test 回复成功后只加评论数不丢收藏数`() = runTest {
        // 场景：公开帖已有收藏和阅读等计数，可见回复发送成功而详情刷新在途时只加评论数（issue #005）
        val fixture = Fixture(this)
        fixture.remote.fetchDetail = {
            PostDetailDto(it, "talk", body = "帖子正文", _count = PostCountDto(2, 5, 7, 11))
        }
        fixture.controller.openPost("p1")
        runCurrent()
        val refreshed = CompletableDeferred<PostDetailDto>()
        fixture.remote.fetchDetail = { refreshed.await() }
        fixture.remote.sendComment = { PostCommentDto("reply", visible = true) }

        fixture.controller.createComment("p1", "回复正文", null) { assertNull(it) }
        runCurrent()

        assertEquals(PostCountDto(3, 5, 7, 11), fixture.controller.state.value.activePost?._count)
    }

    @Test fun `test 管理员隐藏帖子后社区列表和收藏都移除且详情评论清空`() = runTest {
        // 场景：管理员隐藏当前打开的帖子，从社区列表和收藏移除该帖并清掉详情评论（vm-split-community）
        val fixture = Fixture(this)
        fixture.controller.refreshPostsAndAwait(null)
        fixture.controller.refreshFavorites()
        fixture.controller.openPost("p1")
        runCurrent()
        assertEquals(listOf("p1", "p2"), fixture.controller.state.value.favorites.map { it.id })
        assertEquals(listOf("c1"), fixture.controller.state.value.postComments.map { it.id })

        fixture.controller.staffPostChanged(
            "a", "p1", visible = false,
            result = StaffPostResultDto("p1", "QUARANTINED", null, null, "2026-12-11"),
        )

        val state = fixture.controller.state.value
        assertEquals(listOf("p2"), state.posts.map { it.id })
        assertEquals(listOf("p2"), state.favorites.map { it.id })
        assertTrue(state.postComments.isEmpty())
        assertEquals("p1", state.staffRetainedPostId)
        assertEquals("QUARANTINED", state.activePost?.moderationState)
    }

    @Test fun `test 退出登录后社区状态全部清空`() = runTest {
        // 场景：账号已有列表、收藏、我的内容和详情，退出复位后清空，迟到的收藏也不会恢复（vm-split-community）
        val fixture = Fixture(this)
        fixture.controller.refreshPostsAndAwait(null)
        fixture.controller.loadMyPosts()
        fixture.controller.openPost("p1")
        val response = CompletableDeferred<List<FavoritePostDto>>()
        fixture.remote.fetchFavorites = { response.await() }
        fixture.controller.refreshFavorites()
        runCurrent()
        assertEquals("p1", fixture.controller.state.value.activePost?.id)
        assertEquals(listOf("mine"), fixture.controller.state.value.myPosts.map { it.id })
        assertTrue(fixture.controller.state.value.favoritesLoading)

        fixture.session = null
        fixture.controller.reset()
        response.complete(listOf(FavoritePostDto("p1", "talk")))
        runCurrent()
        assertEquals(CommunityUiState(), fixture.controller.state.value)
    }

    @Test fun `test 删除自己的帖子后各列表都不再显示`() = runTest {
        // 场景：帖子同时在动态、收藏和我的内容里，作者删除成功后三处都去掉，其他帖子保留（issue #129）
        val fixture = Fixture(this)
        fixture.controller.refreshPostsAndAwait(null)
        fixture.controller.refreshFavorites()
        fixture.controller.loadMyPosts()
        runCurrent()
        val deleted = mutableListOf<String>()
        fixture.remote.removePost = { deleted += it }
        val results = mutableListOf<Boolean>()
        fixture.controller.deletePost("p1") { results += it }
        fixture.controller.deletePost("mine") { results += it }
        runCurrent()

        val state = fixture.controller.state.value
        assertEquals(listOf("p1", "mine"), deleted)
        assertEquals(listOf(true, true), results)
        assertEquals(listOf("p2"), state.posts.map { it.id })
        assertEquals(listOf("p2"), state.favorites.map { it.id })
        assertTrue(state.myPosts.isEmpty())
    }

    @Test fun `test 删除失败时帖子保留`() = runTest {
        // 场景：删除请求失败，帖子仍在列表里，并告诉界面没有删除成功（issue #129）
        val fixture = Fixture(this)
        fixture.controller.refreshPostsAndAwait(null)
        fixture.remote.removePost = { error("网络中断") }
        val results = mutableListOf<Boolean>()
        fixture.controller.deletePost("p1") { results += it }
        runCurrent()
        assertEquals(listOf(false), results)
        assertEquals(listOf("p1", "p2"), fixture.controller.state.value.posts.map { it.id })
    }

    private class Fixture(scope: TestScope) {
        var session: LocalSession? = account("a")
        val remote = FakeRemote()
        val controller = CommunityController(
            remote = remote,
            session = { session },
            isPreview = { false },
            onFailure = { _, _ -> },
            onClearError = {},
            onNotice = { _, _ -> },
            onStaffChanged = {},
            onBackgroundError = { message, error -> throw AssertionError(message, error) },
            scope = scope.backgroundScope,
        )
    }

    private class FakeRemote : CommunityRemote {
        var fetchPosts: suspend () -> List<PostDto> = {
            listOf(PostDto("p1", "talk", body = "第一篇"), PostDto("p2", "talk", body = "第二篇"))
        }
        var fetchDetail: suspend (String) -> PostDetailDto = { PostDetailDto(it, "talk", body = "帖子正文") }
        var fetchComments: suspend () -> List<PostCommentDto> = { listOf(PostCommentDto("c1")) }
        var removePost: suspend (String) -> Unit = { unexpected() }
        var sendComment: () -> PostCommentDto = { unexpected() }
        var fetchFavorites: suspend () -> List<FavoritePostDto> = {
            listOf(FavoritePostDto("p1", "talk"), FavoritePostDto("p2", "talk"))
        }

        override suspend fun posts(category: String?) = fetchPosts()
        override suspend fun postDetail(sessionId: String?, postId: String, ref: ClubPostRef?) = fetchDetail(postId)
        override suspend fun postComments(sessionId: String?, postId: String, ref: ClubPostRef?, cursor: String?, order: String) =
            fetchComments()
        override suspend fun postInteractions(sessionId: String, postId: String, ref: ClubPostRef?) =
            PostInteractions(PostLikeState(false, 2), FavoriteState(true))
        override suspend fun setPostLiked(sessionId: String, postId: String, ref: ClubPostRef?, liked: Boolean) =
            if (liked) LikeResponse(true, 6) else unexpected()
        override suspend fun setPostFavorited(sessionId: String, postId: String, ref: ClubPostRef?, favorited: Boolean) =
            if (!favorited) FavoriteState(false, 3) else unexpected()
        override suspend fun myFavorites(sessionId: String) = fetchFavorites()
        override suspend fun commentLikes(sessionId: String, postId: String): List<String> = emptyList()
        override suspend fun myPosts(sessionId: String) = listOf(MyPostDto("mine", "talk", body = "我的帖子"))
        override suspend fun deleteComment(sessionId: String, postId: String, commentId: String): Unit = unexpected()
        override suspend fun reportComment(sessionId: String, postId: String, commentId: String, request: CreateReportRequest): Unit = unexpected()
        override suspend fun setAnswer(sessionId: String, postId: String, commentId: String?): AcceptAnswerResponse = unexpected()
        override suspend fun setCommentLiked(sessionId: String, postId: String, commentId: String, liked: Boolean): LikeResponse = unexpected()
        override suspend fun deletePost(sessionId: String, postId: String) = removePost(postId)
        override suspend fun updatePost(sessionId: String, postId: String, request: UpdatePostRequest): PostDetailDto = unexpected()
        override suspend fun updateComment(sessionId: String, postId: String, commentId: String, request: UpdateCommentRequest): PostCommentDto = unexpected()
        override suspend fun createComment(sessionId: String, postId: String, ref: ClubPostRef?, request: CreateCommentRequest) = sendComment()
        override suspend fun createPost(sessionId: String, request: CreatePostRequest): PostDto = unexpected()
        override suspend fun reportPost(sessionId: String, postId: String, clubId: String?, request: CreateReportRequest): Unit = unexpected()
        override suspend fun submitAppeal(sessionId: String, postId: String, request: CreateAppealRequest): Unit = unexpected()
        override suspend fun recordRead(sessionId: String, postId: String, request: RecordPostReadRequest): PostReadDto = unexpected()

        private fun unexpected(): Nothing = error("此场景不应发起该请求")
    }

    private companion object {
        fun account(id: String) = LocalSession(token = "test-token", username = id, displayName = id, sessionId = id)
    }
}
