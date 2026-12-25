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

    private fun peek(index: Int = 0) {
        compose.onAllNodesWithText("先想一想，点开对照")[index].performClick()
    }

    private fun many(count: Int) = Array(count) {
        q.copy(id = "q$it", prompt = "第${it}问", reference = "答案$it")
    } + q.copy(id = "e", type = "essay", prompt = "试述")

    @Test fun `往上翻时题型栏收起往下拉再回来`() {
        // 场景：题目很多，列表往上翻后题型栏让出位置，往回拉一点就重新出现（issue #186）。
        open(*many(30))
        node("简答 30").assertIsDisplayed()
        compose.onNodeWithTag("recite-list").performTouchInput { swipeUp() }
        compose.waitForIdle()
        node("简答 30").assertIsNotDisplayed()
        compose.onNodeWithTag("recite-list").performTouchInput { swipeDown(startY = centerY, endY = centerY + 200f) }
        compose.waitForIdle()
        node("简答 30").assertIsDisplayed()
    }

    @Test fun `点题目进专属页并能翻到下一题`() {
        // 场景：看答案时点第二题，打开只有这一题的大字页面，点下一题翻到第三题，返回后回到列表（issue #186）。
        open(*many(3))
        click("第1问")
        node("第 2 / 3 题").assertIsDisplayed()
        click("下一题")
        compose.waitForIdle()
        node("第 3 / 3 题").assertIsDisplayed()
        compose.onNodeWithTag("recite-focus").assert(hasAnyDescendant(hasText("答案2")))
        compose.onAllNodesWithContentDescription("返回").onLast().performClick()
        compose.waitForIdle()
        node("第 3 / 3 题").assertDoesNotExist()
        node("简答 3").assertIsDisplayed()
    }

    @Test fun `专属页里评完自动到下一题`() {
        // 场景：遮住答案后点题目，专属页先不露答案，点开评分后翻到下一题且评分已记下（issue #186）。
        open(q, q.copy(id = "b", prompt = "再举例", reference = "航空平台"))
        click("遮住答案")
        // 卡片正中是「点开对照」，要点题目那一行。
        node("举例").performTouchInput { click(topLeft + androidx.compose.ui.geometry.Offset(60f, 50f)) }
        compose.waitForIdle()
        node("第 1 / 2 题").assertIsDisplayed()
        node("地面平台").assertDoesNotExist()
        compose.onNode(hasText("先想一想，点开对照") and hasAnyAncestor(hasTestTag("recite-focus"))).performClick()
        compose.onNode(hasText("会了") and hasAnyAncestor(hasTestTag("recite-focus"))).performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("第 2 / 2 题").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2, store.practice.attempts().first().chosen)
        node("航空平台").assertDoesNotExist()
    }

    @Test fun `先看答案再遮住背`() {
        // 场景：默认显示答案，遮住后点第一条，只展开第一条。
        open(q, q.copy(id = "b", prompt = "再举例", reference = "航空平台"))
        node("地面平台").assertIsDisplayed()
        node("航空平台").assertIsDisplayed()
        click("过完了，遮住背")
        node("地面平台").assertDoesNotExist()
        peek(0)
        node("地面平台").assertIsDisplayed()
        node("航空平台").assertDoesNotExist()
        click("显示答案")
        node("航空平台").assertIsDisplayed()
    }

    @Test fun `简答逐点提示完才能评分`() {
        // 场景：三点简答只露出第一点，逐步提示直到最后才能评分。
        open(q.copy(reference = "①地面②航空③航天"))
        click("遮住答案")
        peek()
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
        peek()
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
        peek()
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
        peek()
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
        peek()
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
