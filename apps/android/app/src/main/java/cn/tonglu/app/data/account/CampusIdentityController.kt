package cn.tonglu.app.data.account

import cn.tonglu.app.data.BindEmailRequest
import cn.tonglu.app.data.CampusApplicationDto
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.EmailCodeRequest
import cn.tonglu.app.data.EmailCodeResponse
import cn.tonglu.app.data.SessionExpiredException
import cn.tonglu.app.data.toFriendlyMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface CampusIdentityRemote {
    suspend fun campusIdentity(sessionId: String): CampusIdentityDto
    suspend fun requestEmailCode(sessionId: String, request: EmailCodeRequest): EmailCodeResponse
    suspend fun bindEmail(sessionId: String, request: BindEmailRequest)
    suspend fun submitVerification(sessionId: String, fields: Map<String, String>, photos: List<ByteArray>): CampusApplicationDto
    suspend fun withdrawVerification(sessionId: String, id: String)
    suspend fun deleteCampusVerification(sessionId: String)
}

data class CampusIdentityUiState(
    val campusIdentity: CampusIdentityDto? = null,
    val identityLoading: Boolean = false,
    val identityBusy: Boolean = false,
    val identityMessage: String? = null,
)

class CampusIdentityController(
    private val remote: CampusIdentityRemote,
    private val sessionId: () -> String?,
    private val onSessionExpired: (SessionExpiredException, String) -> Unit,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(CampusIdentityUiState())
    val state = mutableState.asStateFlow()
    private var identityJob: Job? = null
    private var identityOwner: String? = null
    private var identityGeneration = 0L

    fun reset() {
        invalidateIdentityRead()
        identityOwner = null
        mutableState.value = CampusIdentityUiState()
    }

    private fun invalidateIdentityRead(): Long {
        val generation = ++identityGeneration
        identityJob?.cancel()
        identityJob = null
        return generation
    }

    private fun isCurrentRead(owner: String, generation: Long): Boolean =
        sessionId() == owner && identityGeneration == generation

    fun loadCampusIdentity() {
        val owner = sessionId() ?: return
        if (identityJob?.isActive == true && identityOwner == owner) return
        val generation = invalidateIdentityRead()
        identityOwner = owner
        identityJob = scope.launch {
            mutableState.update { it.copy(identityLoading = true) }
            try {
                val identity = remote.campusIdentity(owner)
                if (isCurrentRead(owner, generation)) mutableState.update {
                    it.copy(campusIdentity = identity, identityMessage = null)
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (!isCurrentRead(owner, generation)) return@launch
                if (error is SessionExpiredException) onSessionExpired(error, owner)
                else mutableState.update {
                    it.copy(identityMessage = error.toFriendlyMessage())
                }
            } finally {
                if (isCurrentRead(owner, generation)) mutableState.update { it.copy(identityLoading = false) }
            }
        }
    }

    private fun identityAction(onDone: (Boolean) -> Unit = {}, action: suspend (String) -> String) {
        val owner = sessionId() ?: return onDone(false)
        if (mutableState.value.identityBusy) return
        invalidateIdentityRead()
        mutableState.update { it.copy(identityLoading = false, identityBusy = true, identityMessage = null) }
        scope.launch {
            try {
                val message = action(owner)
                if (sessionId() != owner) return@launch
                // 操作在途时页面可能发起查询；成功后用新代号刷新，丢弃操作前的快照。
                val generation = invalidateIdentityRead()
                mutableState.update { it.copy(identityLoading = false, identityMessage = message) }
                onDone(true)
                try {
                    val identity = remote.campusIdentity(owner)
                    if (isCurrentRead(owner, generation)) mutableState.update { it.copy(campusIdentity = identity) }
                } catch (error: Throwable) {
                    if (error is CancellationException) throw error
                    if (!isCurrentRead(owner, generation)) return@launch
                    if (error is SessionExpiredException) onSessionExpired(error, owner)
                    else mutableState.update {
                        it.copy(identityMessage = "$message。状态暂未更新，可稍后刷新")
                    }
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (error is SessionExpiredException) onSessionExpired(error, owner)
                else if (sessionId() == owner) {
                    mutableState.update { it.copy(identityMessage = error.toFriendlyMessage()) }
                    onDone(false)
                }
            } finally {
                if (sessionId() == owner) mutableState.update { it.copy(identityBusy = false) }
            }
        }
    }

    fun requestCampusEmailCode(email: String, onDone: (Boolean) -> Unit) = identityAction(onDone) { owner ->
        val identity = mutableState.value.campusIdentity ?: error("请先刷新认证信息")
        val normalized = email.trim().lowercase()
        require(identity.emailAvailable && identity.campusEmailDomains.any { normalized.endsWith("@$it") }) { "请使用已开放的学校邮箱" }
        val result = remote.requestEmailCode(owner, EmailCodeRequest(normalized))
        check(result.sent) { "邮件未发送，请选择其他认证方式" }
        "验证码已发送，5 分钟内有效"
    }

    fun bindCampusEmail(email: String, code: String) = identityAction { owner ->
        val normalized = email.trim().lowercase()
        val identity = mutableState.value.campusIdentity ?: error("请先刷新认证信息")
        require(identity.campusEmailDomains.any { normalized.endsWith("@$it") }) { "请填写学校邮箱" }
        remote.bindEmail(owner, BindEmailRequest(normalized, code.trim()))
        "学校邮箱已验证；在读身份可通过学籍报告或人工材料核验"
    }

    fun submitCampusVerification(
        method: String, name: String, code: String, note: String, photos: List<ByteArray>, consentVersion: String,
        clientExtract: String? = null, clientDevice: String? = null, onDone: (Boolean) -> Unit,
    ) = identityAction(onDone) { owner ->
        val fields = mutableMapOf("method" to method, "applicantName" to name.trim(), "consent" to "true", "consentVersion" to consentVersion)
        if (method == "CHSI") fields["reportCode"] = code.trim()
        if (note.isNotBlank()) fields["note"] = note.trim()
        clientExtract?.let { fields["clientExtract"] = it }
        clientDevice?.let { fields["clientDevice"] = it }
        photos.forEach { require(it.isNotEmpty() && it.size <= 5 * 1024 * 1024) { "照片过大或无法读取" } }
        val application = remote.submitVerification(owner, fields, photos)
        if (application.status == "APPROVED") "手机端学信网核验已通过" else "申请已提交，审核结果会显示在这里"
    }

    fun withdrawCampusVerification(id: String) = identityAction { owner ->
        remote.withdrawVerification(owner, id)
        "申请已撤回，原始材料已移除"
    }

    fun deleteCampusVerification(onDone: (Boolean) -> Unit) = identityAction(onDone) { owner ->
        remote.deleteCampusVerification(owner)
        if (sessionId() == owner) mutableState.update { state ->
            state.copy(campusIdentity = state.campusIdentity?.copy(studentVerified = false, validUntil = null, applications = emptyList()))
        }
        "认证记录已删除"
    }
}
