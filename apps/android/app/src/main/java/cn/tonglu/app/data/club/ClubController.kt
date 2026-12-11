package cn.tonglu.app.data.club

import cn.tonglu.app.data.ClubActivityDto
import cn.tonglu.app.data.ClubChannelDto
import cn.tonglu.app.data.ClubDto
import cn.tonglu.app.data.ClubJoinRequestDecisionDto
import cn.tonglu.app.data.ClubJoinRequestDto
import cn.tonglu.app.data.ClubMessageDto
import cn.tonglu.app.data.ClubMessagesDto
import cn.tonglu.app.data.ClubMineDto
import cn.tonglu.app.data.ClubRsvpMapDto
import cn.tonglu.app.data.ClubRsvpRequest
import cn.tonglu.app.data.ClubRsvpResponse
import cn.tonglu.app.data.CreateClubPostRequest
import cn.tonglu.app.data.CreateClubRequest
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.ReviewClubRequestRequest
import cn.tonglu.app.data.SendChannelMessageRequest
import cn.tonglu.app.data.toFriendlyMessage
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ClubUiState(
    val clubs: List<ClubDto> = emptyList(),
    /** 由 `GET clubs/mine` 返回已加入、我创建和待审申请三个集合。 */
    val myClubIds: Set<String> = emptySet(),
    val ownerClubIds: Set<String> = emptySet(),
    val pendingClubIds: Set<String> = emptySet(),
    /** 成功取到过关系后，空集合才能表示确实没有加入任何社团。 */
    val clubMembershipLoaded: Boolean = false,
    /** 供社团页区分加载失败和列表为空。 */
    val clubsError: String? = null,
    val clubsLoading: Boolean = false,
)

/** 公开列表与活动直接读取，其余请求由宿主按会话授权。 */
interface ClubRemote {
    suspend fun clubs(): List<ClubDto>
    suspend fun clubMine(sessionId: String): ClubMineDto
    suspend fun joinClub(sessionId: String, id: String)
    suspend fun createClub(sessionId: String, request: CreateClubRequest): ClubDto
    suspend fun clubChannels(sessionId: String, clubId: String): List<ClubChannelDto>
    suspend fun clubPosts(sessionId: String, clubId: String, channelId: String?, cursor: String?): List<PostDto>
    suspend fun createClubPost(sessionId: String, clubId: String, request: CreateClubPostRequest): PostDetailDto
    suspend fun clubMessages(sessionId: String, channelId: String, before: String?): ClubMessagesDto
    suspend fun sendClubMessage(sessionId: String, channelId: String, request: SendChannelMessageRequest): ClubMessageDto
    suspend fun deleteClubMessage(sessionId: String, seq: String)
    suspend fun clubJoinRequests(sessionId: String, clubId: String): List<ClubJoinRequestDto>
    suspend fun reviewClubJoinRequest(
        sessionId: String, clubId: String, requestId: String, request: ReviewClubRequestRequest,
    ): ClubJoinRequestDecisionDto
    suspend fun clubActivities(clubId: String): List<ClubActivityDto>
    suspend fun myClubRsvps(sessionId: String): ClubRsvpMapDto
    suspend fun rsvpClubActivity(sessionId: String, activityId: String, request: ClubRsvpRequest): ClubRsvpResponse
}

class ClubController(
    private val remote: ClubRemote,
    private val session: () -> String?,
    private val isPreview: () -> Boolean,
    private val onFailure: (Throwable, String) -> Unit,
    private val onNotice: (String) -> Unit,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(ClubUiState())
    val state: StateFlow<ClubUiState> = mutableState.asStateFlow()
    private var membershipRequest = 0L

    fun reset() {
        membershipRequest++
        mutableState.value = ClubUiState()
    }

    /** 「社团」页下拉刷新。 */
    fun refreshClubs() {
        if (isPreview()) return
        val sessionId = session() ?: return
        if (mutableState.value.clubsLoading) return
        mutableState.update { it.copy(clubsLoading = true) }
        scope.launch {
            val result = clubResult { remote.clubs() }
            if (session() != sessionId) return@launch
            result.onSuccess { items ->
                mutableState.update { it.copy(clubs = items, clubsError = null, clubsLoading = false) }
            }.onFailure { error ->
                // 保留旧列表，社团页仍能区分加载失败和确实没有社团。
                mutableState.update { it.copy(clubsError = error.toFriendlyMessage(), clubsLoading = false) }
                onFailure(error, sessionId)
            }
            // 列表刷新时同步成员关系，避免按钮仍显示旧状态。
            refreshClubMembership(sessionId)
        }
    }

    fun joinClub(id: String) {
        if (isPreview()) return
        val sessionId = session() ?: return
        scope.launch {
            clubResult { remote.joinClub(sessionId, id) }
                .onSuccess {
                    if (session() != sessionId) return@onSuccess
                    onNotice("已提交加入申请，等待社团负责人审批")
                    refreshClubMembership(sessionId)
                }
                .onFailure { error -> onFailure(error, sessionId) }
        }
    }

    /** 重新拉「我与社团的关系」。失败时保留上次成功的快照。 */
    private suspend fun refreshClubMembership(sessionId: String) {
        if (session() != sessionId) return
        val request = ++membershipRequest
        val mine = clubResult { remote.clubMine(sessionId) }
            .onFailure { error ->
                Logger.getLogger(ClubController::class.java.name)
                    .warning("社团成员关系拉取失败（${error.javaClass.simpleName}）")
            }
            .getOrNull() ?: return
        if (session() != sessionId || request != membershipRequest) return
        mutableState.update {
            it.copy(
                myClubIds = mine.ids.toSet(), ownerClubIds = mine.ownerIds.toSet(),
                pendingClubIds = mine.pendingIds.toSet(), clubMembershipLoaded = true,
            )
        }
    }

    /** 主动刷新成员关系，获取在其它设备上完成的申请审批结果。 */
    suspend fun refreshMyClubsMembership() {
        val sessionId = session() ?: return
        refreshClubMembership(sessionId)
    }

    /** 频道列表。失败返回 null，频道页显示自己的失败态与重试入口。 */
    suspend fun clubChannels(clubId: String): List<ClubChannelDto>? {
        val sessionId = session() ?: return null
        return clubResult { remote.clubChannels(sessionId, clubId) }.getOrNull()
    }

    /** 频道帖子流。失败返回 null，[cursor] 为上一页最后一条帖子的 id。 */
    suspend fun clubPosts(clubId: String, channelId: String?, cursor: String? = null): List<PostDto>? {
        val sessionId = session() ?: return null
        return clubResult { remote.clubPosts(sessionId, clubId, channelId, cursor) }.getOrNull()
    }

    /** 年级频道发 COHORT 帖，普通讨论发 MEMBERS 帖。权限由服务端按频道配置判断。 */
    suspend fun createClubPost(
        clubId: String, channelId: String, cohortYear: Int?, category: String, body: String, title: String?,
    ): PostDetailDto? {
        val sessionId = session() ?: return null
        val visibility = if (cohortYear != null) "COHORT" else "MEMBERS"
        return clubResult {
            remote.createClubPost(sessionId, clubId, CreateClubPostRequest(channelId, category, title, body, visibility))
        }.getOrNull()
    }

    /** 频道消息。失败返回 null，调用方显示自己的失败态。 */
    suspend fun clubMessages(channelId: String, before: String? = null): ClubMessagesDto? {
        val sessionId = session() ?: return null
        return clubResult { remote.clubMessages(sessionId, channelId, before) }.getOrNull()
    }

    /** 发送失败返回 null，调用方保留输入内容并就地提示。 */
    suspend fun sendClubMessage(channelId: String, text: String, replyToSeq: String? = null): ClubMessageDto? {
        val sessionId = session() ?: return null
        return clubResult { remote.sendClubMessage(sessionId, channelId, SendChannelMessageRequest(text, replyToSeq)) }.getOrNull()
    }

    /** 撤回自己的消息。 */
    suspend fun deleteClubMessage(seq: String): Boolean {
        val sessionId = session() ?: return false
        return clubResult { remote.deleteClubMessage(sessionId, seq) }.isSuccess
    }

    /** 社团待审申请仅创建者可读，失败由审批区就地处理。 */
    suspend fun clubJoinRequests(clubId: String): List<ClubJoinRequestDto>? {
        val sessionId = session() ?: return null
        return clubResult { remote.clubJoinRequests(sessionId, clubId) }.getOrNull()
    }

    /** 审批成功后顺手同步成员关系。 */
    suspend fun reviewClubJoinRequest(clubId: String, requestId: String, approve: Boolean): Boolean {
        val sessionId = session() ?: return false
        val ok = clubResult {
            remote.reviewClubJoinRequest(sessionId, clubId, requestId, ReviewClubRequestRequest(if (approve) "APPROVED" else "REJECTED"))
        }.isSuccess
        if (ok) refreshClubMembership(sessionId)
        return ok
    }

    /** 某社团的公开活动列表。失败返回 null，活动区显示失败态与重试入口。 */
    suspend fun clubActivities(clubId: String): List<ClubActivityDto>? =
        clubResult { remote.clubActivities(clubId) }.getOrNull()

    /** 我在各活动的报名状态。未登录时界面不画报名态。 */
    suspend fun myClubRsvps(): Map<String, String>? {
        val sessionId = session() ?: return null
        return clubResult { remote.myClubRsvps(sessionId) }.getOrNull()?.map
    }

    /** 报名、改意向或取消。界面使用服务端确认的状态判断成功。 */
    suspend fun rsvpClubActivity(activityId: String, status: String): String? {
        val sessionId = session() ?: return null
        return clubResult { remote.rsvpClubActivity(sessionId, activityId, ClubRsvpRequest(status)) }.getOrNull()?.status
    }

    fun createClub(request: CreateClubRequest, onComplete: (Boolean, String?) -> Unit) {
        if (isPreview()) return onComplete(false, "预览模式下不能创建社团")
        val sessionId = session() ?: return onComplete(false, "请先登录后再创建社团")
        scope.launch {
            clubResult { remote.createClub(sessionId, request) }
                .onSuccess { club ->
                    if (session() != sessionId) return@onSuccess
                    mutableState.update { it.copy(clubs = listOf(club) + it.clubs) }
                    onNotice("社团已创建")
                    onComplete(true, null)
                }
                .onFailure { error ->
                    onFailure(error, sessionId)
                    onComplete(false, error.toFriendlyMessage())
                }
        }
    }

    private inline fun <T> clubResult(request: () -> T): Result<T> = runCatching(request).onFailure { error ->
        if (error is CancellationException) throw error
    }
}
