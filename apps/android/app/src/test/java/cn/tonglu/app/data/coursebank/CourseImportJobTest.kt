package cn.tonglu.app.data.coursebank

import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayOutputStream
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
    @Test fun 目录补问仍缺题只提醒() {
        // 场景：补问仍未列出简答第 2 题，保存已识别题并提醒，可继续发布（issue #169）
        val row = run(mapOf("遥感.txt" to "简答题\n1. 甲\n答案\n2. 乙"), listOf("甲")) { message ->
            if ("outline" in message) """{"format":2,"outline":[]}"""
            else """{"format":2,"questions":[{"id":"1","type":"short","prompt":"甲","reference":"答案"}]}"""
        }.single()
        assertEquals("1 题 · 可发布 · 可能漏了 1 题：简答题第 2 题「乙」", row.message)
        assertEquals(true, row.ready)
    }

    private fun importTerms(outline: String) = runBlocking {
        CourseImporter(store) { message ->
            if ("整理目录" in message) """
                {"format":2,"outline":[$outline],"concepts":[
                {"term":"都市区","definition":"城市及周边"},{"term":"腹地","definition":"辐射范围"}]}
            """ else """{"format":2,"questions":[{"id":"1","type":"short","prompt":"解释名词：都市区","reference":"原答案"}]}"""
        }.run(CourseImportPlan.plan(listOf("地理.txt")),
            mapOf("地理.txt" to "一、名词解释\n1. 都市区\n原答案\n2. 腹地\n辐射范围".toByteArray())) {}.single()
    }

    @Test fun 概念补成名词解释题() {
        // 场景：两个概念中一个已有题，只补缺的一个，背诵不重复（issue #169）
        importTerms("""{"n":1,"head":"解释名词：都市区"}""")
        val bank = runBlocking { store.downloads("地理").single().bank }
        assertEquals(2, bank.concepts.size)
        assertEquals(listOf("原答案", "辐射范围"), bank.questions.map { it.reference })
        assertEquals(CourseQuestion("q2", "short", "名词解释：腹地", reference = "辐射范围"), bank.questions.last())
        assertEquals(listOf("都市区", "腹地"), Recite.items(bank).getValue(ReciteKind.Term).map { it.prompt })
    }

    @Test fun 只有名词解释也能导入() {
        // 场景：目录只有概念，导入后可直接刷题（issue #169）
        assertEquals("2 题 · 可发布", importTerms("").message)
    }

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
        val rows = run(mapOf("遥感.txt" to "1、遥感是非接触探测", "计量.txt" to "坏资料")) { chunk ->
            if ("坏" in chunk) throw IOException("模型超时") else judge
        }
        assertEquals(listOf(
            CourseImportRow("遥感", "1 题 · 可发布", running = false, count = 1),
            CourseImportRow("计量", "转换失败：计量.txt · 连不上 AI 接口，检查网络后重试", running = false, failed = true),
        ), rows)
    }

    @Test fun `转完即存为本机题库`() {
        // 场景：遥感转完，不用发布，本机题库列表里马上有这门课（id 以 local: 开头），题目就是转出来的那道
        run(mapOf("遥感.txt" to "1、遥感是非接触探测")) { judge }
        val saved = runBlocking { store.downloads("遥感") }
        assertEquals(listOf("local:遥感"), saved.map { it.info.id })
        assertEquals(listOf(CourseQuestion("q1", "judge", "遥感是非接触探测", judge = true)), saved.single().bank.questions)
    }

    @Test fun `结果显示题数与待确认数`() {
        // 场景：AI 转出两道题，其中一道没认出答案，结果显示「2 题 · 1 题待确认」
        val rows = run(mapOf("遥感.txt" to "1、甲\n2、乙"), listOf("甲", "乙")) {
            """{"format":2,"questions":[{"id":"1","type":"judge","prompt":"甲","judge":true},
                {"id":"2","type":"judge","prompt":"乙"}]}"""
        }
        assertEquals(listOf(CourseImportRow("遥感", "2 题 · 1 题待确认", running = false, count = 2, pending = 1)), rows)
    }

    @Test fun `改名保留本机题库编号和草稿`() = runBlocking {
        // 场景：导入后改成课表全称，旧课名不再列出，评分编号和草稿内容不变（issue #080）
        run(mapOf("遥感.txt" to "1、遥感是非接触探测")) { judge }
        store.renameLocal("遥感", "遥感概论")
        assertEquals(emptyList<SavedBank>(), store.downloads("遥感"))
        assertEquals("local:遥感", store.downloads("遥感概论").single().info.id)
        val draft = store.readDraft(store.draftKey("遥感概论", null))!!
        assertEquals("遥感概论", draft.form.courseName)
        assertEquals("遥感是非接触探测", draft.bank.questions.single().prompt)
    }

    @Test fun `删除本机题库后可以重新导入`() = runBlocking {
        // 场景：导入遥感后删除，题库、草稿、上次练习都清掉，不访问服务器；别的课不受影响（issue #084）
        run(mapOf("遥感.txt" to "1、遥感是非接触探测")) { judge }
        run(mapOf("计量.txt" to "1、遥感是非接触探测")) { judge }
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
        run(mapOf("遥感.txt" to "1、遥感是非接触探测")) { judge }
        val reopened = CourseBankStore(ApplicationProvider.getApplicationContext(), "u1")
        val info = reopened.downloads("遥感").single().info
        assertEquals(true, reopened.canReview(info))
        reopened.discardDraft(reopened.draftKey("遥感", null))
        assertEquals(false, reopened.canReview(info))
    }

    @Test fun `和原文对不上的题要确认后才能发布`() = runBlocking {
        // 场景：AI 的参考答案在原文找不到，资料没题号、返工也没挑出来，导入后进入待确认并拦住发布，确认后才放行（issue #184）
        val rows = run(mapOf("地理.txt" to "简答题\n区域的基本属性有哪些？\n（1）区域具有整体性"),
            listOf("区域的基本属性有哪些")) {
            """{"format":2,"questions":[{"id":"1","type":"short","prompt":"区域的基本属性有哪些？","reference":"区域是AI编的答案"}]}"""
        }
        assertEquals(1, rows.single().pending)
        val draft = store.readDraft(store.draftKey("地理", null))!!
        assertEquals("答案和原文对不上", draft.doubts["q1"]?.reason)
        val form = PublishForm("地理", "期末", "", true)
        val questions = draft.bank.questions.map { DraftQuestion.of(it) }
        assertEquals(listOf("还有 1 道题待确认"),
            CourseBankPublish.blockers(questions, form, doubts = draft.doubts))
        assertEquals(emptyList<String>(), CourseBankPublish.blockers(questions, form, doubts = emptyMap()))
    }

    @Test fun `Excel导入的题不核对原文`() = runBlocking {
        // 场景：同一门课同时导入 Excel 和文字资料，Excel 里的题不参与原文核对，文字题照常核对（issue #184）
        val out = ByteArrayOutputStream()
        CourseBankExcel.write(CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "Excel里的题", reference = "Excel答案"))), out)
        val rows = CourseImporter(store) { message ->
            if ("整理目录" in message) """{"format":2,"outline":[{"n":1,"head":"原文题"}]}"""
            else """{"format":2,"questions":[{"id":"1","type":"short","prompt":"原文题","reference":"原文答案"}]}"""
        }.run(CourseImportPlan.plan(listOf("地理.xlsx", "地理.txt")),
            mapOf("地理.xlsx" to out.toByteArray(), "地理.txt" to "1、原文题\n原文答案".toByteArray())) {}
        assertEquals(2, rows.single().count)
        val draft = store.readDraft(store.draftKey("地理", null))!!
        assertEquals("Excel里的题", draft.bank.questions.first { it.prompt == "Excel里的题" }.prompt)
        assertEquals(emptyMap<String, Doubt>(), draft.doubts)
    }

    @Test fun `原文重复的题合并后说明数量`() {
        // 场景：AI 从同一段原文重复转出两题，合并后保留一题并在导入结果说明合并数量（issue #184）
        val rows = run(mapOf("地理.txt" to "简答题\n1. 区域有哪些属性？\n区域具有整体性"),
            listOf("区域有哪些属性")) {
            """{"format":2,"questions":[
                {"id":"1","type":"short","prompt":"区域有哪些属性？","reference":"区域具有整体性"},
                {"id":"2","type":"short","prompt":"区域有哪些属性？","reference":"区域具有整体性"}]}"""
        }
        assertEquals(CourseImportRow("地理", "1 题 · 可发布 · 原文重复的 1 题已合并", running = false, count = 1), rows.single())
        assertEquals(listOf("原文重复的 1 题已合并"),
            store.readDraft(store.draftKey("地理", null))!!.notices)
    }
}
