package cn.tonglu.app.data.coursebank

import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class CourseImportJobTest {
    private val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "u1")
    private val judge = """{"format":2,"questions":[{"id":"1","type":"judge","prompt":"遥感是非接触探测","judge":true}]}"""

    private fun run(files: Map<String, String>, heads: List<String> = listOf("遥感是非接触探测"),
                    ask: suspend (String) -> String) = runBlocking {
        CourseImporter(store) { message ->
            if ("整理目录" in message) heads.mapIndexed { i, head -> """{"n":${i + 1},"head":"$head"}""" }
                .joinToString(",", """{"format":2,"outline":[""", "]}") else ask(message)
        }.run(CourseImportPlan.plan(files.keys.toList()),
            files.mapValues { it.value.toByteArray() }) {}
    }

    @Test fun `一门失败不影响其他课`() {
        // 场景：两门课一起导入，计量的 AI 调用出错，遥感照常转完；计量显示文件名和原因
        val rows = run(mapOf("遥感.txt" to "遥感题目", "计量.txt" to "坏资料")) { chunk ->
            if ("坏" in chunk) throw IOException("模型超时") else judge
        }
        assertEquals(listOf(
            CourseImportRow("遥感", "1 题 · 可发布", running = false, count = 1),
            CourseImportRow("计量", "转换失败：计量.txt · 连不上 AI 接口，检查网络后重试", running = false, failed = true),
        ), rows)
    }

    @Test fun `转完即存为本机题库`() {
        // 场景：遥感转完，不用发布，本机题库列表里马上有这门课（id 以 local: 开头），题目就是转出来的那道
        run(mapOf("遥感.txt" to "遥感题目")) { judge }
        val saved = runBlocking { store.downloads("遥感") }
        assertEquals(listOf("local:遥感"), saved.map { it.info.id })
        assertEquals(listOf(CourseQuestion("q1", "judge", "遥感是非接触探测", judge = true)), saved.single().bank.questions)
    }

    @Test fun `结果显示题数与待确认数`() {
        // 场景：AI 转出两道题，其中一道没认出答案，结果显示「2 题 · 1 题待确认」
        val rows = run(mapOf("遥感.txt" to "遥感题目"), listOf("甲", "乙")) {
            """{"format":2,"questions":[{"id":"1","type":"judge","prompt":"甲","judge":true},
                {"id":"2","type":"judge","prompt":"乙"}]}"""
        }
        assertEquals(listOf(CourseImportRow("遥感", "2 题 · 1 题待确认", running = false, count = 2, pending = 1)), rows)
    }

    @Test fun `改名保留本机题库编号和草稿`() = runBlocking {
        // 场景：导入后改成课表全称，旧课名不再列出，评分编号和草稿内容不变（issue #080）
        run(mapOf("遥感.txt" to "遥感题目")) { judge }
        store.renameLocal("遥感", "遥感概论")
        assertEquals(emptyList<SavedBank>(), store.downloads("遥感"))
        assertEquals("local:遥感", store.downloads("遥感概论").single().info.id)
        val draft = store.readDraft(store.draftKey("遥感概论", null))!!
        assertEquals("遥感概论", draft.form.courseName)
        assertEquals("遥感是非接触探测", draft.bank.questions.single().prompt)
    }

    @Test fun `删除本机题库后可以重新导入`() = runBlocking {
        // 场景：导入遥感后删除，题库、草稿、上次练习都清掉，不访问服务器；别的课不受影响（issue #084）
        run(mapOf("遥感.txt" to "遥感题目")) { judge }
        run(mapOf("计量.txt" to "计量题目")) { judge }
        store.lastPractice = LastPractice(bankId = "local:遥感", course = "遥感", number = 1, total = 1, time = 0)
        store.removeDownload("local:遥感")
        assertEquals(emptyList<SavedBank>(), store.downloads("遥感"))
        assertEquals(null, store.readDraft(store.draftKey("遥感", null)))
        assertEquals(null, store.lastPractice)
        assertEquals(listOf("local:计量"), store.downloads().map { it.info.id })
        store.renameLocal("计量", "遥感")
        assertEquals("local:计量", store.downloads("遥感").single().info.id)
    }

    @Test fun `重启后导入的课仍能校对直到放弃草稿`() = runBlocking {
        // 场景：导入遥感后重启 App（重新建 store），本机题库仍可校对；放弃草稿后不再显示校对入口（issue #101）
        run(mapOf("遥感.txt" to "遥感题目")) { judge }
        val reopened = CourseBankStore(ApplicationProvider.getApplicationContext(), "u1")
        val info = reopened.downloads("遥感").single().info
        assertEquals(true, reopened.canReview(info))
        reopened.discardDraft(reopened.draftKey("遥感", null))
        assertEquals(false, reopened.canReview(info))
    }
}
