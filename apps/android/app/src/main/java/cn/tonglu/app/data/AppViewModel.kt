package cn.tonglu.app.data

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.tonglu.app.notify.ClassReminder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import cn.tonglu.app.data.exam.ExamCalendarFeed
import cn.tonglu.app.data.ai.AiChat
import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.account.CampusIdentityController
import cn.tonglu.app.data.account.CampusIdentityRemote
import cn.tonglu.app.data.account.StaffController
import cn.tonglu.app.data.account.StaffRemote
import cn.tonglu.app.data.club.ClubController
import cn.tonglu.app.data.club.ClubRemote
import cn.tonglu.app.data.learning.LearningRemote
import cn.tonglu.app.data.learning.LearningSyncController
import cn.tonglu.app.data.community.CommunityController
import cn.tonglu.app.data.community.CommunityRemote
import cn.tonglu.app.data.community.PostInteractions
import cn.tonglu.app.data.community.RecordPostReadRequest
import cn.tonglu.app.data.local.AcademicRepository
import cn.tonglu.app.data.notice.NoticeLevelController
import cn.tonglu.app.data.notice.NoticeLevelRemote
import cn.tonglu.app.data.schedule.ScheduleController
import cn.tonglu.app.data.schedule.ScheduleStorage
import cn.tonglu.app.data.schedule.ScheduleSync
import cn.tonglu.app.data.schedule.ScoreStorage
import cn.tonglu.app.data.listening.PracticeStore
import org.json.JSONObject
import retrofit2.HttpException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant

private const val TAG = "AppViewModel"

/**
 * 改名引导的状态（老用户第一次登录/续期后弹一次）。
 *
 * 为什么单独一个对象而不是散在 AppUiState 上：这一组字段**同生同灭**，
 * 散着放的话很容易只清了一半（弹窗关了但 error 还留着，下次弹出来先显示上次的报错）。
 */
data class UsernamePromptState(
    /** 服务端给的建议名（只保证格式合法，占用与否要查） */
    val suggested: String,
    /** 改名前那串派生 ID，用于提示「原 ID 仍然可以登录」 */
    val legacy: String? = null,
    /** 实时校验结论（null = 还没查过） */
    val available: Boolean? = null,
    val checking: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
)

data class AppUiState(
    val ready: Boolean = false,
    val session: LocalSession? = null,
    val previewMode: Boolean = false,
    /**
     * 主界面停留的标签名称，底栏顺序改变时仍能恢复到原标签。
     *
     * 🔴 为什么要存在 ViewModel 里，而不是交给 `rememberPagerState` 自己记：
     * 进登录页时 `TongluApp` 是**直接 early return 出登录页**的（没有 Navigation 返回栈），
     * 主界面那整棵子树连同 `rememberPagerState` 一起被拆掉，**状态就丢了**。
     * 于是从「我的」点「注册或登录」、再按返回回来，会莫名落到「首页」。
     * ViewModel 活过重组，把标签提到这里才能原样回去（S57）。
     */
    val lastMainTab: String = "Home",
    val returnToQuizFloor: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    /** 改名引导；null = 不弹。见 [UsernamePromptState]。 */
    val usernamePrompt: UsernamePromptState? = null,
)

internal fun AppUiState.openLoginPage(fromQuizFloor: Boolean): AppUiState =
    copy(previewMode = false, error = null, notice = null, returnToQuizFloor = fromQuizFloor)

internal fun AppUiState.backToMainFromLogin(): AppUiState =
    copy(previewMode = true, error = null, notice = null)

internal fun AppUiState.consumeQuizReturn(): Pair<AppUiState, Boolean> =
    if (returnToQuizFloor) copy(returnToQuizFloor = false) to true else this to false

/**
 * 社团帖的定位（C0 契约 §3.2）：详情/评论/点赞收藏都必须带上这对参数打社团路由。
 * `channelId` 只用于「从哪进的」回显，权限以服务端矩阵为准。
 */
data class ClubPostRef(val clubId: String, val channelId: String? = null)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val api = ApiFactory.create()
    /** 与应用账号共用续期/换号隔离，表情列表不保存私人账号缓存。 */
    val communityEmoji by lazy {
        cn.tonglu.app.data.community.CommunityEmojiRepository(
            ApiFactory.createService(cn.tonglu.app.data.community.CommunityEmojiApi::class.java),
            object : cn.tonglu.app.data.community.EmojiAuthorization {
                override suspend fun <T> execute(sessionId: String, request: suspend (String) -> T): T {
                    try { return sessions.authorized(sessionId, request) }
                    catch (error: SessionExpiredException) {
                        expireSession(error.sessionId)
                        throw error
                    }
                }
            },
        )
    }

    /**
     * 给界面用的只读网络层。
     *
     * 原本 `api` 是私有的，但「从广场帖子的资料卡加入学习」（47 §3 P4）这条路径
     * 发生在 `TongluApp` 的层里，不归任何一个 ViewModel 方法管 —— 它要自己走
     * `LearningPacks.install` 那套下载/校验/入库。为它单开一个方法，比把整套
     * install 流程搬进 ViewModel 更直白：**下载编排属于界面，不属于状态机**。
     */
    fun apiOrNull(): cn.tonglu.app.data.TongluApi = api

    internal suspend fun <T> communityAuthorized(sessionId: String, request: suspend TongluApi.(String) -> T): T =
        try {
            sessions.authorized(sessionId) { api.request(it) }
        } catch (error: SessionExpiredException) {
            expireSession(error.sessionId)
            throw error
        }

    internal suspend fun <T> readPublicProfile(sessionId: String?, request: suspend TongluApi.(String?) -> T): T =
        if (sessionId == null) api.request(null) else communityAuthorized(sessionId) { request(it) }

    internal suspend fun updatePublicProfile(sessionId: String, input: UpdatePublicProfileRequest): PublicProfileDto {
        val profile = communityAuthorized(sessionId) { updatePublicProfile(it, input) }
        sessions.updateProfile(sessionId, UserDto(profile.id, profile.username, profile.displayName, avatarUrl = profile.avatarUrl))
        return profile
    }

    internal suspend fun uploadPublicProfileAvatar(sessionId: String, uri: android.net.Uri): UserDto {
        val image = avatarPart(getApplication(), uri)
        val user = communityAuthorized(sessionId) { profileAvatar(it, image) }
        sessions.updateProfile(sessionId, user)
        return user
    }

    private val store = SessionStore(application)
    private val mutableState = MutableStateFlow(AppUiState())
    val state = mutableState.asStateFlow()
    private val mutableLaunchOwner = MutableStateFlow<String?>(null)
    internal val launchOwner = mutableLaunchOwner.asStateFlow()
    private val sessions = SessionManager(store, api) { updated ->
        mutableState.update { old ->
            if (old.session?.sessionId == updated.sessionId) old.copy(session = updated) else old
        }
    }
    private var authJob: Job? = null
    private var refreshJob: Job? = null
    private var logoutJob: Job? = null
    private var accountAction = 0L
    private fun ownerKey(session: LocalSession? = mutableState.value.session): String =
        session?.userId?.takeIf { it.isNotBlank() }
            ?: session?.username?.takeIf { it.isNotBlank() }
            ?: SessionStore.LOCAL_OWNER

    val learning: LearningSyncController = run {
        // 阅读器和做题页继续共用本机存储实例，每次操作按当前账号取桶。
        fun readingLibrary() = ReadingLibrary.of(application, ownerKey())
        fun practiceStore() = PracticeStore.of(application, ownerKey())
        fun learnReporter() = LearnReporter(application)
        fun cursorPrefs() = application.getSharedPreferences("practice_cursor", android.content.Context.MODE_PRIVATE)
        // 翻译请求保留原来的长超时，其他学习请求共用默认客户端。
        val translationApi by lazy { ApiFactory.create(readTimeoutSeconds = 75) }
        val aiStore by lazy { AiAccountStore(application) }
        LearningSyncController(
            remote = object : LearningRemote {
                override suspend fun translateLearning(sessionId: String, request: LearningTranslateRequest) =
                    sessions.authorized(sessionId) { translationApi.translateLearning(it, request) }

                override suspend fun translateSubmit(sessionId: String, request: LearningTranslateSubmit) =
                    sessions.authorized(sessionId) { translationApi.translateSubmit(it, request) }

                override suspend fun getReading(sessionId: String) =
                    sessions.authorized(sessionId, api::getReading)

                override suspend fun putReading(sessionId: String, request: PutReadingRequest) =
                    sessions.authorized(sessionId) { api.putReading(it, request) }

                override suspend fun getPractice(sessionId: String) =
                    sessions.authorized(sessionId, api::getPractice)

                override suspend fun putPractice(sessionId: String, request: PutPracticeRequest) =
                    sessions.authorized(sessionId) { api.putPractice(it, request) }

                override suspend fun getPracticeChanges(sessionId: String, cursor: Long, limit: Int) =
                    sessions.authorized(sessionId) { api.getPracticeChanges(it, cursor, limit) }

                override suspend fun postPracticeEvents(sessionId: String, request: PostPracticeEventsRequest) =
                    sessions.authorized(sessionId) { api.postPracticeEvents(it, request) }

                override suspend fun reportLearn(sessionId: String, request: LearnReportRequest) =
                    sessions.authorized(sessionId) { api.reportLearn(it, request) }
            },
            loadAiConfig = { aiStore.load() },
            readLifeDecisionGuide = {
                application.assets.open("learning/life-decision-guide.md").bufferedReader().use { it.readText() }
            },
            chat = AiChat::chat,
            readingSnapshot = { readingLibrary().snapshot() },
            mergeReading = { readingLibrary().mergeFrom(it) },
            restorePractice = { practiceStore().restoreIfEmpty(it) },
            exportPractice = { practiceStore().exportAttempts() },
            applyPracticeChanges = { practiceStore().applyChanges(it) },
            readPracticeCursor = { owner -> cursorPrefs().getLong("cursor:$owner", 0L) },
            writePracticeCursor = { owner, cursor -> cursorPrefs().edit().putLong("cursor:$owner", cursor).apply() },
            recordLearn = { metric, units -> learnReporter().record(metric, units) },
            buildLearnReport = { learnReporter().buildRequest() },
            commitLearnReport = { learnReporter().commit(it) },
            setGrowthOptOut = { learnReporter().setGrowthOptOut(it) },
            syncFeed = { LearningFeedCache.sync(application, api) },
            syncCalendar = { ExamCalendarFeed.sync(application, api) },
            owner = ::ownerKey,
            session = { mutableState.value.session },
            isPreview = { mutableState.value.previewMode },
            onSessionExpired = { expireSession(it) },
            onLearnReport = { notices.applyLearnReport(it) },
            onNotice = { notice -> mutableState.update { it.copy(notice = notice) } },
            scope = viewModelScope,
        )
    }

    val clubs: ClubController = ClubController(
        remote = object : ClubRemote {
            override suspend fun clubs() = api.clubs()
            override suspend fun clubMine(sessionId: String) =
                sessions.authorized(sessionId) { api.clubMine(it) }
            override suspend fun joinClub(sessionId: String, id: String) =
                sessions.authorized(sessionId) { api.joinClub(it, id) }
            override suspend fun createClub(sessionId: String, request: CreateClubRequest) =
                sessions.authorized(sessionId) { api.createClub(it, request) }
            override suspend fun clubChannels(sessionId: String, clubId: String) =
                sessions.authorized(sessionId) { api.clubChannels(it, clubId) }
            override suspend fun clubPosts(sessionId: String, clubId: String, channelId: String?, cursor: String?) =
                sessions.authorized(sessionId) { api.clubPosts(it, clubId, channelId, cursor) }
            override suspend fun createClubPost(sessionId: String, clubId: String, request: CreateClubPostRequest) =
                sessions.authorized(sessionId) { api.createClubPost(it, clubId, request) }
            override suspend fun clubMessages(sessionId: String, channelId: String, before: String?) =
                sessions.authorized(sessionId) { api.clubMessages(it, channelId, before) }
            override suspend fun sendClubMessage(sessionId: String, channelId: String, request: SendChannelMessageRequest) =
                sessions.authorized(sessionId) { api.sendClubMessage(it, channelId, request) }
            override suspend fun deleteClubMessage(sessionId: String, seq: String) =
                sessions.authorized(sessionId) { api.deleteClubMessage(it, seq) }
            override suspend fun clubJoinRequests(sessionId: String, clubId: String) =
                sessions.authorized(sessionId) { api.clubJoinRequests(it, clubId) }
            override suspend fun reviewClubJoinRequest(
                sessionId: String, clubId: String, requestId: String, request: ReviewClubRequestRequest,
            ) = sessions.authorized(sessionId) { api.reviewClubJoinRequest(it, clubId, requestId, request) }
            override suspend fun clubActivities(clubId: String) = api.clubActivities(clubId)
            override suspend fun myClubRsvps(sessionId: String) =
                sessions.authorized(sessionId) { api.myClubRsvps(it) }
            override suspend fun rsvpClubActivity(sessionId: String, activityId: String, request: ClubRsvpRequest) =
                sessions.authorized(sessionId) { api.rsvpClubActivity(it, activityId, request) }
        },
        session = { mutableState.value.session?.sessionId },
        isPreview = { mutableState.value.previewMode },
        onFailure = ::handleFailure,
        onNotice = { message -> mutableState.update { it.copy(notice = message) } },
        scope = viewModelScope,
    )

    val identity = CampusIdentityController(
        remote = object : CampusIdentityRemote {
            override suspend fun campusIdentity(sessionId: String) = sessions.authorized(sessionId, api::campusIdentity)

            override suspend fun requestEmailCode(sessionId: String, request: EmailCodeRequest) =
                sessions.authorized(sessionId) { api.requestEmailCode(it, request) }

            override suspend fun bindEmail(sessionId: String, request: BindEmailRequest) =
                sessions.authorized(sessionId) { api.bindEmail(it, request) }

            override suspend fun submitVerification(sessionId: String, fields: Map<String, String>, photos: List<ByteArray>): CampusApplicationDto {
                val materials = photos.map { photo ->
                    okhttp3.MultipartBody.Part.createFormData("material", "proof.jpg", photo.toRequestBody("image/jpeg".toMediaType()))
                }
                return sessions.authorized(sessionId) { bearer ->
                    api.submitVerification(bearer, fields.mapValues { it.value.toRequestBody("text/plain".toMediaType()) }, materials)
                }
            }

            override suspend fun withdrawVerification(sessionId: String, id: String) =
                sessions.authorized(sessionId) { api.withdrawVerification(it, id) }

            override suspend fun deleteCampusVerification(sessionId: String) = sessions.authorized(sessionId, api::deleteCampusVerification)
        },
        sessionId = { mutableState.value.session?.sessionId },
        onSessionExpired = ::handleFailure,
        scope = viewModelScope,
    )

    val staff: StaffController = StaffController(
        remote = object : StaffRemote {
            override suspend fun staffAccess(sessionId: String) = communityAuthorized(sessionId) { staffAccess(it) }
            override suspend fun staffCounts(sessionId: String) = communityAuthorized(sessionId) { staffCounts(it) }

            override suspend fun staffPostDecision(sessionId: String, id: String, request: StaffDecisionRequest) =
                communityAuthorized(sessionId) { staffPostDecision(it, id, request) }

            override suspend fun staffCommentDecision(sessionId: String, id: String, request: StaffDecisionRequest) =
                communityAuthorized(sessionId) { staffCommentDecision(it, id, request) }

            override suspend fun staffAppealDecision(sessionId: String, id: String, request: StaffAppealRequest) =
                communityAuthorized(sessionId) { staffAppealDecision(it, id, request) }

            override suspend fun staffMute(sessionId: String, id: String, request: StaffMuteRequest) =
                communityAuthorized(sessionId) { staffMute(it, id, request) }
        },
        sessionId = { mutableState.value.session?.sessionId },
        updateStaffAccess = sessions::updateStaffAccess,
        onPostChanged = { sessionId, postId, visible, result -> community.staffPostChanged(sessionId, postId, visible, result) },
        onCommentRemoved = { sessionId, postId, commentId, removed -> community.staffCommentRemoved(sessionId, postId, commentId, removed) },
        onRequestFailure = ::logStaffFailure,
    )

    val community = CommunityController(
        remote = object : CommunityRemote {
            override suspend fun posts(category: String?) = api.posts(category)

            override suspend fun postDetail(sessionId: String?, postId: String, ref: ClubPostRef?) =
                if (ref == null) api.postDetail(postId)
                else communityAuthorized(requireNotNull(sessionId) { "读取社团帖详情需要登录" }) { clubPostDetail(it, ref.clubId, postId) }

            override suspend fun postComments(sessionId: String?, postId: String, ref: ClubPostRef?, cursor: String?, order: String) =
                if (ref == null) api.postComments(postId, cursor, order)
                else communityAuthorized(requireNotNull(sessionId) { "读取社团帖评论需要登录" }) { clubPostComments(it, ref.clubId, postId, cursor, order) }

            // 后台互动读取沿用原来的失败口径，由控制器记录日志。
            override suspend fun postInteractions(sessionId: String, postId: String, ref: ClubPostRef?) =
                sessions.authorized(sessionId) { bearer ->
                    if (ref == null) PostInteractions(api.postLikeState(bearer, postId), api.postFavoriteState(bearer, postId))
                    else PostInteractions(api.clubPostLikeState(bearer, ref.clubId, postId), api.clubPostFavoriteState(bearer, ref.clubId, postId))
                }

            override suspend fun setPostLiked(sessionId: String, postId: String, ref: ClubPostRef?, liked: Boolean) =
                communityAuthorized(sessionId) { bearer ->
                    if (ref != null) {
                        if (liked) clubLikePost(bearer, ref.clubId, postId) else clubUnlikePost(bearer, ref.clubId, postId)
                    } else {
                        if (liked) likePost(bearer, postId) else unlikePost(bearer, postId)
                    }
                }

            override suspend fun setPostFavorited(sessionId: String, postId: String, ref: ClubPostRef?, favorited: Boolean) =
                communityAuthorized(sessionId) { bearer ->
                    if (ref != null) {
                        if (favorited) clubFavoritePost(bearer, ref.clubId, postId) else clubUnfavoritePost(bearer, ref.clubId, postId)
                    } else {
                        if (favorited) favoritePost(bearer, postId) else unfavoritePost(bearer, postId)
                    }
                }

            override suspend fun myFavorites(sessionId: String) = communityAuthorized(sessionId) { api.myFavorites(it) }

            override suspend fun commentLikes(sessionId: String, postId: String) =
                sessions.authorized(sessionId) { api.commentLikes(it, postId) }

            override suspend fun deleteComment(sessionId: String, postId: String, commentId: String) =
                communityAuthorized(sessionId) { api.deleteComment(it, postId, commentId) }

            override suspend fun reportComment(sessionId: String, postId: String, commentId: String, request: CreateReportRequest) =
                communityAuthorized(sessionId) { api.reportComment(it, postId, commentId, request) }

            override suspend fun setAnswer(sessionId: String, postId: String, commentId: String?) =
                communityAuthorized(sessionId) { if (commentId == null) unacceptAnswer(it, postId) else acceptAnswer(it, postId, commentId) }

            override suspend fun setCommentLiked(sessionId: String, postId: String, commentId: String, liked: Boolean) =
                communityAuthorized(sessionId) { if (liked) likeComment(it, postId, commentId) else unlikeComment(it, postId, commentId) }

            override suspend fun deletePost(sessionId: String, postId: String) =
                communityAuthorized(sessionId) { api.deletePost(it, postId) }

            override suspend fun updatePost(sessionId: String, postId: String, request: UpdatePostRequest) =
                communityAuthorized(sessionId) { api.updatePost(it, postId, request) }

            override suspend fun updateComment(sessionId: String, postId: String, commentId: String, request: UpdateCommentRequest) =
                communityAuthorized(sessionId) { api.updateComment(it, postId, commentId, request) }

            override suspend fun createComment(sessionId: String, postId: String, ref: ClubPostRef?, request: CreateCommentRequest) =
                communityAuthorized(sessionId) { bearer ->
                    if (ref == null) createComment(bearer, postId, request) else createClubComment(bearer, ref.clubId, postId, request)
                }

            override suspend fun createPost(sessionId: String, request: CreatePostRequest) =
                communityAuthorized(sessionId) { api.createPost(it, request) }

            override suspend fun reportPost(sessionId: String, postId: String, clubId: String?, request: CreateReportRequest) =
                communityAuthorized(sessionId) { bearer ->
                    if (clubId == null) reportPost(bearer, postId, request) else clubReportPost(bearer, clubId, postId, request)
                }

            override suspend fun myPosts(sessionId: String) = communityAuthorized(sessionId) { api.myPosts(it) }

            override suspend fun submitAppeal(sessionId: String, postId: String, request: CreateAppealRequest) {
                communityAuthorized(sessionId) { api.submitAppeal(it, postId, request) }
            }

            override suspend fun recordRead(sessionId: String, postId: String, request: RecordPostReadRequest) =
                sessions.authorized(sessionId) { api.recordCommunityRead(it, postId, request) }
        },
        session = { mutableState.value.session },
        isPreview = { mutableState.value.previewMode },
        onFailure = ::handleFailure,
        onClearError = { mutableState.update { it.copy(error = null) } },
        onNotice = { notice, clearError ->
            mutableState.update { it.copy(notice = notice, error = if (clearError) null else it.error) }
        },
        onStaffChanged = staff::onStaffChanged,
        onBackgroundError = { message, error -> Log.d(TAG, "$message：${error.javaClass.simpleName}") },
        scope = viewModelScope,
    )

    val notices: NoticeLevelController = NoticeLevelController(
        remote = object : NoticeLevelRemote {
            override suspend fun myLevel(sessionId: String) = sessions.authorized(sessionId, api::myLevel)

            override suspend fun setGrowthOptOut(sessionId: String, optedOut: Boolean) {
                // 字段名沿用后端 GrowthOptOutBody，见 TongluApi 的接口注释。
                sessions.authorized(sessionId) { api.setGrowthOptOut(it, mapOf("optedOut" to optedOut)) }
            }

            override suspend fun notices(sessionId: String) = sessions.authorized(sessionId) { api.notices(it) }

            override suspend fun readNotice(sessionId: String, id: String) {
                sessions.authorized(sessionId) { api.readNotice(it, id) }
            }
        },
        session = { mutableState.value.session },
        onFailure = ::handleFailure,
        onGrowthOptOut = learning::setLocalGrowthOptOut,
        clock = Instant::now,
        scope = viewModelScope,
    )

    val schedule = ScheduleController(
        scheduleStorage = { owner ->
            val local = ScheduleStore(application, owner)
            object : ScheduleStorage {
                override var termStart: String?
                    get() = local.termStart
                    set(value) { local.termStart = value }
                override var lastImportLabel: String?
                    get() = local.lastImportLabel
                    set(value) { local.lastImportLabel = value }

                override fun applyPeriodTable() = local.applyPeriodTable()
                override suspend fun saveCourses(courses: List<CourseDto>) = local.saveCourses(courses)
                override suspend fun clearAllOwners() = local.clearAllOwners()

                override suspend fun applyImportedMetadata(metadata: ExternalSchedule) {
                    val editor = application.getSharedPreferences("tonglu_schedule", android.content.Context.MODE_PRIVATE).edit()
                    metadata.termStart?.let { editor.putString("term_start", it) }
                    if (metadata.periods.isNotEmpty()) {
                        editor.putString("period_table", com.google.gson.Gson().toJson(metadata.periods))
                        editor.putString("period_table_source", "课表文件导入")
                    }
                    val saved = withContext(Dispatchers.IO) { editor.commit() }
                    check(saved) { "课程已保存，但开学日期/作息保存失败，请重试导入" }
                }
            }
        },
        scoreStorage = { owner ->
            val local = ScoreStore(application, owner)
            object : ScoreStorage {
                override var lastImport: String?
                    get() = local.lastImport
                    set(value) { local.lastImport = value }
                override var studentName: String?
                    get() = local.studentName
                    set(value) { local.studentName = value }
                override var source: String?
                    get() = local.source
                    set(value) { local.source = value }

                override suspend fun save(scores: List<ScoreRecord>) = local.save(scores)
                override suspend fun clear() = local.clear()
                override suspend fun clearAllOwners() = local.clearAllOwners()
            }
        },
        snapshot = AcademicRepository.get(application)::snapshot,
        observe = AcademicRepository.get(application)::observe,
        sync = object : ScheduleSync {
            private fun prefs() = application.getSharedPreferences("academic-sync-consent", android.content.Context.MODE_PRIVATE)

            override fun enabled(key: String) = prefs().getBoolean(key, true)
            override fun setEnabled(key: String, enabled: Boolean) {
                prefs().edit().putBoolean(key, enabled).apply()
            }

            override suspend fun get(sessionId: String) =
                sessions.authorized(sessionId) { api.getProfile(it) }

            override suspend fun put(sessionId: String, request: PutProfileRequest) =
                sessions.authorized(sessionId) { api.putProfile(it, request) }
        },
        recoverMetadata = { withContext(Dispatchers.IO) { ScheduleMetadata.recover(application) } },
        rescheduleReminders = { ClassReminder.scheduleAllAsync(application) },
        owner = { ownerKey() },
        session = { mutableState.value.session },
        isPreview = { mutableState.value.previewMode },
        isBusy = { mutableState.value.busy },
        onBusy = { busy -> mutableState.update { if (busy) it.copy(busy = true, error = null) else it.copy(busy = false) } },
        onError = ::handleFailure,
        onNotice = { notice, clearError ->
            mutableState.update { it.copy(notice = notice, error = if (clearError) null else it.error) }
        },
        onBackgroundError = { Log.w(TAG, "课表或成绩后台任务失败：" + it.javaClass.simpleName) },
        clock = System::currentTimeMillis,
        scope = viewModelScope,
    )

    init {
        viewModelScope.launch {
            val session = try { sessions.restore() }
            catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(error = "登录状态读取失败，请重新登录。课表等本机数据都还在") }
                null
            }
            val owner = ownerKey(session)
            mutableLaunchOwner.value = owner
            runCatching {
                schedule.load(owner)
                claimGuestBanks(owner)
                mutableState.update { it.copy(ready = true, session = session, previewMode = session == null) }
                if (session != null) { refreshAll(); identity.loadCampusIdentity(); schedule.syncProfileFromCloud(); learning.syncReadingFromCloud(); learning.syncPracticeFromCloud(); learning.syncPracticeEvents() }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                mutableState.update { it.copy(ready = true, session = session,
                    error = "本机数据未能载入，原始数据已保留：${error.toFriendlyMessage()}") }
            }
        }
    }

    private suspend fun claimGuestBanks(owner: String) {
        if (owner == SessionStore.LOCAL_OWNER) return
        try {
            cn.tonglu.app.data.coursebank.CourseBankStore(getApplication(), owner).claimGuest()
        } catch (e: java.io.IOException) {
            android.util.Log.w("CourseBank", "访客题库并入失败，保留未并入的数据", e)
        }
    }

    suspend fun registrationSlider(): CaptchaDto = api.slider()
    suspend fun registrationCaptcha(): CaptchaDto = api.captcha()
    suspend fun sendRegistrationCode(email: String, captchaId: String, answer: String): EmailCodeResponse =
        api.registerCode(RegisterCodeRequest(email, captchaId, answer), registrationInstallId(getApplication<Application>()))

    suspend fun sendPasswordResetCode(email: String, captchaId: String, answer: String): ResetCodeResponse =
        api.requestResetCode(RegisterCodeRequest(email, captchaId, answer))

    suspend fun resetPassword(email: String, code: String, newPassword: String) =
        api.resetPassword(ResetPasswordRequest(email, code, newPassword))

    /** 已登录时用邮箱重设密码。服务端会让全部登录失效，本机也随之退出，再用新密码登录。 */
    suspend fun resetOwnPassword(email: String, code: String, newPassword: String) {
        val sessionId = mutableState.value.session?.sessionId
        resetPassword(email, code, newPassword)
        if (sessionId != null) expireSession(sessionId, "密码已重置，请使用新密码登录")
    }

    suspend fun changePassword(sessionId: String, oldPassword: String, newPassword: String) {
        try {
            sessions.authorized(sessionId) { api.changePassword(it, ChangePasswordRequest(oldPassword, newPassword)) }
            // 服务端已清除 mustChangePassword；本地同步清掉，否则强制改密界面不会退出。
            sessions.markPasswordChanged(sessionId)
        } catch (error: SessionExpiredException) {
            expireSession(error.sessionId)
            throw error
        }
    }

    /**
     * 注册表单里的用户名可用性查询（匿名）。
     *
     * 与 [checkUsernameAvailability] 的区别：那个服务于**登录后的改名引导**，
     * 结论写进 `AppUiState.usernamePrompt`；这个服务于**注册表单**，
     * 由界面自己持有状态并做防抖 —— 注册表单的校验结果不该进全局状态，
     * 否则用户中途退出注册页，那份结论还会挂在那儿。
     */
    suspend fun checkUsername(raw: String): UsernameAvailableDto =
        api.usernameAvailable(UsernamePolicy.normalize(raw))

    fun authenticate(
        username: String,
        password: String,
        displayName: String,
        register: Boolean,
        acceptedTerms: Boolean,
        emailCode: String = "",
        newUsername: String = "",
    ) {
        if (authJob?.isActive == true || logoutJob?.isActive == true) return
        accountAction++
        authJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = true, error = null) }
            // ⚠️ 这里必须在 runCatching **外面**声明：`response` 是 runCatching 块内的局部变量，
            //    在 `.onSuccess {}` 里根本看不见（编译期就报 Unresolved reference）。
            //    上一版把它直接写进 onSuccess，编译器第一次就拦住了。
            var needsRename: UsernamePromptState? = null
            var loginStage = "request"
            var issuedResponse: AuthResponse? = null
            runCatching {
                // 用命名参数：这个 DTO 字段多且顺序在演进，位置传参会静默错位
                // （上一版就是把 displayName 传进了 username 的位置）。
                val response = if (register) api.registerEmail(
                    RegisterEmailRequest(
                        email = username,
                        code = emailCode,
                        password = password,
                        username = newUsername.trim().takeIf { it.isNotBlank() },
                        displayName = displayName.takeIf { it.isNotBlank() },
                        acceptedTerms = acceptedTerms,
                    ),
                ) else api.login(LoginRequest(username, username, password))
                issuedResponse = response
                loginStage = "response"
                // 老用户（用户名还是自动派生的）弹一次改名引导。
                // **不阻塞登录**：先把人放进主界面，弹窗只是提示。
                if (response.needsUsername) {
                    needsRename = UsernamePromptState(
                        suggested = response.suggestedUsername ?: response.user.username,
                        legacy = response.legacyUsername ?: response.user.username,
                    )
                }
                loginStage = "save-session"
                sessions.signIn(response).also { issuedResponse = null }
            }.onSuccess { session ->
                claimGuestBanks(ownerKey(session))
                if (mutableState.value.session?.sessionId != session.sessionId) {
                    community.reset()
                    clubs.reset()
                    staff.reset()
                }
                identity.reset()
                mutableState.update {
                    it.copy(
                        session = session, previewMode = false, busy = false, error = null,
                        usernamePrompt = needsRename,
                    )
                }
                // 读取当前身份本机课表与成绩。
                schedule.switchOwner(ownerKey(session))
                // 登录后拉一次云端档案：本机这个身份桶是空的（换机 / 首次登录）就恢复，
                // 否则保留本机。只记版本号，变更时再整包推上去。
                schedule.syncProfileFromCloud()
                // 换机场景：这台设备上这个身份桶可能是空的，云端的进度 / 书签 / 笔记要拉回来
                learning.syncReadingFromCloud()
                // 作答记录同一场景：本机没做过题才从云端恢复（本机有记录就不动，见 syncPracticeFromCloud）
                learning.syncPracticeFromCloud()
                // B6：再走一轮**增量**（合流两台设备各自做的题，不覆盖任何一边）
                learning.syncPracticeEvents()
                ClassReminder.scheduleAllAsync(getApplication())
                refreshAll()
                identity.loadCampusIdentity()
                // 登录后按原顺序预取等级与通知。
                runCatching { notices.loadMyLevel() }
                runCatching { notices.loadNotices() }
                // 把登录前（或上个会话）攒下的学习累计补交上去。
                // 放在登录后：未登录时没有可用的 bearer，记下来的量只能在登录后送。
                learning.flushLearnReport()
            }.onFailure { error ->
                // A successful server login must not leave a ghost device if local storage fails.
                issuedResponse?.refreshToken?.takeIf { it.isNotBlank() }?.let { raw ->
                    withContext(NonCancellable) {
                        withTimeoutOrNull(2_000) {
                            try { api.logout(LogoutRequest(raw)) }
                            catch (cleanup: Exception) {
                                if (cleanup is CancellationException) throw cleanup
                                Log.w("TongluAuth", "未完成登录的会话回收失败：${cleanup::class.java.simpleName}")
                            }
                        }
                    }
                }
                Log.w("TongluAuth", "登录失败 stage=$loginStage type=${error::class.java.simpleName}")
                if (error is CancellationException) throw error
                val reason = if (error.message.isNullOrBlank() && error !is retrofit2.HttpException) {
                    when (loginStage) {
                        "save-session" -> "账号验证成功，但本机无法保存登录状态，请解锁设备后重试"
                        "response" -> "登录响应不完整，请稍后重试"
                        else -> "登录请求未完成，请检查网络后重试"
                    }
                } else error.toFriendlyMessage()
                mutableState.update { it.copy(busy = false, error = reason) }
            }
        }
    }

    /**
     * 改名引导里的实时可用性查询。
     *
     * 调用方（UI）负责**防抖**：这个口后端额度是 20 次/分，每敲一个字符发一次会立刻打爆，
     * 用户会看到「服务暂时不可用」——而他只是在取名字。
     * 这里先过一遍**本地纯规则**，格式就不合法直接返回，连请求都不发。
     */
    fun checkUsernameAvailability(raw: String) {
        val prompt = mutableState.value.usernamePrompt ?: return
        val name = UsernamePolicy.normalize(raw)
        val fmt = UsernamePolicy.checkFormat(name)
        if (fmt != UsernamePolicy.CODE_OK) {
            // 格式问题本地就能定论，不必联网（也就不会消耗那 20 次/分的额度）
            mutableState.update {
                it.copy(usernamePrompt = prompt.copy(
                    checking = false, available = false, error = UsernamePolicy.messageFor(fmt)))
            }
            return
        }
        mutableState.update {
            it.copy(usernamePrompt = prompt.copy(checking = true, available = null, error = null))
        }
        viewModelScope.launch {
            runCatching { api.usernameAvailable(name) }
                .onSuccess { r ->
                    mutableState.update { st ->
                        val p = st.usernamePrompt ?: return@update st
                        st.copy(usernamePrompt = p.copy(
                            checking = false, available = r.available,
                            error = if (r.available) null else r.message))
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    mutableState.update { st ->
                        val p = st.usernamePrompt ?: return@update st
                        // 网络失败不能把输入框标成「不可用」——那会让用户白改一个本来能用的名字
                        st.copy(usernamePrompt = p.copy(checking = false, available = null, error = null))
                    }
                }
        }
    }

    /** 提交改名。成功后就地关掉引导，并把本地会话里的 username 一起换掉。 */
    fun submitUsername(raw: String, closeAfterSave: ((() -> Unit) -> Unit)? = null) {
        val session = mutableState.value.session ?: return
        val prompt = mutableState.value.usernamePrompt ?: return
        if (prompt.busy) return
        val name = UsernamePolicy.normalize(raw)
        val fmt = UsernamePolicy.checkFormat(name)
        if (fmt != UsernamePolicy.CODE_OK) {
            mutableState.update {
                it.copy(usernamePrompt = prompt.copy(error = UsernamePolicy.messageFor(fmt)))
            }
            return
        }
        mutableState.update { it.copy(usernamePrompt = prompt.copy(busy = true, error = null)) }
        viewModelScope.launch {
            // 走 sessions.authorized：它负责在 access token 过期时自动续期并重放，
            // 直接拼 "Bearer ${session.token}" 会在令牌过期时**永久失败**，
            // 而改名这种低频操作正好最容易踩到「很久没打开 App」的场景。
            runCatching { sessions.authorized(session.sessionId) { api.setUsername(it, SetUsernameRequest(name)) } }
                .onSuccess { user ->
                    // 🔴 必须同步本地会话：access token 里的 username 是签发时的快照，不会自己变
                    val updated = runCatching { sessions.rename(session.sessionId, user) }.getOrNull()
                    mutableState.update {
                        it.copy(
                            session = updated ?: it.session,
                            usernamePrompt = if (closeAfterSave == null) null else it.usernamePrompt,
                            notice = "用户名已改为 @${user.username}",
                        )
                    }
                    if (closeAfterSave != null && mutableState.value.usernamePrompt?.busy == true) {
                        closeAfterSave {
                            mutableState.update {
                                if (it.session?.sessionId == session.sessionId) it.copy(usernamePrompt = null) else it
                            }
                        }
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    mutableState.update { st ->
                        val p = st.usernamePrompt ?: return@update st
                        val msg = if (e is retrofit2.HttpException && e.code() == 409) {
                            UsernamePolicy.MSG_TAKEN
                        } else e.toFriendlyMessage()
                        st.copy(usernamePrompt = p.copy(busy = false, available = false, error = msg))
                    }
                }
        }
    }

    /**
     * 关掉改名引导。
     *
     * `persist = true` 表示用户点的是「保留当前用户名」—— 调一次 skip-prompt 记下来，
     * 之后不再打扰。只是关掉（persist=false）的话下次登录还会弹，
     * 因为服务端那边「问过没有」仍然是 null。
     */
    fun dismissUsernamePrompt(persist: Boolean) {
        val session = mutableState.value.session
        mutableState.update { it.copy(usernamePrompt = null) }
        if (!persist || session == null) return
        viewModelScope.launch { runCatching { sessions.authorized(session.sessionId) { api.skipUsernamePrompt(it) } } }
    }

    // ── PC 扫码登录 ──────────────────────────────────────────────────────

    /**
     * 读扫码会话信息（确认页展示）。走 sessions.authorized：用户可能很久没开 App，
     * access token 已过期，直接拼 Bearer 会在这一下 401。
     */
    suspend fun qrLoginTicket(rawToken: String): Result<QrTicketDto> {
        val session = mutableState.value.session
            ?: return Result.failure(IllegalStateException("未登录"))
        return runCatching { sessions.authorized(session.sessionId) { api.qrTicket(it, rawToken) } }
    }

    /** 确认授权该电脑登录。后端 CAS：重复确认/过期都 400。 */
    suspend fun qrLoginConfirm(rawToken: String): Result<Unit> {
        val session = mutableState.value.session
            ?: return Result.failure(IllegalStateException("未登录"))
        return runCatching {
            sessions.authorized(session.sessionId) { api.qrConfirm(it, QrTokenRequest(rawToken)) }
            Unit
        }
    }

    fun uploadAvatar(uri: android.net.Uri) {
        val session = mutableState.value.session ?: return
        if (mutableState.value.busy) return
        viewModelScope.launch {
            mutableState.update { it.copy(busy = true, error = null) }
            try {
                val image = avatarPart(getApplication(), uri)
                val user = sessions.authorized(session.sessionId) { api.avatar(it, image) }
                sessions.updateProfile(session.sessionId, user)
                mutableState.update { it.copy(busy = false, notice = "头像已更新") }
                refreshAll()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                handleFailure(error, session.sessionId)
            }
        }
    }

    /**
     * 修改昵称（账号设置页）。成功后本地会话同步新名字 —— 界面（我的页头部、
     * 帖子作者名等）立即生效，不用等 refreshAll。
     */
    fun setDisplayName(name: String) {
        val session = mutableState.value.session ?: return
        if (mutableState.value.busy) return
        viewModelScope.launch {
            mutableState.update { it.copy(busy = true, error = null) }
            try {
                val user = sessions.authorized(session.sessionId) {
                    api.setDisplayName(it, SetDisplayNameRequest(name.trim()))
                }
                sessions.updateProfile(session.sessionId, user)
                mutableState.update { it.copy(busy = false, notice = "昵称已更新") }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                handleFailure(error, session.sessionId)
            }
        }
    }

    fun refreshAll() {
        if (mutableState.value.previewMode) return
        val session = mutableState.value.session ?: return
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            mutableState.update { it.copy(busy = true, error = null) }
            try {
                // M0 仅刷新账号资料，不再让社区列表请求影响校园工具与学习主路径。
                val profile = sessions.authorized(session.sessionId) { api.profile(it) }
                if (mutableState.value.session?.sessionId == session.sessionId) {
                    sessions.updateProfile(session.sessionId, profile)
                }
            } catch (error: Throwable) {
                handleFailure(error, session.sessionId)
            } finally {
                if (mutableState.value.session?.sessionId == session.sessionId) {
                    mutableState.update { it.copy(busy = false) }
                }
            }
        }
    }

    fun enterPreview() {
        // 游客继续使用自己的本机课表与学习数据；不请求或注入社区示例。
        mutableState.update { it.copy(previewMode = true, error = null, notice = null) }
    }

    /**
     * 退出登录。
     * @param clearSchedule 是否把本机这份数据（全部身份桶里的课表缓存与成绩存档）一起删掉。
     *   🔴 界面上**默认不勾选**（`ProfileScreen` 的 `clearScheduleOnLogout = false`）——
     *   A30 事故就是因为它曾经默认 true，一次「没看清就点确认」清掉了本机 20 门课 / 61 条成绩。
     *   **删除必须由用户明确选择**，这里只是被动接收那个选择结果。
     */
    fun logout(clearSchedule: Boolean = false) {
      if (logoutJob?.isActive == true) return
      val session = mutableState.value.session ?: return
      val action = ++accountAction
      authJob?.cancel()
      refreshJob?.cancel()
      logoutJob = viewModelScope.launch { schedule.withAcademicLock {
       mutableState.update { it.copy(busy = true, error = null) }
       runCatching {
        if (clearSchedule) {
            // 必须在 store.clear() 之前做：清完 session 后 ownerKey 会退回 local，就找不到刚那份数据了。
            // 用 clearAllOwners 而不是 clearCourses：勾选的语义是「这台设备上不留痕迹」，
            // 只清当前这一桶的话，以前登录过的账号还会留在本机。
            schedule.clearAllOwners()
        }
        // 先撤销本机登录态，网络断开时也能退出；撤销服务端令牌在后台完成。
        // 刷新失败可能已清除同一次登录态；退出仍应完成，不能停留在 busy 状态。
        val revoked = sessions.clear(session.sessionId) ?: session
        // 竞赛订阅是跟着账号的，退出后内存里那份必须清掉 ——
        // 否则下一个登录的人会先看到上一个人的日程（订阅列表请求还没回来的那一两秒）。
        cn.tonglu.app.data.competition.CompetitionSubscriptionStore.get(getApplication()).clear()
        withContext(Dispatchers.IO) { runCatching { ClassReminder.cancelAll(getApplication<Application>()) } }
        schedule.resetOwner()
        learning.reset()
        community.reset()
        clubs.reset()
        notices.reset()
        identity.reset()
        staff.reset()
        mutableState.value = AppUiState(ready = true)
        revoked.refreshToken?.let { token ->
            viewModelScope.launch {
                val confirmed = try {
                    withTimeoutOrNull(5_000) { api.logout(LogoutRequest(token)); true } == true
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    false
                }
                if (!confirmed && accountAction == action) mutableState.update {
                    it.copy(error = "已退出本机，服务器退出尚未确认。")
                }
            }
        }
       }.onFailure { error -> if (error is CancellationException) throw error else handleFailure(error) }
      } }
    }

    fun dismissMessages() = mutableState.update { it.copy(error = null, notice = null) }

    /** 轻提示（走现有 snackbar 管子）；不覆盖真正的错误信息。 */
    fun showNotice(message: String) = mutableState.update { it.copy(notice = message) }

    fun openLogin() {
        mutableState.update { it.openLoginPage(fromQuizFloor = false) }
    }

    /** 从刷题室点「去登录」：登录或取消登录返回主界面后回到刷题室（#142）。 */
    fun openLoginFromQuizFloor() {
        mutableState.update { it.openLoginPage(fromQuizFloor = true) }
    }

    /** 消费一次性「登录后回刷题室」标记。 */
    fun consumeReturnToQuizFloor(): Boolean {
        var taken = false
        mutableState.update { current ->
            val (next, consumed) = current.consumeQuizReturn()
            taken = consumed
            next
        }
        return taken
    }

    /** 用户放弃选学校时清掉「登录后回刷题室」标记。 */
    fun dismissReturnToQuizFloor() {
        mutableState.update { it.copy(returnToQuizFloor = false) }
    }

    /**
     * 按返回键从登录页**退回主界面**。
     *
     * 🔴 为什么必须自己接：主界面和登录页**不是 Navigation 的两个目的地**，而是
     * `TongluApp` 里同一棵组合树的两个分支 ——
     * `state.session == null && !state.previewMode` 时它 `EmailLoginScreen(...)` 之后就
     * `return` 了，**主界面那整棵子树根本没组合**。于是系统返回栈里没有东西可弹，
     * BACK 会一路 finish 掉 MainActivity 直接回桌面（BUGS **S57**，
     * 用户原话：「点了一下返回就立马退到桌面了，按来说应该回到页面吧？」）。
     *
     * 而到登录页只有一条路：主界面 →「注册或登录」→ [openLogin]。
     * 所以返回键的正确语义就是「回到主界面」，由这里补上被提前 `return` 掉的那一步。
     *
     * 刻意**不复用 [enterPreview]**：后者会重新灌一遍演示数据并发一次帖子 / 社团请求，
     * 按个返回键就刷一遍列表是不必要的副作用。
     */
    fun backFromLogin() {
        mutableState.update { it.backToMainFromLogin() }
    }

    /** 记住主界面停留的标签（原因见 [AppUiState.lastMainTab]）。 */
    fun rememberMainTab(name: String) {
        if (mutableState.value.lastMainTab != name) {
            mutableState.update { it.copy(lastMainTab = name) }
        }
    }

    /**
     * 内置网盘：把「带令牌调后端」收在 ViewModel 里。
     *
     * 不把 `api` / `bearer` 漏给 UI 层 —— 令牌刷新（`sessions.authorized`）是本类的职责，
     * 界面只关心「拿到数据」或「失败原因」。未登录 / 预览模式直接回调错误，不发请求。
     */
    fun netdiskCall(onError: (String) -> Unit, block: suspend (TongluApi, String) -> Unit) {
        if (mutableState.value.previewMode) {
            onError("预览模式用不了网盘")
            return
        }
        val session = mutableState.value.session ?: run {
            onError("请先登录后再使用网盘")
            return
        }
        viewModelScope.launch {
            try {
                sessions.authorized(session.sessionId) { bearer -> block(api, bearer) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                onError(netdiskErrorMessage(error))
            }
        }
    }

    /**
     * 后端把这些情况都写在响应体的 `message` 里（未开放 503 / 需要等级 403 / 单个太大 413 /
     * 空间满 409），**原样透给用户**比「操作失败」有用得多。
     */
    private fun netdiskErrorMessage(error: Throwable): String {
        if (error is retrofit2.HttpException) {
            val text = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            val message = text?.let {
                runCatching {
                    val root = com.google.gson.JsonParser.parseString(it).asJsonObject
                    root.get("message")?.takeIf { m -> m.isJsonPrimitive }?.asString
                }.getOrNull()
            }
            return message ?: "网盘请求失败（${error.code()}）"
        }
        if (error is java.io.IOException) return "网络不通，稍后再试"
        return error.message ?: "网盘操作失败"
    }

    private fun handleFailure(error: Throwable, sessionId: String? = null) {
        if (error is CancellationException) throw error
        if (sessionId != null && mutableState.value.session?.sessionId != sessionId) return
        if (error is SessionExpiredException) {
            expireSession(error.sessionId)
            return
        }
        mutableState.update { it.copy(busy = false, error = error.toFriendlyMessage()) }
    }

    /** 令牌失效：清掉登录态回登录页并说明原因。课表不动 —— 用户只是掉线，不是要删数据。 */
    private fun expireSession(sessionId: String, message: String = "登录已过期，请重新登录") {
        if (mutableState.value.session?.sessionId != sessionId) return
      refreshJob?.cancel()
        schedule.resetOwner(resetCloudVersion = false)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ClassReminder.cancelAll(getApplication<Application>()) }
        }
        community.reset()
        clubs.reset()
        notices.reset()
        identity.reset()
        staff.reset()
        mutableState.value = AppUiState(ready = true, error = message)
    }
}

/**
 * 全工程唯一的「异常 → 给用户看的话」映射。
 *
 * 改成 internal 是为了让 `data/competition` 也能用它 —— 各写一份的结果，
 * 就是同一个 400 在不同页面显示成三种说法。
 */
internal fun Throwable.toFriendlyMessage(): String = when (this) {
    is java.net.SocketTimeoutException -> "连接超时，请稍后重试。本机课表和成绩仍可使用。"
    is java.net.UnknownHostException, is java.net.ConnectException -> "暂时无法连接服务器。本机课表和成绩仍可使用。"
    // 其余网络异常（connection closed / unexpected end of stream / reset…）带的是网络库的英文原文，
    // 不能直接给用户看；应用自己抛的 IOException 写的是中文说明，照常显示。
    is java.io.IOException -> message?.takeIf { text -> text.any { it in '\u4e00'..'\u9fff' } }
        ?: "网络连接中断，请稍后重试。本机课表和成绩仍可使用。"
    is HttpException -> {
        val body = runCatching { response()?.errorBody()?.string() }.getOrNull()
        val message = runCatching {
            val json = JSONObject(body.orEmpty())
            val value = json.opt("message")
            when (value) {
                is org.json.JSONArray -> (0 until value.length()).joinToString("；") { value.optString(it) }
                is String -> value
                else -> null
            }
        }.getOrNull()
        message ?: if (code() == 429) "操作太频繁，请稍后再试" else "请求失败（${code()}）"
    }
    else -> if (message?.contains("Unable to resolve host", true) == true || message?.contains("failed to connect", true) == true) {
        "暂时无法连接服务器，请检查网络后重试。"
    } else message ?: "发生未知错误，请稍后重试。"
}

internal fun PostCommentDto.replyRejectionMessage(): String? =
    if (moderationState == "REJECTED") "回复未通过审核，请修改后再试" else null
