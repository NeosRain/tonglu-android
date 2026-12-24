package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.data.coursebank.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class ReciteScreenTest {
    @get:Rule val compose = createComposeRule()
    private val store = CourseBankStore(ApplicationProvider.getApplicationContext(), UUID.randomUUID().toString())
    private val q = CourseQuestion("q", "short", "举例", reference = "地面平台")

    private fun open(vararg questions: CourseQuestion): StateRestorationTester {
        val info = CourseBankInfo("local:rs", "遥感", "遥感", null, 0, questions.size,
            emptyMap(), "", 0, 0, null, mine = true, starred = false)
        val saved = SavedBank(info, CourseBank(emptyList(), questions.toList()))
        val restoration = StateRestorationTester(compose)
        restoration.setContent { ReciteScreen(store, saved, {}, {}) }
        waitForPage()
        return restoration
    }

    private fun waitForPage() {
        compose.waitUntil(5000) { compose.onAllNodesWithText("背诵 · 遥感").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun node(label: String) = compose.onNodeWithText(label)
    private fun click(label: String) { node(label).performClick() }

    @Test fun `先看答案再遮住背`() {
        // 场景：默认显示答案，遮住后点第一条，只展开第一条。
        open(q, q.copy(id = "b", prompt = "再举例", reference = "航空平台"))
        node("地面平台").assertIsDisplayed()
        node("航空平台").assertIsDisplayed()
        click("过完了，遮住背")
        node("地面平台").assertDoesNotExist()
        click("举例")
        node("地面平台").assertIsDisplayed()
        node("航空平台").assertDoesNotExist()
        click("显示答案")
        node("航空平台").assertIsDisplayed()
    }

    @Test fun `简答逐点提示完才能评分`() {
        // 场景：三点简答只露出第一点，逐步提示直到最后才能评分。
        open(q.copy(reference = "①地面②航空③航天"))
        click("遮住答案")
        click("举例")
        node("①地面").assertIsDisplayed()
        node("②航空").assertDoesNotExist()
        node("会了").assertDoesNotExist()
        click("提示下一点")
        node("②航空").assertIsDisplayed()
        node("③航天").assertDoesNotExist()
        node("会了").assertDoesNotExist()
        click("全部显示")
        node("③航天").assertIsDisplayed()
        node("会了").assertIsEnabled()
    }

    @Test fun `评分保存失败时提示且不算背会`() {
        // 场景：用普通文件占住作答目录，保存失败后显示原因，答案仍展开且会了数为零。
        File(store.app.filesDir, "practice").writeText("占位")
        open(q)
        click("遮住答案")
        click("举例")
        click("会了")
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("作答保存失败", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        node("会了 0").assertIsDisplayed()
        node("地面平台").assertIsDisplayed()
    }

    @Test fun `只有选择题时出现提炼概念`() {
        // 场景：题库只有选择题，进入背诵后显示提炼入口。
        open(CourseQuestion("q", "single", "请选择"))
        node("提炼概念").assertIsDisplayed()
    }

    @Test fun `没有答案不能评分`() {
        // 场景：题库没有参考答案和要点，背诵时明确提示且没有评分按钮。
        open(q.copy(reference = null))
        click("遮住答案")
        node("题库里没有答案").assertIsDisplayed()
        node("会了").assertDoesNotExist()
    }

    @Test fun `切换题型保留已提示的进度`() {
        // 场景：简答提示到第二点后切到论述再回来，仍在背诵且只露出两点。
        open(q.copy(reference = "①地面②航空③航天"), q.copy(id = "e", type = "essay", prompt = "试述"))
        click("遮住答案")
        click("举例")
        click("提示下一点")
        click("论述 1")
        node("地面平台").assertDoesNotExist()
        click("简答 1")
        node("②航空").assertIsDisplayed()
        node("③航天").assertDoesNotExist()
    }

    @Test fun `恢复页面后保留题型模式和进度`() {
        // 场景：论述题露出第一点后重建页面，恢复题型、背诵模式和部分答案。
        val restoration = open(q, q.copy(id = "e", type = "essay", prompt = "试述", reference = "①地面②航空"))
        click("论述 1")
        click("遮住答案")
        click("试述")
        restoration.emulateSavedInstanceStateRestore()
        waitForPage()
        node("①地面").assertIsDisplayed()
        node("②航空").assertDoesNotExist()
        node("提示下一点").assertIsDisplayed()
    }

    @Test fun `沿用历史评分且评完收起`() {
        // 场景：旧记录为模糊，背诵评分成功后收起，仍用原题键，下次背不再置顶。
        store.practice.record("q", "local:rs", "遥感", 1, false, "local:rs:q", mode = "flashcard")
        open(q)
        click("遮住答案")
        node("上次没背会 · 1").assertIsDisplayed()
        click("举例")
        click("会了")
        compose.waitUntil(5000) { compose.onAllNodesWithText("会了 1").fetchSemanticsNodes().isNotEmpty() }
        node("地面平台").assertDoesNotExist()
        val row = store.practice.attempts().first()
        assertEquals("local:rs:q", row.questionKey)
        assertEquals("flashcard", row.mode)
        assertEquals(2, row.chosen)
        click("显示答案")
        click("遮住答案")
        node("上次没背会 · 1").assertDoesNotExist()
    }
}
