package cn.tonglu.app.data.coursebank

import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.data.ai.AiAccountException
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ConceptExtractTest {
    private val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "extract")
    private val bank = CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "遥感属于非接触探测", judge = true)))
    private val reply = """{"concepts":[{"term":"遥感","definition":"非接触探测","chapter":"基础"}]}"""

    @Test fun `一批失败其余概念保留并说明原因`() = runBlocking {
        // 场景：中间批次接口报错，前后两批概念仍可预览，并显示失败批次与原因。
        val questions = listOf("甲", "乙", "丙").map { CourseQuestion(it, "judge", it, judge = true) }
        val draft = ConceptExtract.generate(questions, batchSize = 1) { message ->
            when {
                "乙" in message -> throw AiAccountException("额度不足")
                "丙" in message -> reply.replace("遥感", "测量")
                else -> reply
            }
        }
        assertEquals(listOf("遥感", "测量"), draft.concepts.map { it.term })
        assertEquals(listOf("基础"), draft.concepts.first().tags)
        assertEquals(listOf("第 2 批 · 额度不足"), draft.failures)
    }

    @Test fun `没点保存不写入`() = runBlocking {
        // 场景：已生成预览但未确认，本机题库和独立概念文件里都没有新增内容。
        store.saveLocal("遥感", bank)
        val draft = ConceptExtract.generate(bank.questions) { reply }
        assertEquals("遥感", draft.concepts.single().term)
        assertTrue(store.extracted("local:遥感").isEmpty())
        assertEquals(bank, store.downloads().single().bank)
    }

    @Test fun `题库更新后提炼的概念还在`() = runBlocking {
        // 场景：同一门课重新导入，保留已确认概念，不混进新题库或发布草稿。
        store.saveLocal("遥感", bank)
        val concepts = ConceptExtract.generate(bank.questions) { reply }.concepts
        store.saveExtracted("local:遥感", concepts)
        val update = bank.copy(questions = listOf(CourseQuestion("q2", "judge", "新题")))
        // Windows 上 File.renameTo 不能覆盖已有文件，先删旧题库文件再导入；提炼概念文件原样保留。
        File(store.app.noBackupFilesDir, "course-banks").walk()
            .filter { it.name.endsWith(".json") && !it.name.endsWith(".concepts.json") }.forEach { assertTrue(it.delete()) }
        store.saveLocal("遥感", update)
        assertEquals("遥感", store.extracted("local:遥感").single().term)
        assertEquals(update, store.downloads().single().bank)
        assertEquals(update, store.readDraft("draft:遥感")?.bank)
    }

    @Test fun `删除题库时提炼的概念一起删`() = runBlocking {
        // 场景：本机题库已保存提炼概念，删除后再导入同名题库，不带回旧概念。
        store.saveLocal("遥感", bank)
        store.saveExtracted("local:遥感", listOf(CourseConcept("c", "遥感", "非接触探测")))
        assertEquals(1, store.extracted("local:遥感").size)
        store.removeDownload("local:遥感")
        store.saveLocal("遥感", bank)
        assertTrue(store.extracted("local:遥感").isEmpty())
    }
}
