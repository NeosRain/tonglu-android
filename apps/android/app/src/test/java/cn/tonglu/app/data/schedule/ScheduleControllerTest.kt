package cn.tonglu.app.data.schedule

import cn.tonglu.app.data.CourseDeleteScope
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.ExternalSchedule
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.ProfilePayload
import cn.tonglu.app.data.ProfilePutResponse
import cn.tonglu.app.data.ProfileSnapshotDto
import cn.tonglu.app.data.PutProfileRequest
import cn.tonglu.app.data.ScoreRecord
import cn.tonglu.app.data.deletion
import cn.tonglu.app.data.local.AcademicSnapshot
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleControllerTest {
    @Test fun `导入后晚到的作息会补上且不动课程`() = runTest {
        // 场景：课程保存后教务才返回作息和校历，刷新后生效且不再次导入（issue #062）
        val fixture = Fixture(this)
        val controller = fixture.controller
        controller.importCourses(listOf(parsed("数学")), replace = true) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        val courses = controller.state.value.courses
        fixture.termStart = "2026-09-07"
        fixture.firstPeriod = "08:15"
        controller.refreshImportedMetadata()

        assertEquals("08:15", fixture.activeFirstPeriod)
        assertEquals("2026-09-07", controller.state.value.termStart)
        assertEquals(3, controller.state.value.currentWeek)
        assertEquals(courses, controller.state.value.courses)
        assertEquals(1, controller.state.value.scheduleImportRevision)
    }

    @Test fun `test 切换账号后只显示新账号的课表和成绩`() = runTest {
        // 场景：甲有两门课及一条成绩，切换到乙，只应显示乙的一门课和空成绩（vm-split-schedule）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("数学"), course("英语")), listOf(ScoreRecord("数学")))
        fixture.seed("b", listOf(course("物理")))
        fixture.controller.load("a")
        assertEquals(2, fixture.controller.state.value.courses.size)
        assertEquals(1, fixture.controller.state.value.scores.size)

        fixture.session = account("b")
        fixture.controller.switchOwner("b")
        runCurrent()

        assertEquals(listOf("物理"), fixture.controller.state.value.courses.map { it.name })
        assertTrue(fixture.controller.state.value.scores.isEmpty())
    }

    @Test fun `test 退出登录后回到本机数据`() = runTest {
        // 场景：登录时已有账号及本机数据，退出且未勾选清空，界面复位并保留本机数据桶（vm-split-schedule）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("数学")), listOf(ScoreRecord("数学")))
        fixture.seed("local", listOf(course("英语")), listOf(ScoreRecord("英语")))
        fixture.controller.load("a")

        fixture.session = null
        fixture.controller.resetOwner()
        runCurrent()

        val state = fixture.controller.state.value
        assertTrue(state.courses.isEmpty())
        assertTrue(state.scores.isEmpty())
        assertNull(state.currentWeek)
        assertEquals(0, state.scheduleImportRevision)
        assertEquals(listOf("英语"), fixture.snapshot("local").courses.map { it.name })
        assertEquals(listOf("英语"), fixture.snapshot("local").scores.map { it.courseName })
        assertEquals(listOf("数学"), fixture.snapshot("a").courses.map { it.name })
        assertEquals(listOf("数学"), fixture.snapshot("a").scores.map { it.courseName })
    }

    @Test fun `test 导入相同门数的课表导入序号也加一`() = runTest {
        // 场景：连续两次导入相同的三门课，每次成功都应推进导入序号（vm-split-schedule）
        val controller = Fixture(this).controller
        val courses = listOf(parsed("数学"), parsed("英语"), parsed("物理"))
        assertEquals(0, controller.state.value.scheduleImportRevision)

        controller.importCourses(courses, replace = true) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        assertEquals(1, controller.state.value.scheduleImportRevision)
        assertEquals(3, controller.state.value.courses.size)

        controller.importCourses(courses, replace = true) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        assertEquals(2, controller.state.value.scheduleImportRevision)
        assertEquals(3, controller.state.value.courses.size)
    }

    @Test fun `test 设置开学日期后按日期重算当前周`() = runTest {
        // 场景：9 月 21 日设置 9 月 7 日开学，应为第 3 周，清掉日期后没有当前周（vm-split-schedule）
        val fixture = Fixture(this)
        val controller = fixture.controller
        controller.setTermStart("2026-09-07")
        assertEquals("2026-09-07", fixture.termStart)
        assertEquals(3, controller.state.value.currentWeek)

        controller.setTermStart(null)
        assertNull(fixture.termStart)
        assertNull(controller.state.value.currentWeek)
    }

    @Test fun `test 当前周没变时刷新周次不发新状态`() = runTest {
        // 场景：已有正确的当前周，同一天刷新两次，观察者只收到初始状态（vm-split-schedule）
        val controller = Fixture(this).controller
        controller.setTermStart("2026-09-07")
        val weeks = mutableListOf<Int?>()
        backgroundScope.launch { controller.state.collect { weeks += it.currentWeek } }
        runCurrent()

        controller.refreshWeek()
        runCurrent()
        controller.refreshWeek()
        runCurrent()

        assertEquals(listOf(3), weeks)
    }

    @Test fun `test 删除课程后课表又变了就不能撤销`() = runTest {
        // 场景：删除课程后又导入课表，旧撤销应提示课表已变化并保留导入结果（vm-split-schedule）
        val fixture = Fixture(this)
        val before = course("数学")
        fixture.seed("local", listOf(before))
        val controller = fixture.controller
        controller.load("local")
        lateinit var undo: () -> Unit
        controller.deleteCourse(before.deletion(CourseDeleteScope.AllWeeks, null)) { undo = it.getOrThrow() }
        runCurrent()
        assertTrue(controller.state.value.courses.isEmpty())

        controller.importCourses(listOf(parsed("英语")), replace = true) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        undo()
        runCurrent()

        assertEquals(listOf("课表已发生变化，无法撤销"), fixture.errors.map { it.message })
        assertEquals(listOf("英语"), controller.state.value.courses.map { it.name })
        assertEquals(listOf("英语"), fixture.snapshot("local").courses.map { it.name })
    }

    @Test fun `test 关闭云端档案同步后保存成绩不上传`() = runTest {
        // 场景：登录后关闭换机同步，保存成绩应只更新本机（vm-split-schedule）
        val fixture = Fixture(this, "a")
        val controller = fixture.controller
        assertTrue(controller.profileSyncEnabled())
        controller.setProfileSyncEnabled(false)
        controller.saveScores(listOf(ScoreRecord("数学", scoreText = "90"))) { ok, message -> assertTrue(message, ok) }
        runCurrent()

        assertEquals(listOf("90"), fixture.snapshot("a").scores.map { it.scoreText })
        assertEquals(false, fixture.sync.enabled("a"))
        assertTrue(fixture.sync.uploads.isEmpty())
    }

    @Test fun `test 关闭同步后登录不读取云端档案`() = runTest {
        // 场景：账号关闭换机同步后重新登录，本机数据桶为空也不读取或恢复云端档案（issue #004）
        val fixture = Fixture(this)
        fixture.sync.setEnabled("a", false)
        fixture.sync.cloud = ProfileSnapshotDto(4, ProfilePayload(courses = listOf(course("云端数学"))))
        fixture.session = account("a")
        fixture.controller.switchOwner("a")
        fixture.controller.syncProfileFromCloud()
        runCurrent()

        assertTrue(fixture.snapshot("a").courses.isEmpty())
        assertNull(fixture.sync.lastReadSession)
    }

    @Test fun `test 同步失败只报错不清空本机课表`() = runTest {
        // 场景：本机有两门课，手动同步上传失败，应报告异常并保留两门课（vm-split-schedule）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("数学"), course("英语")))
        fixture.sync.uploadError = IllegalStateException("同步请求失败")
        val controller = fixture.controller
        controller.load("a")

        controller.syncAcademicNow()
        runCurrent()

        assertEquals(listOf("同步请求失败"), fixture.errors.map { it.message })
        assertEquals("本次同步未完成，本机数据已保留，请重试", controller.state.value.academicSyncStatus)
        assertEquals(listOf("数学", "英语"), controller.state.value.courses.map { it.name })
        assertEquals(listOf("数学", "英语"), fixture.snapshot("a").courses.map { it.name })
    }

    @Test fun `自动上传的课表和成绩来自同一版档案`() = runTest {
        // 场景：本地读完后新数据整体替换了旧版，上传的课程与成绩仍应配套（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("数学")), listOf(ScoreRecord("数学", "90")))
        val read = fixture.holdSnapshot()
        fixture.controller.setProfileSyncEnabled(true)
        runCurrent()
        fixture.seed("a", listOf(course("英语")), listOf(ScoreRecord("英语", "85")))
        read.complete(Unit)
        runCurrent()

        val payload = fixture.sync.uploads.single().payload
        assertEquals(listOf("数学"), payload.courses?.map { it.name })
        assertEquals(listOf("数学" to "90"), payload.scores?.map { it.courseName to it.scoreText })
    }

    @Test fun `本机从只有成绩切换到只有课表时不会被误判为空`() = runTest {
        // 场景：恢复检查期间本机档案换成另一份非空数据，不能用云端记录覆盖它（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", emptyList(), listOf(ScoreRecord("数学", "90")))
        fixture.sync.cloud = ProfileSnapshotDto(7, ProfilePayload(listOf(course("云端数学")), termStart = "2026-09-07"))
        val read = fixture.holdSnapshot()
        fixture.controller.syncProfileFromCloud()
        runCurrent()
        fixture.seed("a", listOf(course("英语")))
        read.complete(Unit)
        runCurrent()

        assertEquals(listOf("英语"), fixture.snapshot("a").courses.map { it.name })
        assertNull(fixture.termStart)
        assertTrue(fixture.sync.uploads.isEmpty())
    }

    @Test fun `自动恢复检查期间切换账号不会把旧档案写给新账号`() = runTest {
        // 场景：甲的本机档案读取尚未返回时切换到乙，乙的课程、成绩与校历应原样保留（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("b", listOf(course("英语")), listOf(ScoreRecord("英语", "85")))
        fixture.sync.cloud = ProfileSnapshotDto(7, ProfilePayload(
            listOf(course("云端数学")), listOf(ScoreRecord("数学", "90")), "2026-09-07",
        ))
        val read = fixture.holdSnapshot()
        fixture.controller.syncProfileFromCloud()
        runCurrent()
        fixture.session = account("b")
        fixture.controller.switchOwner("b")
        read.complete(Unit)
        runCurrent()

        assertEquals(listOf("英语"), fixture.snapshot("b").courses.map { it.name })
        assertEquals(listOf("85"), fixture.snapshot("b").scores.map { it.scoreText })
        assertEquals(listOf("英语"), fixture.controller.state.value.courses.map { it.name })
        assertNull(fixture.termStart)
    }

    @Test fun `自动上传读取期间关闭同步后不再发送档案`() = runTest {
        // 场景：开启同步后在本地读完前关掉，尚未发出的上传应终止，原数据保留（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("物理")))
        val read = fixture.holdSnapshot()
        fixture.controller.setProfileSyncEnabled(true)
        runCurrent()
        fixture.controller.setProfileSyncEnabled(false)
        read.complete(Unit)
        runCurrent()

        assertTrue(fixture.sync.uploads.isEmpty())
        assertEquals(listOf("物理"), fixture.snapshot("a").courses.map { it.name })
        assertTrue(fixture.errors.isEmpty())
    }

    @Test fun `手动同步读取期间关闭同步不会提交合并结果`() = runTest {
        // 场景：手动合并等待读档时撤销许可，不应上传也不应落回本机（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("物理")))
        fixture.sync.cloud = ProfileSnapshotDto(7, ProfilePayload(listOf(course("云端数学"))))
        val read = fixture.holdSnapshot()
        fixture.controller.syncAcademicNow()
        runCurrent()
        fixture.controller.setProfileSyncEnabled(false)
        read.complete(Unit)
        runCurrent()

        assertTrue(fixture.sync.uploads.isEmpty())
        assertEquals(listOf("物理"), fixture.snapshot("a").courses.map { it.name })
    }

    @Test fun `空档案正常恢复后自动上传沿用云端版本`() = runTest {
        // 场景：新设备恢复云端课程与成绩再保存改动，版本和日期保留且示例记录不上传（issue #188）
        val fixture = Fixture(this, "a")
        fixture.sync.cloud = ProfileSnapshotDto(7, ProfilePayload(
            listOf(course("数学"), course("示例课").copy(source = "demo")),
            listOf(ScoreRecord("数学", "90")), "2026-09-07",
        ))
        fixture.controller.syncProfileFromCloud()
        runCurrent()
        assertEquals(listOf("数学", "示例课"), fixture.snapshot("a").courses.map { it.name })
        assertEquals(listOf("90"), fixture.snapshot("a").scores.map { it.scoreText })
        assertEquals("2026-09-07", fixture.termStart)
        assertTrue(fixture.sync.uploads.isEmpty())

        fixture.controller.saveScores(listOf(ScoreRecord("数学", "91"))) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        val upload = fixture.sync.uploads.single()
        assertEquals(7, upload.baseVersion)
        assertEquals("2026-09-07", upload.payload.termStart)
        assertEquals(listOf("数学"), upload.payload.courses?.map { it.name })
        assertEquals(listOf("91"), upload.payload.scores?.map { it.scoreText })
    }

    @Test fun `示例成绩保存中打开同步也不会把示例当成真实成绩`() = runTest {
        // 场景：示例成绩已写入但来源尚未标记时打开同步，所有上传都必须排除示例（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("英语")))
        fixture.controller.setProfileSyncEnabled(false)
        val saving = CompletableDeferred<Unit>()
        fixture.scoreSaved = saving
        fixture.controller.saveScores(listOf(ScoreRecord("示例", "95")), demo = true) { ok, message ->
            assertTrue(message, ok)
        }
        runCurrent()
        assertEquals(listOf("示例"), fixture.snapshot("a").scores.map { it.courseName })

        fixture.controller.setProfileSyncEnabled(true)
        runCurrent()
        saving.complete(Unit)
        runCurrent()

        assertTrue(fixture.sync.uploads.isNotEmpty())
        for (request in fixture.sync.uploads) {
            assertEquals(listOf("英语"), request.payload.courses?.map { it.name })
            assertEquals(emptyList<ScoreRecord>(), request.payload.scores)
        }
        assertEquals("demo", fixture.controller.state.value.scoreSource)
    }

    @Test fun `恢复课程落盘时切换账号不会把成绩或界面带到新账号`() = runTest {
        // 场景：甲的课程已经开始保存时切换到乙，不能把甲的课程显示在乙的界面或把成绩写入乙（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("b", listOf(course("英语")), listOf(ScoreRecord("英语", "85")))
        fixture.sync.cloud = ProfileSnapshotDto(7, ProfilePayload(
            listOf(course("数学")), listOf(ScoreRecord("数学", "90")),
        ))
        val saving = CompletableDeferred<Unit>()
        fixture.coursesSaved = saving
        fixture.controller.syncProfileFromCloud()
        runCurrent()
        assertEquals(listOf("数学"), fixture.snapshot("a").courses.map { it.name })

        fixture.session = account("b")
        fixture.controller.switchOwner("b")
        runCurrent()
        saving.complete(Unit)
        runCurrent()

        assertEquals(listOf("英语"), fixture.controller.state.value.courses.map { it.name })
        assertEquals(listOf("85"), fixture.controller.state.value.scores.map { it.scoreText })
        assertEquals(listOf("85"), fixture.snapshot("b").scores.map { it.scoreText })
    }

    @Test fun `手动同步保存成绩时切换账号不会覆盖新账号界面和来源`() = runTest {
        // 场景：甲的合并成绩刚写入就切换到乙，乙不应该看到甲的成绩、导入来源或同步完成状态（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("数学")), listOf(ScoreRecord("数学", "90")))
        fixture.seed("b", listOf(course("英语")), listOf(ScoreRecord("英语", "85")))
        val saving = CompletableDeferred<Unit>()
        fixture.scoreSaved = saving
        fixture.controller.syncAcademicNow()
        runCurrent()
        assertEquals(listOf("90"), fixture.sync.uploads.single().payload.scores?.map { it.scoreText })
        fixture.session = account("b")
        fixture.controller.switchOwner("b")
        runCurrent()
        saving.complete(Unit)
        runCurrent()

        assertEquals(listOf("85"), fixture.controller.state.value.scores.map { it.scoreText })
        fixture.controller.reloadLocal()
        runCurrent()
        assertNull(fixture.controller.state.value.scoreSource)
        assertNull(fixture.controller.state.value.lastScoreImport)
    }

    @Test fun `自动上传等待网络时仍可保存新成绩`() = runTest {
        // 场景：旧档案上传还在等待网络，新成绩先在本机生效，网络恢复后使用前次保存的版本（issue #188）
        val fixture = Fixture(this, "a")
        fixture.seed("a", listOf(course("英语")))
        val uploading = CompletableDeferred<Unit>()
        fixture.sync.uploading = uploading
        fixture.controller.setProfileSyncEnabled(true)
        runCurrent()
        assertEquals(emptyList<ScoreRecord>(), fixture.sync.uploads.single().payload.scores)

        fixture.controller.saveScores(listOf(ScoreRecord("英语", "85"))) { ok, message -> assertTrue(message, ok) }
        runCurrent()
        assertEquals(listOf("85"), fixture.snapshot("a").scores.map { it.scoreText })
        uploading.complete(Unit)
        runCurrent()

        val latest = fixture.sync.uploads.last()
        assertEquals(1, latest.baseVersion)
        assertEquals(listOf("85"), latest.payload.scores?.map { it.scoreText })
        assertEquals("本次课表与成绩上传成功", fixture.controller.state.value.academicSyncStatus)
    }

    private class Fixture(scope: TestScope, initialOwner: String? = null) {
        var session = initialOwner?.let(::account)
        var firstPeriod = "08:00"
        var activeFirstPeriod = firstPeriod
        var termStart: String? = null
        private val buckets = mutableMapOf<String, MutableStateFlow<AcademicSnapshot>>()
        private val schedules = mutableMapOf<String, ScheduleStorage>()
        private val scores = mutableMapOf<String, ScoreStorage>()
        private var snapshotReady: CompletableDeferred<Unit>? = null
        var coursesSaved: CompletableDeferred<Unit>? = null
        var scoreSaved: CompletableDeferred<Unit>? = null

        fun holdSnapshot() = CompletableDeferred<Unit>().also { snapshotReady = it }

        val errors = mutableListOf<Throwable>()
        val sync = FakeSync()
        private var busy = false
        val controller = ScheduleController(
            scheduleStorage = { owner ->
                schedules.getOrPut(owner) {
                    object : ScheduleStorage {
                        override var termStart: String?
                            get() = this@Fixture.termStart
                            set(value) { this@Fixture.termStart = value }
                        override var lastImportLabel: String? = null
                        override fun applyPeriodTable() { activeFirstPeriod = firstPeriod }
                        override suspend fun applyImportedMetadata(metadata: ExternalSchedule) = Unit
                        override suspend fun saveCourses(courses: List<CourseDto>) {
                            bucket(owner).value = snapshot(owner).copy(courses = courses)
                            coursesSaved?.await()
                        }
                        override suspend fun clearAllOwners() {
                            buckets.values.forEach { it.value = it.value.copy(courses = emptyList()) }
                        }
                    }
                }
            },
            scoreStorage = { owner ->
                scores.getOrPut(owner) {
                    object : ScoreStorage {
                        override var lastImport: String? = null
                        override var studentName: String? = null
                        override var source: String? = null
                        override suspend fun save(scores: List<ScoreRecord>) {
                            bucket(owner).value = snapshot(owner).copy(scores = scores)
                            scoreSaved?.await()
                        }
                        override suspend fun clear() = save(emptyList())
                        override suspend fun clearAllOwners() {
                            buckets.values.forEach { it.value = it.value.copy(scores = emptyList()) }
                        }
                    }
                }
            },
            snapshot = { owner ->
                val local = snapshot(owner)
                snapshotReady?.await()
                local
            },
            observe = ::bucket,
            sync = sync,
            recoverMetadata = {},
            rescheduleReminders = {},
            owner = { session?.userId ?: "local" },
            session = { session },
            isPreview = { false },
            isBusy = { busy },
            onBusy = { busy = it },
            onError = { error, _ -> errors += error },
            onNotice = { _, _ -> },
            onBackgroundError = { errors += it },
            clock = { Instant.parse("2026-09-21T12:00:00Z").toEpochMilli() },
            scope = scope.backgroundScope,
        )

        private fun bucket(owner: String) =
            buckets.getOrPut(owner) { MutableStateFlow(AcademicSnapshot(emptyList(), emptyList())) }

        fun snapshot(owner: String) = bucket(owner).value

        fun seed(owner: String, courses: List<CourseDto>, scores: List<ScoreRecord> = emptyList()) {
            bucket(owner).value = AcademicSnapshot(courses, scores)
        }
    }

    private class FakeSync : ScheduleSync {
        private val preferences = mutableMapOf<String, Boolean>()
        val uploads = mutableListOf<PutProfileRequest>()
        var uploading: CompletableDeferred<Unit>? = null
        var uploadError: Exception? = null
        var cloud = ProfileSnapshotDto()
        var lastReadSession: String? = null
            private set

        override fun enabled(key: String) = preferences[key] ?: true
        override fun setEnabled(key: String, enabled: Boolean) { preferences[key] = enabled }
        override suspend fun get(sessionId: String): ProfileSnapshotDto {
            lastReadSession = sessionId
            return cloud
        }
        override suspend fun put(sessionId: String, request: PutProfileRequest): ProfilePutResponse {
            uploadError?.let { throw it }
            uploads += request
            uploading?.await()
            return ProfilePutResponse(version = 1)
        }
    }

    private companion object {
        fun account(owner: String) = LocalSession("", owner, owner, userId = owner, sessionId = owner)
        fun course(name: String) = CourseDto(name, name, null, null, 1, 1, 2, 1, 16)
        fun parsed(name: String) = ParsedCourse(name, null, null, 1, 1, 2)
    }
}
