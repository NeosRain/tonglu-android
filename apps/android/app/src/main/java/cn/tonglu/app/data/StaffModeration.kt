package cn.tonglu.app.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.time.Instant

data class StaffAccessDto(val role: String?, val staffRole: String?)

internal fun canReviewCommunity(role: String?, staffRole: String?): Boolean =
    role == "ADMIN" && (staffRole == "SUPER_ADMIN" || staffRole == "MODERATOR")

internal val LocalSession.canReviewCommunity: Boolean
    get() = canReviewCommunity(role, staffRole) && !mustChangePassword

internal val LocalSession.canMuteCommunity: Boolean
    get() = canReviewCommunity && staffRole == "SUPER_ADMIN"

data class StaffCountsDto(val posts: Int, val comments: Int, val appeals: Int, val competitions: Int = 0) {
    val total: Int get() = posts + comments + appeals + competitions
}

data class StaffQueueDto<T>(val items: List<T>, val total: Int)
data class StaffPostDto(
    val id: String, val title: String?, val body: String, val author: PostAuthorDto?,
    val moderationState: String, val updatedAt: String, val createdAt: String,
    val riskScore: Int?, val riskLabels: List<String>?, val reportCount: Int,
)
data class StaffCommentDto(
    val id: String, val postId: String, val body: String, val author: PostAuthorDto?,
    val post: StaffCommentPostDto, val moderationState: String, val updatedAt: String, val createdAt: String,
    val reports: List<StaffCommentReportDto>,
)
data class StaffCommentPostDto(val title: String?)
data class StaffCommentReportDto(val reason: String)
data class StaffAppealDto(
    val id: String, val postId: String, val reason: String, val createdAt: String,
    val post: StaffAppealPostDto, val user: PostAuthorDto?,
)
data class StaffAppealPostDto(val title: String?, val body: String)
data class StaffLogDto(
    val id: String, val actorType: String, val adminId: String?, val action: String,
    val previousState: String?, val newState: String?, val reason: String?, val createdAt: String,
)

data class StaffDecisionRequest(val action: String, val reason: String, val expectedUpdatedAt: String?)
data class StaffAppealRequest(val status: String, val decision: String)
data class StaffMuteRequest(val until: String, val reason: String)
data class StaffPostResultDto(
    val postId: String, val state: String, val featuredAt: String?, val deletedAt: String?, val updatedAt: String,
) {
    val visible: Boolean get() = deletedAt == null && state == "CLEAR"
}
data class StaffCommentResultDto(val updatedAt: String)
data class StaffAppealResultDto(val postState: String)

internal enum class StaffTargetKind(val historyPath: String?) {
    Post("posts"), Comment("comments"), Appeal("posts"), Author(null),
}

internal data class StaffTarget(
    val kind: StaffTargetKind, val id: String, val postId: String, val updatedAt: String? = null,
) {
    val historyId: String get() = if (kind == StaffTargetKind.Comment) id else postId
}

internal enum class StaffAction(val label: String, val requestAction: String) {
    Approve("通过", "APPROVE"),
    Reject("拒绝", "REJECT"),
    Hide("隐藏", "QUARANTINE"),
    Restore("恢复", "APPROVE"),
    Delete("删除", "DELETE"),
    RestoreDeleted("恢复已删除帖子", "RESTORE"),
    Feature("置顶到横幅", "FEATURE"),
    Unfeature("取消横幅置顶", "UNFEATURE"),
    AcceptAppeal("通过申诉", "ACCEPTED"),
    RejectAppeal("驳回申诉", "REJECTED"),
    Mute("禁言作者", "MUTE");

    fun decision(reason: String, updatedAt: String?) = StaffDecisionRequest(requestAction, reason.trim(), updatedAt)
    fun appeal(reason: String) = StaffAppealRequest(requestAction, reason.trim())
}

internal data class StaffOperation(val target: StaffTarget, val action: StaffAction)

internal fun staffMuteRequest(reason: String, days: Int, now: Instant = Instant.now()) =
    StaffMuteRequest(now.plusSeconds(days.toLong() * 86_400).toString(), reason.trim())

internal fun Throwable.staffMessage(): String = when (this) {
    is HttpException -> when (code()) {
        403 -> "当前账号没有此操作的权限"
        404 -> "内容不存在或已被处理，请刷新后重试"
        409 -> "内容已变更或被其他员工处理，请刷新后重试"
        else -> toFriendlyMessage()
    }
    else -> toFriendlyMessage()
}

internal fun logStaffFailure(error: Exception) {
    Log.w("StaffModeration", "审核请求失败：${error.javaClass.simpleName} ${error.message}")
}

internal suspend fun <T> staffResult(onFailure: (Exception) -> Unit = ::logStaffFailure, request: suspend () -> T): Result<T> = try {
    Result.success(request())
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    onFailure(error)
    Result.failure(error)
}
