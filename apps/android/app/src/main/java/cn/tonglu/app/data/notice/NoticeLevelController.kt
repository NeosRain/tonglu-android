package cn.tonglu.app.data.notice

import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.LearnReportResult
import cn.tonglu.app.data.MyLevelDto
import cn.tonglu.app.data.NoticeDto
import cn.tonglu.app.data.NoticesDto
import cn.tonglu.app.data.toFriendlyMessage
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

interface NoticeLevelRemote {
    suspend fun myLevel(sessionId: String): MyLevelDto
    suspend fun setGrowthOptOut(sessionId: String, optedOut: Boolean)
    suspend fun notices(sessionId: String): NoticesDto
    suspend fun readNotice(sessionId: String, id: String)
}

data class NoticeLevelUiState(
    /** 仅缓存本人的成长等级与信任等级。他人等级卡走公开接口。 */
    val myLevel: MyLevelDto? = null,
    val levelLoading: Boolean = false,
    val levelError: String? = null,
    val notices: List<NoticeDto> = emptyList(),
    /** 沿用服务端未读总数，通知列表只包含最近一页。 */
    val noticeUnread: Int = 0,
    val noticesLoading: Boolean = false,
    val noticesError: String? = null,
)

class NoticeLevelController(
    private val remote: NoticeLevelRemote,
    private val session: () -> LocalSession?,
    private val onFailure: (Throwable, String) -> Unit,
    private val onGrowthOptOut: (Boolean) -> Unit,
    private val clock: () -> Instant,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(NoticeLevelUiState())
    val state = mutableState.asStateFlow()

    fun reset() {
        mutableState.value = NoticeLevelUiState()
    }

    internal fun applyLearnReport(result: LearnReportResult) {
        mutableState.update { state ->
            state.copy(myLevel = state.myLevel?.copy(
                expLearn = result.expLearn,
                expSocial = result.expSocial,
                expTotal = result.expTotal,
                level = result.level,
            ))
        }
    }

    // 页面协程负责请求的取消，控制器只在所属作用域存活时读写会话状态。
    private fun activeSessionId(): String? {
        scope.ensureActive()
        return session()?.sessionId
    }

    suspend fun loadMyLevel(): Result<MyLevelDto> {
        val sessionId = activeSessionId()
            ?: return Result.failure(IllegalStateException("登录后才能查看等级"))
        return runCatching { remote.myLevel(sessionId) }
            .onSuccess { dto ->
                if (activeSessionId() == sessionId) mutableState.update { it.copy(myLevel = dto, levelError = null) }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                onFailure(error, sessionId)
                if (activeSessionId() == sessionId) mutableState.update { it.copy(levelError = error.toFriendlyMessage()) }
            }
    }

    /** 关闭成长等级只停新增计数，已有经验保留。 */
    suspend fun setGrowthOptOut(optOut: Boolean): Result<Unit> {
        val sessionId = activeSessionId()
            ?: return Result.failure(IllegalStateException("登录后才能修改"))
        return runCatching { remote.setGrowthOptOut(sessionId, optOut) }
            .onSuccess {
                if (activeSessionId() == sessionId) {
                    mutableState.update { it.copy(myLevel = it.myLevel?.copy(growthOptedOut = optOut)) }
                    onGrowthOptOut(optOut)
                }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                onFailure(error, sessionId)
            }
    }

    suspend fun loadNotices(): Result<NoticesDto> {
        val sessionId = activeSessionId()
            ?: return Result.failure(IllegalStateException("登录后才能查看消息"))
        mutableState.update { it.copy(noticesLoading = true, noticesError = null) }
        return runCatching { remote.notices(sessionId) }
            .onSuccess { dto ->
                if (activeSessionId() == sessionId) mutableState.update {
                    it.copy(notices = dto.items, noticeUnread = dto.unread, noticesLoading = false, noticesError = null)
                }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                onFailure(error, sessionId)
                if (activeSessionId() == sessionId) mutableState.update {
                    it.copy(noticesLoading = false, noticesError = error.toFriendlyMessage())
                }
            }
    }

    /** 已读请求失败由消息页处理，沿用原有提示路径。 */
    suspend fun markNoticeRead(id: String): Result<Unit> {
        val sessionId = activeSessionId() ?: return Result.failure(IllegalStateException("未登录"))
        return runCatching { remote.readNotice(sessionId, id) }
            .onSuccess {
                if (activeSessionId() == sessionId) mutableState.update { state ->
                    // 只在该通知从未读变为已读时扣减，保留服务器给出的其他未读数。
                    val target = state.notices.firstOrNull { it.id == id }
                    if (target == null || target.readAt != null) return@update state
                    val readAt = clock().toString()
                    state.copy(
                        notices = state.notices.map { if (it.id == id) it.copy(readAt = readAt) else it },
                        noticeUnread = (state.noticeUnread - 1).coerceAtLeast(0),
                    )
                }
            }
    }
}
