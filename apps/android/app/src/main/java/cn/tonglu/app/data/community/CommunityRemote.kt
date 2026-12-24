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
import cn.tonglu.app.data.MyPostDto
import cn.tonglu.app.data.PostCommentDto
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.PostLikeState
import cn.tonglu.app.data.UpdateCommentRequest
import cn.tonglu.app.data.UpdatePostRequest

data class PostInteractions(val like: PostLikeState, val favorite: FavoriteState)

/** 社区请求使用会话 ID，由适配层取得令牌并选择公共帖或社团帖路由。 */
interface CommunityRemote {
    suspend fun posts(category: String?): List<PostDto>
    suspend fun postDetail(sessionId: String?, postId: String, ref: ClubPostRef?): PostDetailDto
    suspend fun postComments(sessionId: String?, postId: String, ref: ClubPostRef?, cursor: String?, order: String): List<PostCommentDto>
    suspend fun postInteractions(sessionId: String, postId: String, ref: ClubPostRef?): PostInteractions
    suspend fun setPostLiked(sessionId: String, postId: String, ref: ClubPostRef?, liked: Boolean): LikeResponse
    suspend fun setPostFavorited(sessionId: String, postId: String, ref: ClubPostRef?, favorited: Boolean): FavoriteState
    suspend fun myFavorites(sessionId: String): List<FavoritePostDto>
    suspend fun commentLikes(sessionId: String, postId: String): List<String>
    suspend fun deleteComment(sessionId: String, postId: String, commentId: String)
    suspend fun reportComment(sessionId: String, postId: String, commentId: String, request: CreateReportRequest)
    suspend fun setAnswer(sessionId: String, postId: String, commentId: String?): AcceptAnswerResponse
    suspend fun setCommentLiked(sessionId: String, postId: String, commentId: String, liked: Boolean): LikeResponse
    suspend fun deletePost(sessionId: String, postId: String)
    suspend fun updatePost(sessionId: String, postId: String, request: UpdatePostRequest): PostDetailDto
    suspend fun updateComment(sessionId: String, postId: String, commentId: String, request: UpdateCommentRequest): PostCommentDto
    suspend fun createComment(sessionId: String, postId: String, ref: ClubPostRef?, request: CreateCommentRequest): PostCommentDto
    suspend fun createPost(sessionId: String, request: CreatePostRequest): PostDto
    suspend fun reportPost(sessionId: String, postId: String, clubId: String?, request: CreateReportRequest)
    suspend fun myPosts(sessionId: String): List<MyPostDto>
    suspend fun submitAppeal(sessionId: String, postId: String, request: CreateAppealRequest)
    suspend fun recordRead(sessionId: String, postId: String, request: RecordPostReadRequest): PostReadDto
}
