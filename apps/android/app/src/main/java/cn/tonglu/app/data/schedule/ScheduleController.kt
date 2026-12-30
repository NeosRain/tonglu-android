package cn.tonglu.app.data.schedule

import cn.tonglu.app.data.CourseDeletion
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.CreateCourseRequest
import cn.tonglu.app.data.ExternalSchedule
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ProfilePayload
import cn.tonglu.app.data.ProfilePutResponse
import cn.tonglu.app.data.ProfileSnapshotDto
import cn.tonglu.app.data.PutProfileRequest
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.ScoreRecord
import cn.tonglu.app.data.SessionExpiredException
import cn.tonglu.app.data.editedCourse
import cn.tonglu.app.data.local.AcademicSnapshot
import cn.tonglu.app.data.toFriendlyMessage
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

data class ScheduleUiState(
    val courses: List<CourseDto> = emptyList(),
    /** 未设置开学日期时为 null，课表按全部周次展示。 */
    val currentWeek: Int? = null,
    val termStart: String? = null,
    val lastImport: String? = null,
    /** 每次成功导入递增，供首页切回当前周。 */
    val scheduleImportRevision: Int = 0,
    val scores: List<ScoreRecord> = emptyList(),
    val lastScoreImport: String? = null,
    val scoreStudentName: String? = null,
    /** "demo" = 示例数据，"import" = 教务导入。 */
    val scoreSource: String? = null,
    val academicSyncSessionId: String? = null,
    val academicSyncStatus: String? = null,
)

interface ScheduleStorage {
    var termStart: String?
    var lastImportLabel: String?
    fun applyPeriodTable()
    suspend fun applyImportedMetadata(metadata: ExternalSchedule)
    suspend fun saveCourses(courses: List<CourseDto>)
    suspend fun clearAllOwners()
}

interface ScoreStorage {
    var lastImport: String?
    var studentName: String?
    var source: String?
    suspend fun save(scores: List<ScoreRecord>)
    suspend fun clear()
    suspend fun clearAllOwners()
}

interface ScheduleSync {
    fun enabled(key: String): Boolean
    fun setEnabled(key: String, enabled: Boolean)
    suspend fun get(sessionId: String): ProfileSnapshotDto
    suspend fun put(sessionId: String, request: PutProfileRequest): ProfilePutResponse
}

/** 本机课表、成绩以及跟随应用账号的换机同步。 */
class ScheduleController(
    private val scheduleStorage: (String) -> ScheduleStorage,
    private val scoreStorage: (String) -> ScoreStorage,
    private val snapshot: suspend (String) -> AcademicSnapshot,
    private val observe: (String) -> Flow<AcademicSnapshot>,
    private val sync: ScheduleSync,
    private val recoverMetadata: suspend () -> Unit,
    private val rescheduleReminders: () -> Unit,
    private val owner: () -> String,
    private val session: () -> LocalSession?,
    private val isPreview: () -> Boolean,
    private val isBusy: () -> Boolean,
    private val onBusy: (Boolean) -> Unit,
    private val onError: (Throwable, String?) -> Unit,
    private val onNotice: (message: String?, clearError: Boolean) -> Unit,
    private val onBackgroundError: (Throwable) -> Unit,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(ScheduleUiState())
    val state: StateFlow<ScheduleUiState> = mutableState.asStateFlow()
    private var localObserver: Job? = null
    private var courseClearRevision = 0
    private val academicMutex = Mutex()
    /** 同步统一先拿 profileMutex 再拿 academicMutex。本地变更只安排上传，不在锁内等待网络。 */
    private val profileMutex = Mutex()
    private var profileVersion = 0

    private val scheduleStore get() = scheduleStorage(owner())
    private val scoreStore get() = scoreStorage(owner())

    suspend fun load(owner: String) {
        val store = scheduleStorage(owner)
        val scores = scoreStorage(owner)
        runCatching { recoverMetadata() }.onFailure { error ->
            if (error is CancellationException) throw error
            onBackgroundError(error)
        }
        val data = snapshot(owner)
        updateFromLocal(data, store, scores)
        observeLocal(owner)
    }

    fun switchOwner(owner: String) {
        localObserver?.cancel()
        mutableState.update { it.copy(courses = emptyList(), scores = emptyList()) }
        reloadLocal(owner)
    }

    /** 退出或登录过期时复位界面，随后仍可按当前本机数据桶重读。 */
    internal fun resetOwner(resetCloudVersion: Boolean = true) {
        localObserver?.cancel()
        if (resetCloudVersion) profileVersion = 0
        mutableState.value = ScheduleUiState()
    }

    /** 退出时与课表、成绩写入共用同一把锁。 */
    internal suspend fun withAcademicLock(action: suspend () -> Unit) {
        academicMutex.withLock { action() }
    }

    internal suspend fun clearAllOwners() {
        scheduleStore.clearAllOwners()
        scoreStore.clearAllOwners()
    }

    /** 从本机备份恢复后重读课表和成绩。 */
    fun reloadLocal() = reloadLocal(owner())

    private fun reloadLocal(targetOwner: String) {
        scope.launch {
            runCatching {
                val store = scheduleStorage(targetOwner)
                store.applyPeriodTable()
                val scores = scoreStorage(targetOwner)
                val data = snapshot(targetOwner)
                if (owner() != targetOwner) return@launch
                updateFromLocal(data, store, scores)
                observeLocal(targetOwner)
            }.onFailure { reportFailure(it) }
        }
    }

    private fun updateFromLocal(data: AcademicSnapshot, store: ScheduleStorage, scores: ScoreStorage) {
        val termStart = store.termStart
        mutableState.update {
            it.copy(
                courses = data.courses,
                termStart = termStart,
                currentWeek = ScheduleText.weekOf(termStart, clock()),
                lastImport = store.lastImportLabel,
                scores = data.scores,
                lastScoreImport = scores.lastImport,
                scoreStudentName = scores.studentName,
                scoreSource = scores.source,
            )
        }
    }

    private fun observeLocal(observedOwner: String) {
        localObserver?.cancel()
        localObserver = scope.launch {
            try {
                observe(observedOwner).collect { data ->
                    if (owner() == observedOwner) mutableState.update {
                        it.copy(courses = data.courses, scores = data.scores)
                    }
                }
            } catch (error: Throwable) {
                reportFailure(error)
            }
        }
    }

    private fun reportFailure(error: Throwable, sessionId: String? = null) {
        if (error is CancellationException) throw error
        onError(error, sessionId)
    }

    /** 教务导入晚到的校历/作息已写入本机后刷新界面，不重复导入课程。 */
    fun refreshImportedMetadata() {
        scheduleStore.applyPeriodTable()
        updateTermStart(scheduleStore.termStart)
        rescheduleReminders()
    }

    /** 设置开学日期（第 1 周），随后重算当前教学周。 */
    fun setTermStart(value: String?) {
        scheduleStore.termStart = value
        updateTermStart(value)
        rescheduleReminders()
    }

    private fun updateTermStart(value: String?) {
        mutableState.update { it.copy(termStart = value, currentWeek = ScheduleText.weekOf(value, clock())) }
    }

    /** 跨天或跨周时重算；周次不变时保留首页手动选中的周。 */
    fun refreshWeek() {
        val week = ScheduleText.weekOf(mutableState.value.termStart, clock())
        if (mutableState.value.currentWeek != week) {
            mutableState.update { it.copy(currentWeek = week) }
        }
    }

    /** 教务导入整份课表，保留手动添加的课程。 */
    fun importCourses(courses: List<ParsedCourse>, replace: Boolean, metadata: ExternalSchedule? = null, onDone: (Boolean, String) -> Unit) {
        if (courses.isEmpty()) return onDone(false, "没有可导入的课程")
        scope.launch {
            academicMutex.withLock {
                runCatching {
                    val notice = "已导入 ${courses.courseCount()} 门课"
                    // 教务接口可能已带回第 1 周周一，导入时重新读取。
                    updateTermStart(scheduleStore.termStart)
                    val mapped = courses.map { it.toRequest().toLocalCourse() }
                    val existing = snapshot(owner()).courses
                    val merged = if (replace) existing.filter { it.source == "manual" } + mapped else existing + mapped
                    val unique = merged.distinctBy {
                        listOf(it.name.trim(), it.weekday, it.startPeriod, it.endPeriod, it.startWeek, it.endWeek,
                            it.weeks.sorted(), it.teacher, it.location, it.source)
                    }
                    applyCourses(unique, notice, sync = metadata == null)
                    if (metadata != null) {
                        scheduleStore.applyImportedMetadata(metadata)
                        refreshImportedMetadata()
                        pushProfile()
                    }
                    val store = scheduleStore
                    store.lastImportLabel = "教务导入 ${courses.courseCount()} 门课"
                    mutableState.update { it.copy(lastImport = store.lastImportLabel,
                        scheduleImportRevision = it.scheduleImportRevision + 1) }
                    onDone(true, notice)
                }.onFailure { error ->
                    reportFailure(error)
                    onDone(false, error.toFriendlyMessage())
                }
            }
        }
    }

    /** 按课程、学年学期和考试类型合并，新记录覆盖对应的旧记录。 */
    fun saveScores(records: List<ScoreRecord>, demo: Boolean = false, onDone: (Boolean, String) -> Unit) {
        if (records.isEmpty()) return onDone(false, "没有可保存的成绩")
        scope.launch {
            academicMutex.withLock {
                runCatching {
                    val store = scoreStore
                    val existing = if (store.source == "demo" && !demo) emptyList() else snapshot(owner()).scores
                    val merged = (existing + records).associateBy(::scoreKey).values.toList()
                    store.save(merged)
                    val source = if (demo) "demo" else "import"
                    val label = (if (demo) "示例数据 " else "教务导入 ") + "${merged.size} 条"
                    store.source = source
                    store.lastImport = label
                    mutableState.update { it.copy(scores = merged, lastScoreImport = label, scoreSource = source) }
                    val notice = "已保存 ${records.size} 条成绩记录"
                    onNotice(notice, true)
                    pushProfile()
                    onDone(true, notice)
                }.onFailure { error ->
                    reportFailure(error)
                    onDone(false, error.toFriendlyMessage())
                }
            }
        }
    }

    fun clearScores() {
        scope.launch {
            academicMutex.withLock {
                runCatching {
                    scoreStore.clear()
                    mutableState.update {
                        it.copy(scores = emptyList(), lastScoreImport = null, scoreStudentName = null, scoreSource = null)
                    }
                    onNotice("成绩记录已清空", false)
                    pushProfile()
                }.onFailure { reportFailure(it) }
            }
        }
    }

    private fun scoreKey(record: ScoreRecord): String =
        "${record.courseName.trim()}|${record.termCode.orEmpty()}|${record.examType.orEmpty()}"

    /** 记录教务导入读取的姓名，供成绩页展示。 */
    fun noteScoreStudent(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        scoreStore.studentName = trimmed
        mutableState.update { it.copy(scoreStudentName = trimmed) }
    }

    fun createCourse(request: CreateCourseRequest, onComplete: (Boolean) -> Unit) {
        scope.launch {
            academicMutex.withLock {
                runCatching {
                    applyCourses(snapshot(owner()).courses + request.copy(source = "manual").toLocalCourse(), "课程已添加")
                    onComplete(true)
                }.onFailure { error ->
                    reportFailure(error)
                    onComplete(false)
                }
            }
        }
    }

    fun rescheduleCourse(before: CourseDto, after: CourseDto, onComplete: (Boolean, String) -> Unit) {
        val expectedOwner = owner()
        scope.launch {
            academicMutex.withLock {
                try {
                    check(owner() == expectedOwner) { "账号已切换，请重新打开课表" }
                    val courses = snapshot(expectedOwner).courses
                    check(courses.firstOrNull { it.id == before.id } == before) { "课程已发生变化，请重新拖动" }
                    require(after.weekday in 1..7 && after.startPeriod in 1..after.endPeriod && after.endPeriod <= 30) { "课程节次无效" }
                    val updated = before.copy(weekday = after.weekday, startPeriod = after.startPeriod, endPeriod = after.endPeriod)
                    applyCourses(courses.map { if (it.id == before.id) updated else it }, "课程时间已调整")
                    onComplete(true, "课程时间已调整")
                } catch (error: Exception) {
                    reportFailure(error)
                    onComplete(false, error.message ?: "保存失败，请重试")
                }
            }
        }
    }

    fun updateCourse(before: CourseDto, request: CreateCourseRequest, onComplete: (Boolean, String) -> Unit) {
        val expectedOwner = owner()
        scope.launch {
            academicMutex.withLock {
                try {
                    check(owner() == expectedOwner) { "账号已切换，请重新打开课程" }
                    val courses = snapshot(expectedOwner).courses
                    check(courses.firstOrNull { it.id == before.id } == before) { "课程已发生变化，请重新打开后编辑" }
                    val updated = editedCourse(before, request)
                    applyCourses(courses.map { if (it.id == before.id) updated else it }, "课程已更新")
                    onComplete(true, "课程已更新")
                } catch (error: Exception) {
                    reportFailure(error)
                    onComplete(false, error.message ?: "保存失败，请重试")
                }
            }
        }
    }

    internal fun deleteCourse(deletion: CourseDeletion, onComplete: (Result<() -> Unit>) -> Unit) {
        val expectedOwner = owner()
        val sessionId = session()?.sessionId
        scope.launch {
            val result = academicMutex.withLock {
                runCatching {
                    val stored = snapshot(expectedOwner).courses
                    check(owner() == expectedOwner && session()?.sessionId == sessionId) { "账号已切换，请重新打开课表" }
                    val updated = checkNotNull(deletion.applyTo(stored)) { "课程已发生变化，请重新打开后删除" }
                    applyCourses(updated, notice = null)
                    val importRevision = mutableState.value.scheduleImportRevision
                    val clearRevision = courseClearRevision
                    val undo: () -> Unit = {
                        scope.launch {
                            academicMutex.withLock {
                                runCatching {
                                    val current = snapshot(expectedOwner).courses
                                    check(owner() == expectedOwner && session()?.sessionId == sessionId &&
                                        mutableState.value.scheduleImportRevision == importRevision && courseClearRevision == clearRevision
                                    ) { "课表已发生变化，无法撤销" }
                                    val restored = checkNotNull(deletion.undoIn(current)) { "课表已发生变化，无法撤销" }
                                    applyCourses(restored, "已撤销删除")
                                }.onFailure { reportFailure(it, sessionId) }
                            }
                        }
                    }
                    undo
                }
            }
            result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            onComplete(result)
        }
    }

    /** 清空当前身份的本机课表。 */
    fun clearCourses() {
        scope.launch {
            academicMutex.withLock {
                runCatching {
                    applyCourses(emptyList(), "课表已清空", clearImport = true)
                    courseClearRevision++
                }.onFailure { reportFailure(it) }
            }
        }
    }

    /** 课表变更依次写本机、更新界面、重排提醒，再按需同步。 */
    private suspend fun applyCourses(courses: List<CourseDto>, notice: String?, clearImport: Boolean = false, sync: Boolean = true) {
        val targetOwner = owner()
        val store = scheduleStorage(targetOwner)
        val sorted = courses.sortedWith(compareBy({ it.weekday }, { it.startPeriod }))
        store.saveCourses(sorted)
        if (clearImport) store.lastImportLabel = null
        if (owner() != targetOwner) return
        mutableState.update { it.copy(courses = sorted, lastImport = if (clearImport) null else it.lastImport) }
        onNotice(notice, true)
        rescheduleReminders()
        if (sync) pushProfile()
    }

    // ---------------------------------------------------------------- 换机同步（课表 / 成绩）

    /** 已登录时缺省开启，显式关闭后按应用账号记住设置。 */
    fun profileSyncEnabled(): Boolean {
        val key = syncPreferenceKey() ?: return false
        return sync.enabled(key)
    }

    fun setProfileSyncEnabled(enabled: Boolean) {
        val key = syncPreferenceKey() ?: return
        sync.setEnabled(key, enabled)
        if (enabled) pushProfile()
    }

    private fun syncPreferenceKey(): String? {
        val current = session()
        return current?.userId?.takeIf { it.isNotBlank() }
            ?: current?.username?.takeIf { it.isNotBlank() }
    }

    private fun canSyncProfile(sessionId: String): Boolean =
        session()?.sessionId == sessionId && profileSyncEnabled()

    /** 课程和成绩必须来自同一个 Room 事务。读取挂起期间，账号或同步许可可能已经变化。 */
    private suspend fun syncSnapshot(sessionId: String): AcademicSnapshot? {
        if (!canSyncProfile(sessionId)) return null
        val data = snapshot(owner())
        return data.takeIf { canSyncProfile(sessionId) }
    }

    /** 同步状态绑定会话，避免延迟结果显示给另一个账号。 */
    private fun reportAcademicSync(sessionId: String, message: String) {
        mutableState.update { current ->
            if (session()?.sessionId != sessionId) current
            else current.copy(academicSyncSessionId = sessionId, academicSyncStatus = message)
        }
    }

    /** 手动同步合并两端档案，云端写入成功后才更新本机。 */
    fun syncAcademicNow() {
        val sessionId = session()?.sessionId ?: return
        if (isBusy() || !profileSyncEnabled()) return
        scope.launch {
            onBusy(true)
            reportAcademicSync(sessionId, "正在同步课表与成绩…")
            try {
                profileMutex.withLock profile@{
                    academicMutex.withLock {
                        if (!canSyncProfile(sessionId)) return@profile
                        val cloud = sync.get(sessionId)
                        val local = syncSnapshot(sessionId) ?: return@profile
                        fun courseKey(c: CourseDto) = listOf(c.name, c.weekday, c.startPeriod, c.endPeriod, c.startWeek, c.endWeek, c.weeks.sorted(), c.location).joinToString("|")
                        val courses = (cloud.payload?.courses.orEmpty() + local.courses.filter { it.source != "demo" })
                            .associateBy(::courseKey).values.toList()
                        val scores = (cloud.payload?.scores.orEmpty() + if (scoreStore.source == "demo") emptyList() else local.scores)
                            .associateBy(::scoreKey).values.toList()
                        val payload = ProfilePayload(courses, scores, scheduleStore.termStart?.takeIf { it.isNotBlank() }
                            ?: cloud.payload?.termStart, clock().toString())
                        val saved = sync.put(sessionId, PutProfileRequest(cloud.version, payload))
                        if (!canSyncProfile(sessionId)) return@profile
                        profileVersion = saved.version
                        applyCourses(courses, "课表与成绩已同步", sync = false)
                        if (!saveSyncedScores(sessionId, scores, "账号同步 ${scores.size} 条")) return@profile
                        onNotice("课表与成绩已同步到当前账号", false)
                        reportAcademicSync(sessionId, "本次课表与成绩同步成功")
                    }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                reportAcademicSync(sessionId, if (error is HttpException && error.code() == 409) "其他设备有更新，本机数据已保留，请确认后重新同步"
                    else "本次同步未完成，本机数据已保留，请重试")
                reportFailure(error, sessionId)
            } finally {
                onBusy(false)
            }
        }
    }

    /** 开启换机同步时才拉取云端版本；本机课表和成绩都为空时才恢复。 */
    internal fun syncProfileFromCloud() {
        val sessionId = session()?.sessionId ?: return
        if (isPreview() || !profileSyncEnabled()) return
        scope.launch {
            runCatching {
                profileMutex.withLock {
                    if (!canSyncProfile(sessionId)) return@launch
                    val cloud = sync.get(sessionId)
                    if (!canSyncProfile(sessionId)) return@launch
                    profileVersion = cloud.version
                    val payload = cloud.payload ?: return@launch
                    if (cloud.version <= 0) return@launch
                    academicMutex.withLock {
                        val local = syncSnapshot(sessionId) ?: return@launch
                        if (local.courses.isNotEmpty() || local.scores.isNotEmpty()) return@launch
                        restoreProfile(sessionId, payload)
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (error is SessionExpiredException) reportFailure(error)
                else onBackgroundError(error)
            }
        }
    }

    private suspend fun restoreProfile(sessionId: String, payload: ProfilePayload) {
        payload.termStart?.takeIf { it.isNotBlank() }?.let(::setTermStart)
        payload.courses?.takeIf { it.isNotEmpty() }?.let { courses ->
            applyCourses(courses, "已从云端恢复 ${courses.size} 门课", sync = false)
        }
        payload.scores?.takeIf { it.isNotEmpty() }?.let { scores ->
            saveSyncedScores(sessionId, scores, "云端恢复 ${scores.size} 条")
        }
    }

    /** 课程保存期间可能切换账号。成绩和来源始终写同一账号，界面只接收本次会话的结果。 */
    private suspend fun saveSyncedScores(sessionId: String, scores: List<ScoreRecord>, label: String): Boolean {
        if (!canSyncProfile(sessionId)) return false
        val store = scoreStore
        store.save(scores)
        store.source = "import"
        store.lastImport = label
        if (!canSyncProfile(sessionId)) return false
        mutableState.update { it.copy(scores = scores, lastScoreImport = label, scoreSource = "import") }
        return true
    }

    // 成绩和来源标记分开保存。等本机写入全部完成后取档案，发请求前释放本机锁。
    private suspend fun uploadPayload(sessionId: String): ProfilePayload? = academicMutex.withLock {
        val local = syncSnapshot(sessionId) ?: return@withLock null
        ProfilePayload(
            courses = local.courses.filter { it.source != "demo" },
            scores = if (scoreStore.source == "demo") emptyList() else local.scores,
            termStart = scheduleStore.termStart,
            savedAt = clock().toString(),
        )
    }

    private fun pushProfile() {
        val sessionId = session()?.sessionId ?: return
        if (isPreview() || !profileSyncEnabled()) return
        scope.launch {
            profileMutex.withLock {
                if (!canSyncProfile(sessionId)) return@withLock
                reportAcademicSync(sessionId, "正在上传课表与成绩…")
                runCatching {
                    val payload = uploadPayload(sessionId) ?: return@withLock
                    val result = sync.put(sessionId, PutProfileRequest(baseVersion = profileVersion, payload = payload))
                    if (!canSyncProfile(sessionId)) return@withLock
                    profileVersion = result.version
                    reportAcademicSync(sessionId, "本次课表与成绩上传成功")
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    if (!canSyncProfile(sessionId)) return@withLock
                    val conflict = error is HttpException && error.code() == 409
                    reportAcademicSync(sessionId, if (conflict) "其他设备有更新，本机数据已保留，请确认后同步"
                        else "自动上传未完成，本机数据已保留，可立即重试")
                    when {
                        error is SessionExpiredException -> reportFailure(error)
                        conflict -> {
                            // 记录其他设备的新版本，等下次变更再上传。
                            runCatching {
                                val cloud = sync.get(sessionId)
                                if (!canSyncProfile(sessionId)) return@withLock
                                profileVersion = cloud.version
                            }.onFailure {
                                if (it is CancellationException) throw it
                                onBackgroundError(it)
                            }
                            onNotice("其他设备更新了课表或成绩，请在「我的」确认同步，本机数据已保留", false)
                        }
                        else -> onNotice("课表与成绩已保存在本机，云端同步失败，可在「我的」重试", false)
                    }
                }
            }
        }
    }
}

private fun CreateCourseRequest.toLocalCourse(): CourseDto = CourseDto(
    id = "local-${UUID.randomUUID()}", name = name, teacher = teacher, location = location,
    weekday = weekday, startPeriod = startPeriod, endPeriod = endPeriod,
    startWeek = startWeek, endWeek = endWeek, weeks = weeks, color = color, source = source,
)

/** 解析结果一条是一个上课时段，同一门课会有多条；给用户看的门数按课程名算（#119）。 */
internal fun List<ParsedCourse>.courseCount(): Int = distinctBy { it.name.trim() }.size
