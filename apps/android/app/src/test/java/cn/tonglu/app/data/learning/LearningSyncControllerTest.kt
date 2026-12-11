package cn.tonglu.app.data.learning

import cn.tonglu.app.data.LearnReportRequest
import cn.tonglu.app.data.LearnReportResult
import cn.tonglu.app.data.LearningExcerpt
import cn.tonglu.app.data.LearningTranslateRequest
import cn.tonglu.app.data.LearningTranslateResponse
import cn.tonglu.app.data.LearningTranslateSubmit
import cn.tonglu.app.data.LearningTranslateSubmitResult
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.PostPracticeEventsRequest
import cn.tonglu.app.data.PracticeChangeItemDto
import cn.tonglu.app.data.PracticeChangesDto
import cn.tonglu.app.data.PracticeEventsAckDto
import cn.tonglu.app.data.PracticePutResponse
import cn.tonglu.app.data.PracticeSnapshotDto
import cn.tonglu.app.data.PutPracticeRequest
import cn.tonglu.app.data.PutReadingRequest
import cn.tonglu.app.data.ReadingLibraryData
import cn.tonglu.app.data.ReadingProgressRecord
import cn.tonglu.app.data.ReadingPutResponse
import cn.tonglu.app.data.ReadingSnapshotDto
import cn.tonglu.app.data.SessionExpiredException
import cn.tonglu.app.data.english.EnglishAiConfig
import cn.tonglu.app.data.english.EnglishAiException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LearningSyncControllerTest {
    @Test fun `test 翻译命中缓存直接返回不调模型`() = runTest {
        // 场景：两块原文有缓存，翻译直接返回缓存译文，在模型不可调用时也能完成（vm-split-learning）
        val fixture = Fixture(this)
        fixture.config = configuredModel
        fixture.remote.translation = LearningTranslateResponse("CACHED", """{"t":["甲","乙"]}""", "cached-model", null)

        val result = fixture.controller.translateLearningBlocks("article", listOf("A", "B"))

        assertEquals("CACHED", result.state)
        assertEquals(listOf("甲", "乙"), result.blocks)
        assertEquals("cached-model", result.model)
    }

    @Test fun `test 没配模型且缓存未命中返回需要模型`() = runTest {
        // 场景：没有 AI 配置且缓存未命中，请求翻译应得到 NEEDS_MODEL（vm-split-learning）
        val fixture = Fixture(this)

        val result = fixture.controller.translateLearningBlocks("article", listOf("A", "B"))

        assertEquals("NEEDS_MODEL", result.state)
        assertEquals(emptyList<String>(), result.blocks)
    }

    @Test fun `test 模型返回条数不对时报格式错误`() = runTest {
        // 场景：两块原文未命中缓存，模型只返回一块译文，翻译应报条数不符（vm-split-learning）
        val fixture = Fixture(this)
        fixture.config = configuredModel
        fixture.modelResponse = """{"t":["甲"]}"""

        val error = runCatching {
            fixture.controller.translateLearningBlocks("article", listOf("A", "B"))
        }.exceptionOrNull() as IOException

        assertEquals("翻译结果格式不对（长度对不上），请重试一次。", error.message)
    }

    @Test fun `test 问答引用了不存在的资料序号就报错`() = runTest {
        // 场景：只提供三条摘录，模型的正文引用第 5 条，问答应拒绝这个引用（vm-split-learning）
        val fixture = Fixture(this)
        fixture.config = configuredModel
        fixture.modelResponse = """{"answer":"来自资料 [1] 和 [5]","citedIndices":[1,5]}"""

        val error = runCatching {
            fixture.controller.askLearning(
                "怎么做？",
                listOf(LearningExcerpt("甲", "摘录一"), LearningExcerpt("乙", "摘录二"), LearningExcerpt("丙", "摘录三")),
                strategy = "",
            )
        }.exceptionOrNull() as EnglishAiException

        assertEquals("回答的引用无法在资料中核实，请重试", error.message)
    }

    @Test fun `test 云端阅读数据合并出变化后推一次`() = runTest {
        // 场景：读取云端 version 3 后本机合并有变化，防抖结束应写回一份以 3 为基础版本的快照（vm-split-learning）
        val fixture = Fixture(this)
        fixture.remote.reading = ReadingSnapshotDto(
            version = 3,
            payload = ReadingLibraryData(progress = mutableListOf(ReadingProgressRecord(articleId = "云端文章"))),
        )

        fixture.controller.syncReadingFromCloud()
        advanceUntilIdle()

        val (sessionId, request) = fixture.remote.readingWrites.single()
        assertEquals("session-a", sessionId)
        assertEquals(3, request.baseVersion)
        assertEquals("云端文章", request.payload.progress?.single()?.articleId)
    }

    @Test fun `test 退出登录后下一个账号从版本0开始推`() = runTest {
        // 场景：甲的阅读快照版本已经是 7，退出后乙首次推送应带版本 0（vm-split-learning）
        val fixture = Fixture(this)
        fixture.remote.reading = ReadingSnapshotDto(version = 7)
        fixture.controller.syncReadingFromCloud()
        advanceUntilIdle()

        fixture.controller.reset()
        fixture.session = account("b")
        fixture.controller.scheduleReadingSync()
        advanceUntilIdle()

        val (sessionId, request) = fixture.remote.readingWrites.single()
        assertEquals("session-b", sessionId)
        assertEquals(0, request.baseVersion)
    }

    @Test fun `test 登录过期换号且首次拉取失败时阅读推送从版本0开始`() = runTest {
        // 场景：甲的阅读版本为 7，登录过期后换到乙且乙的首次拉取失败，乙的阅读推送用版本 0（issue #006）
        val fixture = Fixture(this)
        fixture.remote.reading = ReadingSnapshotDto(version = 7)
        fixture.controller.syncReadingFromCloud()
        advanceUntilIdle()

        fixture.remote.readingError = SessionExpiredException("session-a")
        fixture.controller.syncReadingFromCloud()
        advanceUntilIdle()
        assertEquals(null, fixture.session)

        fixture.session = account("b")
        fixture.remote.readingError = IOException("首次读取失败")
        fixture.controller.syncReadingFromCloud()
        advanceUntilIdle()
        fixture.controller.scheduleReadingSync()
        advanceUntilIdle()

        val (sessionId, request) = fixture.remote.readingWrites.single()
        assertEquals("session-b", sessionId)
        assertEquals(0, request.baseVersion)
    }

    @Test fun `test 换账号后作答增量游标不沿用上一个人的`() = runTest {
        // 场景：甲已拉到游标 42，直接换到本机游标为 9 的乙，乙的首次拉取应从 9 开始（vm-split-learning）
        val fixture = Fixture(this)
        fixture.cursors["b"] = 9L
        fixture.remote.practicePages["session-a" to 0L] = PracticeChangesDto(
            items = listOf(PracticeChangeItemDto(seq = 42, kind = "tombstone", payload = mapOf("id" to "attempt-a"))),
            nextCursor = 42,
        )
        fixture.controller.syncPracticeEvents()
        assertEquals(42L, fixture.firstSavedCursor.await())

        fixture.session = account("b")
        fixture.controller.syncPracticeEvents()
        advanceUntilIdle()

        assertEquals(9L, fixture.remote.practiceReads.first { it.first == "session-b" }.second)
    }

    private class Fixture(scope: TestScope) {
        var session: LocalSession? = account("a")
        var config = EnglishAiConfig()
        var modelResponse: String? = null
        val remote = FakeRemote()
        val cursors = mutableMapOf<String, Long>()
        val firstSavedCursor = CompletableDeferred<Long>()
        private val readingByOwner = mutableMapOf<String, ReadingLibraryData>()

        val controller = LearningSyncController(
            remote = remote,
            loadAiConfig = { config },
            readLifeDecisionGuide = { error("不应读取指南") },
            chat = { _, _, _, _, _ -> modelResponse ?: error("不应调用模型") },
            readingSnapshot = { readingByOwner[checkNotNull(session).userId] ?: ReadingLibraryData() },
            mergeReading = { payload ->
                val owner = checkNotNull(session).userId
                if (payload == null || payload == readingByOwner[owner]) {
                    false
                } else {
                    readingByOwner[owner] = payload
                    true
                }
            },
            restorePractice = { error("不应恢复作答快照") },
            exportPractice = { emptyList() },
            applyPracticeChanges = {},
            readPracticeCursor = { cursors[it] ?: 0L },
            writePracticeCursor = { owner, cursor ->
                cursors[owner] = cursor
                firstSavedCursor.complete(cursor)
            },
            recordLearn = { _, _ -> error("不应累计学习行为") },
            buildLearnReport = { null },
            commitLearnReport = { error("不应清账") },
            setGrowthOptOut = { error("不应修改成长开关") },
            syncFeed = { error("不应同步学习正文") },
            syncCalendar = { error("不应同步考试日历") },
            owner = { it.userId },
            session = { session },
            isPreview = { false },
            onSessionExpired = { if (session?.sessionId == it) session = null },
            onLearnReport = { error("不应更新等级") },
            onNotice = { error("不应有通知：$it") },
            scope = scope,
            io = kotlinx.coroutines.test.StandardTestDispatcher(scope.testScheduler),
        )
    }

    private class FakeRemote : LearningRemote {
        var translation = LearningTranslateResponse("NEEDS_MODEL", "", null, null)
        var reading = ReadingSnapshotDto()
        var readingError: Exception? = null
        val readingWrites = mutableListOf<Pair<String, PutReadingRequest>>()
        val practicePages = mutableMapOf<Pair<String, Long>, PracticeChangesDto>()
        val practiceReads = mutableListOf<Pair<String, Long>>()

        override suspend fun translateLearning(sessionId: String, request: LearningTranslateRequest) = translation
        override suspend fun translateSubmit(sessionId: String, request: LearningTranslateSubmit): LearningTranslateSubmitResult =
            error("不应提交译文")

        override suspend fun getReading(sessionId: String): ReadingSnapshotDto {
            readingError?.let { throw it }
            return reading
        }
        override suspend fun putReading(sessionId: String, request: PutReadingRequest): ReadingPutResponse {
            readingWrites += sessionId to request
            return ReadingPutResponse(version = 8)
        }

        override suspend fun getPractice(sessionId: String): PracticeSnapshotDto = error("不应读取作答快照")
        override suspend fun putPractice(sessionId: String, request: PutPracticeRequest): PracticePutResponse =
            error("不应写入作答快照")

        override suspend fun getPracticeChanges(sessionId: String, cursor: Long, limit: Int): PracticeChangesDto {
            val key = sessionId to cursor
            practiceReads += key
            return practicePages[key] ?: PracticeChangesDto(nextCursor = cursor)
        }

        override suspend fun postPracticeEvents(sessionId: String, request: PostPracticeEventsRequest): PracticeEventsAckDto =
            error("不应上传作答事件")

        override suspend fun reportLearn(sessionId: String, request: LearnReportRequest): LearnReportResult =
            error("不应提交学习上报")
    }

    private companion object {
        val configuredModel = EnglishAiConfig(presetId = "local", baseUrl = "http://localhost", model = "test-model")

        fun account(id: String) = LocalSession(
            token = "test-token",
            username = id,
            displayName = id,
            userId = id,
            sessionId = "session-$id",
        )
    }
}
