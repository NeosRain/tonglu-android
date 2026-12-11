package cn.tonglu.app.data.account

import cn.tonglu.app.data.StaffAccessDto
import cn.tonglu.app.data.StaffAction
import cn.tonglu.app.data.StaffAppealRequest
import cn.tonglu.app.data.StaffAppealResultDto
import cn.tonglu.app.data.StaffCommentResultDto
import cn.tonglu.app.data.StaffCountsDto
import cn.tonglu.app.data.StaffDecisionRequest
import cn.tonglu.app.data.StaffMuteRequest
import cn.tonglu.app.data.StaffOperation
import cn.tonglu.app.data.StaffPostResultDto
import cn.tonglu.app.data.StaffTargetKind
import cn.tonglu.app.data.canReviewCommunity
import cn.tonglu.app.data.staffMuteRequest
import cn.tonglu.app.data.staffResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import retrofit2.HttpException

interface StaffRemote {
    suspend fun staffAccess(sessionId: String): StaffAccessDto
    suspend fun staffCounts(sessionId: String): StaffCountsDto
    suspend fun staffPostDecision(sessionId: String, id: String, request: StaffDecisionRequest): StaffPostResultDto
    suspend fun staffCommentDecision(sessionId: String, id: String, request: StaffDecisionRequest): StaffCommentResultDto
    suspend fun staffAppealDecision(sessionId: String, id: String, request: StaffAppealRequest): StaffAppealResultDto
    suspend fun staffMute(sessionId: String, id: String, request: StaffMuteRequest)
}

data class StaffUiState(
    val staffCounts: StaffCountsDto? = null,
    val staffRevision: Int = 0,
)

class StaffController(
    private val remote: StaffRemote,
    private val sessionId: () -> String?,
    private val updateStaffAccess: suspend (String, StaffAccessDto) -> Unit,
    private val onPostChanged: (String, String, Boolean, StaffPostResultDto?) -> Unit,
    private val onCommentRemoved: (String, String, String, Boolean) -> Unit,
    private val onRequestFailure: (Exception) -> Unit,
) {
    private val mutableState = MutableStateFlow(StaffUiState())
    val state = mutableState.asStateFlow()

    fun reset() {
        mutableState.value = StaffUiState()
    }

    internal fun onStaffChanged() {
        mutableState.update { it.copy(staffRevision = it.staffRevision + 1) }
    }

    internal suspend fun refreshStaffAccess(owner: String) {
        staffResult(onRequestFailure) {
            val access = remote.staffAccess(owner)
            updateStaffAccess(owner, access)
            if (!canReviewCommunity(access.role, access.staffRole) && sessionId() == owner) {
                mutableState.update { it.copy(staffCounts = null) }
            }
        }
    }

    internal suspend fun refreshStaffCounts(owner: String) {
        staffResult(onRequestFailure) { remote.staffCounts(owner) }
            .onSuccess { counts ->
                if (sessionId() == owner) mutableState.update { it.copy(staffCounts = counts) }
            }
            .onFailure { error ->
                if (sessionId() == owner) mutableState.update { it.copy(staffCounts = null) }
                if (error is HttpException && error.code() == 403) refreshStaffAccess(owner)
            }
    }

    internal suspend fun applyStaffOperation(sessionId: String, operation: StaffOperation, reason: String, days: Int): StaffCommentResultDto? {
        val (target, action) = operation
        return when (target.kind) {
            StaffTargetKind.Post -> {
                val result = remote.staffPostDecision(sessionId, target.id, action.decision(reason, target.updatedAt))
                onPostChanged(sessionId, target.postId, result.visible, result)
                null
            }
            StaffTargetKind.Comment -> {
                val result = remote.staffCommentDecision(sessionId, target.id, action.decision(reason, target.updatedAt))
                onCommentRemoved(sessionId, target.postId, target.id, action == StaffAction.Hide || action == StaffAction.Delete)
                result
            }
            StaffTargetKind.Appeal -> {
                val result = remote.staffAppealDecision(sessionId, target.id, action.appeal(reason))
                onPostChanged(sessionId, target.postId, result.postState == "CLEAR", null)
                null
            }
            StaffTargetKind.Author -> {
                remote.staffMute(sessionId, target.id, staffMuteRequest(reason, days))
                null
            }
        }
    }
}
