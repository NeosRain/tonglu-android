package cn.tonglu.app.data.community

import cn.tonglu.app.data.ClubPostRef
import cn.tonglu.app.data.CreateAppealRequest
import cn.tonglu.app.data.CreateCommentRequest
import cn.tonglu.app.data.CreatePostRequest
import cn.tonglu.app.data.CreateReportRequest
import cn.tonglu.app.data.FavoritePostDto
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.MyPostDto
import cn.tonglu.app.data.PostCommentDto
import cn.tonglu.app.data.PostCountDto
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.SessionExpiredException
import cn.tonglu.app.data.StaffPostResultDto
import cn.tonglu.app.data.UpdateCommentRequest
import cn.tonglu.app.data.UpdatePostRequest
import cn.tonglu.app.data.replyRejectionMessage
import cn.tonglu.app.data.toFriendlyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class CommunityUiState(
    val posts: List<PostDto> = emptyList(),
    val postsLoading: Boolean = false,
    /**
     * 帖子列表**自己**的失败文案。
     *
     * 🔴 为什么不共用 `error`：`error` 是全 App 一根管子，任何并发请求成功都会把它清回 null
     * （clubs / myPosts / 学习流……）。于是「帖子拉取失败」会被后成功的请求**静默抹掉**，
     * 社区列表只剩「这里还没有内容」—— 明明是失败，界面却说没人发帖，
     * 用户拿这句去搜也搜不到真因（2026-10-09 在 MuMu 上真实撞到过一次假空态）。
     */
    val postsError: String? = null,
    /** 「我的内容」：含被隔离 / 被拒绝的（只有作者本人能看到这些） */
    val myPosts: List<MyPostDto> = emptyList(),
    val myPostsLoading: Boolean = false,
    /**
     * 「我的内容」**自己**的失败文案（与 [postsError] 同一个理由，见上面的长注释）。
     *
     * 🔴 单独一根管子的原因还是一样：共用的 `error` 会被任何并发成功的请求清回 null，
     * 于是「我的内容拉取失败」会被抹成「还没有发布过内容」—— 这句话对用户是**误导**：
     * 他明明发过，只是这次没拉到。他会去重发、去问客服「我发的东西没了」。
     */
    val myPostsError: String? = null,
    /** 当前打开的帖子（null = 没打开）；详情和评论分开装，评论先回来也能直接显示。 */
    val activePostId: String? = null,
    val activePost: PostDetailDto? = null,
    /**
     * 当前打开帖子的**来源上下文**；null = 社区列表公共帖（公共路由）。
     * C2 社团帖走 clubs/{clubId}/posts 系路由（C0 契约 §3.2）—— 详情、评论、点赞收藏
     * 全部按这个 ref 分流；UI 层（PostDetailScreen）也读它来隐藏社团帖暂不支持的动作
     * （举报/评论点赞/编辑删除：C1 服务端没有这些社团路由，按钮不显示而不是点了 404）。
     */
    val activePostClubRef: ClubPostRef? = null,
    val postComments: List<PostCommentDto> = emptyList(),
    val likedComments: Set<String> = emptySet(),
    val commentsHasMore: Boolean = false,
    val commentsLoading: Boolean = false,
    val commentOrder: String = "oldest",
    val postLoading: Boolean = false,
    /** 帖子级点赞（2026-10-13 全链路）：本人是否已赞 + 当前总数。未登录时 liked 恒 false。 */
    val postLiked: Boolean = false,
    val postLikeCount: Int = 0,
    /** 帖子收藏：本人是否已收藏。 */
    val postFavorited: Boolean = false,
    /** 「我的收藏」（我的页入口）：按收藏时间倒序，服务端已过滤不可见帖子。 */
    val favorites: List<FavoritePostDto> = emptyList(),
    val favoritesLoading: Boolean = false,
    /** 「我的收藏」自己的失败文案（不共用 error，理由同 myPostsError）。 */
    val favoritesError: String? = null,
    val staffRetainedPostId: String? = null,
)

/** 社区帖子、评论及本人互动状态。 */
class CommunityController(
    private val remote: CommunityRemote,
    private val session: () -> LocalSession?,
    private val isPreview: () -> Boolean,
    private val onFailure: (Throwable, String?) -> Unit,
    private val onClearError: () -> Unit,
    private val onNotice: (message: String?, clearError: Boolean) -> Unit,
    private val onStaffChanged: () -> Unit,
    private val onBackgroundError: (String, Throwable) -> Unit,
    scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(CommunityUiState())
    val state: StateFlow<CommunityUiState> = mutableState.asStateFlow()
    private val parentContext = scope.coroutineContext
    private var requests = newRequestScope()
    private var postsJob: Job? = null
    private var commentsJob: Job? = null
    private var staffRevision = 0

    private fun newRequestScope() = CoroutineScope(parentContext + SupervisorJob(parentContext[Job]))

    fun reset() {
        requests.coroutineContext[Job]?.cancel()
        requests = newRequestScope()
        postsJob = null
        commentsJob = null
        staffRevision = 0
        mutableState.value = CommunityUiState()
    }

    fun refreshPosts(category: String? = null) {
        startPostsRefresh(category)
    }

    internal suspend fun refreshPostsAndAwait(category: String?) {
        startPostsRefresh(category).join()
    }

    private fun startPostsRefresh(category: String?): Job {
        val sessionId = session()?.sessionId
        postsJob?.cancel()
        onClearError()
        mutableState.update { it.copy(postsLoading = true, postsError = null) }
        return requests.launch {
            runCatching { remote.posts(category) }
                .onSuccess { items ->
                    if (session()?.sessionId != sessionId) return@onSuccess
                    mutableState.update { it.copy(posts = items, postsError = null, postsLoading = false) }
                    onClearError()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (session()?.sessionId != sessionId) return@onFailure
                    mutableState.update { it.copy(postsLoading = false, postsError = error.toFriendlyMessage()) }
                    onFailure(error, sessionId)
                }
        }.also { postsJob = it }
    }

    // ---- 帖子详情 / 楼层回复 ----

    /** 公共帖可匿名打开；社团帖使用会话和社团路由。 */
    fun openPost(postId: String) = openPost(postId, null, session()?.sessionId)

    fun openClubPost(clubId: String, channelId: String?, postId: String) {
        val sessionId = session()?.sessionId ?: return
        openPost(postId, ClubPostRef(clubId, channelId), sessionId)
    }

    private fun openPost(postId: String, ref: ClubPostRef?, sessionId: String?) {
        onClearError()
        mutableState.update {
            it.copy(
                activePostId = postId, activePost = null, activePostClubRef = ref,
                staffRetainedPostId = if (ref == null) null else it.staffRetainedPostId,
                postComments = emptyList(), likedComments = emptySet(), commentsHasMore = false,
                commentOrder = "oldest", postLoading = true, postLiked = false, postLikeCount = 0,
                postFavorited = false,
            )
        }
        requests.launch {
            runCatching { remote.postDetail(sessionId, postId, ref) }
                .onSuccess { post -> mutableState.update {
                    // 点赞数人人可见；是否已赞只有登录才知道。
                    if (it.activePostId != postId) it else it.copy(activePost = post, postLoading = false, postLikeCount = post._count?.likes ?: 0)
                } }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    mutableState.update { if (it.activePostId != postId) it else it.copy(postLoading = false) }
                    onFailure(error, sessionId)
                }
            refreshComments(postId)
            refreshPostInteractionState(postId)
        }
    }

    /** 登录后读取本人互动状态；加载失败不弹全局错误。 */
    private fun refreshPostInteractionState(postId: String) {
        val sessionId = session()?.sessionId ?: return
        val ref = mutableState.value.activePostClubRef
        requests.launch {
            runCatching { remote.postInteractions(sessionId, postId, ref) }
                .onSuccess { (like, favorite) -> mutableState.update {
                    if (it.activePostId != postId) it else it.copy(postLiked = like.liked, postLikeCount = like.count, postFavorited = favorite.favorited)
                } }
                .onFailure { backgroundFailure("帖子互动状态读取失败", it) }
        }
    }

    /** 点/取消赞当前打开的帖子。未登录时不动作（UI 层已门控，这里兜底）。 */
    fun togglePostLike() {
        val session = session() ?: return
        val id = mutableState.value.activePostId ?: return
        requests.launch {
            try {
                val current = mutableState.value
                val result = remote.setPostLiked(session.sessionId, id, current.activePostClubRef, !current.postLiked)
                mutableState.update { old -> if (old.activePostId != id) old else old.copy(postLiked = result.liked, postLikeCount = result.count) }
            } catch (e: Exception) { if (e is CancellationException) throw e; onFailure(e, session.sessionId) }
        }
    }

    /** 收藏/取消收藏当前打开的帖子。取消后同步从「我的收藏」里摘掉，列表不出现幽灵条目。 */
    fun togglePostFavorite() {
        val session = session() ?: return
        val id = mutableState.value.activePostId ?: return
        requests.launch {
            try {
                val current = mutableState.value
                val result = remote.setPostFavorited(session.sessionId, id, current.activePostClubRef, !current.postFavorited)
                mutableState.update { old ->
                    if (old.activePostId != id) old else old.copy(
                        postFavorited = result.favorited,
                        activePost = old.activePost?.let { post ->
                            val count = post._count
                            if (count == null || result.count == null) post
                            else post.copy(_count = count.copy(favorites = result.count))
                        },
                        favorites = if (result.favorited) old.favorites else old.favorites.filterNot { it.id == id },
                    )
                }
            } catch (e: Exception) { if (e is CancellationException) throw e; onFailure(e, session.sessionId) }
        }
    }

    /** 我的收藏（我的页入口）。每次进页面都重拉：别的设备上的收藏也要看得见。 */
    fun refreshFavorites() {
        val session = session() ?: return
        val sessionId = session.sessionId
        requests.launch {
            mutableState.update { it.copy(favoritesLoading = true, favoritesError = null) }
            runCatching { remote.myFavorites(sessionId) }
                .onSuccess { items -> mutableState.update { if (session()?.sessionId == sessionId) it.copy(favorites = items, favoritesLoading = false, favoritesError = null) else it } }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    mutableState.update { if (session()?.sessionId == sessionId) it.copy(favoritesLoading = false, favoritesError = error.toFriendlyMessage()) else it }
                    onFailure(error, sessionId)
                }
        }
    }

    fun changeCommentOrder(order: String) {
        mutableState.update { it.copy(commentOrder = order) }
        mutableState.value.activePostId?.let(::refreshComments)
    }

    fun moreComments() {
        val state = mutableState.value
        val id = state.activePostId ?: return
        if (state.commentsLoading || !state.commentsHasMore) return
        val cursor = state.postComments.lastOrNull()?.id ?: return
        val ref = state.activePostClubRef
        val sessionId = session()?.sessionId
        if (ref != null && sessionId == null) return
        val revision = staffRevision
        mutableState.update { it.copy(commentsLoading = true) }
        requests.launch {
            try {
                val rows = remote.postComments(sessionId, id, ref, cursor, state.commentOrder)
                mutableState.update {
                    if (it.activePostId != id || it.commentOrder != state.commentOrder || staffRevision != revision) it
                    else it.copy(postComments = (it.postComments + rows).distinctBy { c -> c.id }, commentsHasMore = rows.size == 20)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                onFailure(error, sessionId)
            } finally {
                if (session()?.sessionId == sessionId) mutableState.update { it.copy(commentsLoading = false) }
            }
        }
    }

    fun commentAction(comment: PostCommentDto, action: String) {
        val session = session() ?: return
        val id = mutableState.value.activePostId ?: return
        // 社团帖的评论点赞/举报/编辑/删除/采纳走的是公共帖专属路由，C1 服务端没有对应社团路由
        // （C0 契约 §7 遗留）。UI 层已隐藏入口（PostDetailScreen 按 activePostClubRef 门控）；
        // 这里兜底：万一触发，如实告知而不是打一个注定 404 的请求。
        if (mutableState.value.activePostClubRef != null) {
            onNotice("社团帖暂不支持该操作", false)
            return
        }
        requests.launch {
            try {
                val sessionId = session.sessionId
                when (action) {
                    "delete" -> remote.deleteComment(sessionId, id, comment.id)
                    "report" -> remote.reportComment(sessionId, id, comment.id, CreateReportRequest("涉嫌违反社区公约"))
                    "accept", "unaccept" -> {
                        val result = remote.setAnswer(sessionId, id, comment.id.takeIf { action == "accept" })
                        mutableState.update { old -> if (old.activePostId != id) old else old.copy(activePost = old.activePost?.copy(answerCommentId = result.answerCommentId, solvedAt = result.solvedAt)) }
                    }
                    else -> {
                        val result = remote.setCommentLiked(sessionId, id, comment.id, comment.id !in mutableState.value.likedComments)
                        mutableState.update { old -> if (old.activePostId != id) old else old.copy(likedComments = if (result.liked) old.likedComments + comment.id else old.likedComments - comment.id) }
                    }
                }
                val notice = when (action) {
                    "report" -> "举报已提交给管理员"
                    "delete" -> "回复已删除"
                    "accept" -> "已采纳该回复"
                    "unaccept" -> "已撤销采纳"
                    else -> null
                }
                onNotice(notice, false)
                // 采纳/撤销不改动回复本身，不必重拉列表（重拉反而让界面闪一下）
                if (action != "accept" && action != "unaccept") refreshComments(id)
            } catch (e: Exception) { if (e is CancellationException) throw e; onFailure(e, session.sessionId) }
        }
    }

    fun closePost() {
        mutableState.update { it.copy(activePostId = null, activePost = null, activePostClubRef = null, staffRetainedPostId = null, postComments = emptyList(), postLoading = false) }
    }

    /** 删除自己的帖子。成功后从本机各个列表里一并去掉，不必等下次刷新。 */
    fun deletePost(id: String, done: (Boolean) -> Unit) {
        val session = session() ?: return done(false)
        requests.launch {
            runCatching { remote.deletePost(session.sessionId, id) }
                .onSuccess {
                    mutableState.update { state ->
                        state.copy(
                            posts = state.posts.filterNot { it.id == id },
                            favorites = state.favorites.filterNot { it.id == id },
                            myPosts = state.myPosts.filterNot { it.id == id },
                        )
                    }
                    onNotice("帖子已删除", false)
                    done(true)
                }
                .onFailure { error -> if (error is CancellationException) throw error; onFailure(error, session.sessionId); done(false) }
        }
    }

    /** 编辑当前打开的帖子（标题/正文）。成功后用服务端返回直接更新详情（含重审状态）。 */
    fun editPost(title: String, body: String, done: (Boolean) -> Unit) {
        val session = session() ?: return done(false)
        val id = mutableState.value.activePostId ?: return done(false)
        // 社团帖没有编辑路由（C0 契约 §7 遗留）；UI 层已隐藏入口，这里兜底如实拒绝。
        if (mutableState.value.activePostClubRef != null) {
            onNotice("社团帖暂不支持编辑", false)
            return done(false)
        }
        requests.launch {
            runCatching { remote.updatePost(session.sessionId, id, UpdatePostRequest(title = title.takeIf { t -> t.isNotBlank() }, body = body)) }
                .onSuccess { post -> mutableState.update { if (it.activePostId != id) it else it.copy(activePost = post) }; done(true) }
                .onFailure { error -> if (error is CancellationException) throw error; onFailure(error, session.sessionId); done(false) }
        }
    }

    /** 编辑自己的回复。成功后就地替换（根层或楼中楼），不重拉整页。 */
    fun editComment(commentId: String, body: String, done: (Boolean) -> Unit) {
        val session = session() ?: return done(false)
        val id = mutableState.value.activePostId ?: return done(false)
        requests.launch {
            runCatching { remote.updateComment(session.sessionId, id, commentId, UpdateCommentRequest(body)) }
                .onSuccess { updated ->
                    mutableState.update { old ->
                        if (old.activePostId != id) old else old.copy(postComments = old.postComments.map { root ->
                            if (root.id == commentId) updated else root.copy(replies = root.replies?.map { if (it.id == commentId) updated else it })
                        })
                    }
                    done(true)
                }
                .onFailure { error -> if (error is CancellationException) throw error; onFailure(error, session.sessionId); done(false) }
        }
    }

    /** 刷新楼层，并更新公共帖的详情和本人评论点赞状态。 */
    fun refreshComments(postId: String) {
        commentsJob?.cancel()
        mutableState.update { it.copy(commentsLoading = true) }
        commentsJob = requests.launch {
            val order = mutableState.value.commentOrder
            val ref = mutableState.value.activePostClubRef
            val sessionId = session()?.sessionId
            if (ref != null && sessionId == null) {
                mutableState.update { it.copy(commentsLoading = false) }
                return@launch
            }
            runCatching { remote.postComments(sessionId, postId, ref, null, order) }
                .onSuccess { rows -> mutableState.update {
                    if (it.activePostId != postId || it.commentOrder != order) it
                    else it.copy(postComments = rows, commentsHasMore = rows.size == 20, commentsLoading = false)
                } }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (session()?.sessionId != sessionId) return@launch
                    mutableState.update { it.copy(commentsLoading = false) }
                    onFailure(error, sessionId)
                }
            // 社团帖详情已在 openClubPost 拉过。
            if (ref == null) {
                runCatching { remote.postDetail(sessionId, postId, null) }
                    .onSuccess { post -> mutableState.update { if (it.activePostId == postId) it.copy(activePost = post) else it } }
                    .onFailure { backgroundFailure("评论刷新后的帖子详情读取失败", it) }
                if (sessionId != null) runCatching { remote.commentLikes(sessionId, postId) }
                    .onSuccess { liked -> mutableState.update { if (it.activePostId == postId) it.copy(likedComments = liked.toSet()) else it } }
                    .onFailure { backgroundFailure("评论点赞状态读取失败", it) }
            }
        }
    }

    /**
     * 发一条回复。不传 `parentId` 就是新开一层楼，传了就是楼中楼。
     *
     * 和发帖一样：服务端可能把回复判进隔离（visible=false），
     * 这时**不能**先塞进本地列表再等刷新抹掉 —— 那就是内容无声消失。
     */
    fun createComment(postId: String, body: String, parentId: String?, onComplete: (String?) -> Unit) {
        if (isPreview()) return onComplete("本地示例不会发送回复")
        val session = session() ?: return onComplete("请先登录再回复")
        val ref = mutableState.value.activePostClubRef
        requests.launch {
            runCatching { remote.createComment(session.sessionId, postId, ref, CreateCommentRequest(body, parentId)) }
                .onSuccess { comment ->
                    val rejection = comment.replyRejectionMessage()
                    if (rejection != null) return@onSuccess onComplete(rejection)
                    val visible = comment.visible != false
                    onNotice(if (visible) "回复成功" else comment.hint ?: "回复已提交，正在审核中", true)
                    if (visible) postCommentCounts(postId)
                    refreshComments(postId)
                    onComplete(null)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (error is SessionExpiredException) onFailure(error, session.sessionId)
                    onComplete(error.toFriendlyMessage())
                }
        }
    }

    /** 回复成功后把详情的楼层计数补上，不用重新拉整篇。 */
    private fun postCommentCounts(postId: String) {
        mutableState.update { old ->
            val post = old.activePost ?: return@update old
            if (post.id != postId) return@update old
            val counts = post._count ?: PostCountDto()
            old.copy(activePost = post.copy(_count = counts.copy(comments = counts.comments + 1)))
        }
    }

    /**
     * 发帖。`linkedPack` 非空时给内容贴附一份学习资料包（47 §3 P4）——
     * `packageId` 与 `packageVersion` 必须成对，这里已经替调用方保证。
     */
    fun createPost(
        category: String,
        body: String,
        title: String? = null,
        linkedPack: Pair<String, Int>? = null,
        boardId: String? = null,
        topics: List<String>? = null,
        onCommunityError: ((String) -> Unit)? = null,
        scope: String? = null,
        schoolId: String? = null,
        onComplete: (Boolean) -> Unit,
    ) {
        if (isPreview()) return onComplete(false)
        val session = session() ?: return onComplete(false)
        requests.launch {
            runCatching {
                remote.createPost(
                    session.sessionId,
                    CreatePostRequest(
                        category = category.takeIf { boardId == null }, body = body, title = title,
                        packageId = linkedPack?.first, packageVersion = linkedPack?.second,
                        boardId = boardId, topics = topics, scope = scope, schoolId = schoolId,
                    ),
                )
            }
                .onSuccess { post ->
                    // 服务端可能把内容判进「隔离待审」（visible=false）。这种情况下它不会出现在公开列表里，
                    // 绝不能先塞进本地 list 再靠 refreshPosts() 抹掉 —— 那就是内容无声消失。
                    val visible = post.visible != false
                    if (visible) mutableState.update { it.copy(posts = listOf(post) + it.posts) }
                    onNotice(if (visible) "内容已发布" else post.hint ?: "内容已提交，正在审核中", true)
                    refreshPosts()
                    onComplete(true)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (onCommunityError != null && boardId != null && error !is SessionExpiredException &&
                        (error !is HttpException || error.code() != 401)
                    ) onCommunityError(communityErrorMessage(error, "发布失败，请重试"))
                    else onFailure(error, session.sessionId)
                    onComplete(false)
                }
        }
    }

    fun reportPost(
        id: String, reason: String, details: String?, category: String? = null,
        clubId: String? = null, onComplete: ((String?) -> Unit)? = null,
    ) {
        if (isPreview()) return onComplete?.invoke("预览模式下不能举报") ?: Unit
        val session = session() ?: return onComplete?.invoke("请先登录") ?: Unit
        val ref = mutableState.value.activePostClubRef?.takeIf { mutableState.value.activePostId == id }
        val reportClub = clubId ?: ref?.clubId
        requests.launch {
            runCatching {
                remote.reportPost(session.sessionId, id, reportClub, CreateReportRequest(reason, details, category))
            }
                .onSuccess {
                    onNotice("举报已提交，感谢反馈", false)
                    onComplete?.invoke(null)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (onComplete == null || error is SessionExpiredException || (error is HttpException && error.code() == 401)) {
                        onFailure(error, session.sessionId)
                    }
                    onComplete?.invoke(communityErrorMessage(error, "举报提交失败，请重试"))
                }
        }
    }

    fun loadMyPosts() {
        if (isPreview()) return
        val session = session() ?: return
        if (mutableState.value.myPostsLoading) return
        requests.launch {
            // 开始就清掉上一次的失败文案：否则重试成功后旧错误还挂在界面上（在网络刚恢复时很显眼）。
            mutableState.update { it.copy(myPostsLoading = true, myPostsError = null) }
            runCatching { remote.myPosts(session.sessionId) }
                .onSuccess { items ->
                    mutableState.update {
                        if (session()?.sessionId == session.sessionId) it.copy(myPosts = items, myPostsLoading = false, myPostsError = null) else it
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (session()?.sessionId != session.sessionId) return@onFailure
                    mutableState.update { it.copy(myPostsLoading = false, myPostsError = error.toFriendlyMessage()) }
                    onFailure(error, session.sessionId)
                }
        }
    }

    /** 对自己被处置的内容提交申诉（reason 5~300 字，服务端校验）。 */
    fun appealPost(id: String, reason: String, onDone: (Boolean, String) -> Unit) {
        if (isPreview()) return onDone(false, "登录后才能申诉")
        val session = session() ?: return onDone(false, "登录后才能申诉")
        requests.launch {
            runCatching { remote.submitAppeal(session.sessionId, id, CreateAppealRequest(reason.trim())) }
                .onSuccess {
                    onNotice("申诉已提交，等待人工复核", false)
                    loadMyPosts()
                    onDone(true, "申诉已提交，等待人工复核")
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    onFailure(error, session.sessionId)
                    onDone(false, error.toFriendlyMessage())
                }
        }
    }

    internal fun staffPostChanged(sessionId: String, postId: String, visible: Boolean, result: StaffPostResultDto? = null) {
        val current = mutableState.value
        if (session()?.sessionId != sessionId) return
        val active = current.activePost?.takeIf { it.id == postId }
        if (active != null && !visible) commentsJob?.cancel()
        mutableState.update { state ->
            state.copy(
                staffRetainedPostId = if (active != null && result != null) postId.takeUnless { visible } else state.staffRetainedPostId,
                activePost = if (active != null && result != null) active.copy(
                    moderationState = result.state, visible = result.visible, featuredAt = result.featuredAt,
                    deletedAt = result.deletedAt, updatedAt = result.updatedAt,
                ) else state.activePost,
                posts = if (!visible) state.posts.filterNot { it.id == postId } else state.posts.map {
                    if (it.id == postId && result != null) it.copy(featuredAt = result.featuredAt) else it
                },
                favorites = if (!visible) state.favorites.filterNot { it.id == postId } else state.favorites,
                postComments = if (active != null && !visible) emptyList() else state.postComments,
                commentsHasMore = if (active != null && !visible) false else state.commentsHasMore,
                commentsLoading = if (active != null && !visible) false else state.commentsLoading,
            )
        }
        staffChanged()
        if (active != null && visible && (active.deletedAt != null || active.moderationState != "CLEAR")) {
            refreshComments(postId)
        }
    }

    internal fun staffCommentRemoved(sessionId: String, postId: String, commentId: String, removed: Boolean) {
        if (session()?.sessionId != sessionId) return
        val active = mutableState.value.activePost
        if (active?.id == postId && active.deletedAt == null &&
            (active.moderationState == null || active.moderationState == "CLEAR")
        ) {
            commentsJob?.cancel()
            if (removed) mutableState.update { current ->
                val rows = current.postComments.filterNot { it.id == commentId }.map { root ->
                    root.copy(replies = root.replies?.filterNot { it.id == commentId })
                }
                current.copy(postComments = rows)
            }
            refreshComments(postId)
        }
        staffChanged()
    }

    private fun staffChanged() {
        staffRevision++
        onStaffChanged()
    }

    internal fun reportCommunityRead(sessionId: String, postId: String, read: CommunityRead, seconds: Int) {
        requests.launch {
            try {
                read.report(seconds) { remote.recordRead(sessionId, postId, it) }
            } catch (error: Exception) {
                backgroundFailure("阅读上报失败", error)
            }
        }
    }

    private fun backgroundFailure(message: String, error: Throwable) {
        if (error is CancellationException) throw error
        onBackgroundError(message, error)
    }
}
