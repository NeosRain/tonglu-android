package cn.tonglu.app.ui.diary

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import cn.tonglu.app.data.diary.DiaryData
import cn.tonglu.app.data.diary.DiaryStore
import cn.tonglu.app.data.diary.Prohibition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
// 默认模式不真正排版文字，多长都算一行。
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HabitLimitTest {
    @get:Rule val compose = createComposeRule()

    private fun stateWith(data: DiaryData): DiaryState {
        val context = RuntimeEnvironment.getApplication()
        val file = File(context.cacheDir, "habit-limit-${System.nanoTime()}.json")
        val store = DiaryStore(file) { staged, target ->
            if (!staged.renameTo(target)) throw IOException("无法替换日记文件")
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        return DiaryState(store, scope) {}.also { state -> runBlocking { state.load(data) } }
    }

    private fun textLayouts(text: String): List<TextLayoutResult> {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts
    }

    private fun fieldText(): String =
        compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test fun `超过六十字不再接受输入`() {
        // 场景：新建清单条目输入满六十个字后再输入一个字，内容保持六十个字（issue #157）
        val state = stateWith(DiaryData())
        compose.setContent { DiaryHabitEditor(state, state.data!!, "new", {}) }
        val field = compose.onNode(hasSetTextAction())
        val sixty = "字".repeat(60)
        field.performTextInput(sixty)
        compose.onNodeWithText("60/60").assertIsDisplayed()
        field.performTextInput("多")
        compose.onNodeWithText("60/60").assertIsDisplayed()
        assertEquals(sixty, fieldText())
    }

    @Test fun `旧的超长条目可以删减`() {
        // 场景：已有八十个字的清单条目打开编辑，不能继续加字，删到六十个字以内才能保存（issue #157）
        val old = "刷".repeat(80)
        val state = stateWith(DiaryData(prohibitions = listOf(Prohibition("habit", old, firstWeek = 1L))))
        compose.setContent { DiaryHabitEditor(state, state.data!!, "habit", {}) }
        val field = compose.onNode(hasSetTextAction())
        assertEquals(old, fieldText())
        compose.onNodeWithText("80/60").assertIsDisplayed()
        compose.onNodeWithText("保存条目").assertIsNotEnabled()

        field.performTextInput("多")
        assertEquals(old, fieldText())

        val shortened = "刷".repeat(79)
        field.performTextReplacement(shortened)
        assertEquals(shortened, fieldText())
        compose.onNodeWithText("79/60").assertIsDisplayed()
        compose.onNodeWithText("保存条目").assertIsNotEnabled()

        val sixty = "刷".repeat(60)
        field.performTextReplacement(sixty)
        compose.onNodeWithText("60/60").assertIsDisplayed()
        compose.onNodeWithText("保存条目").assertIsEnabled()
    }

    @Test fun `列表最多显示两行`() {
        // 场景：不做清单列表里的长条目最多显示两行并省略超出部分（issue #157）
        val long = "刷".repeat(80)
        val state = stateWith(DiaryData(prohibitions = listOf(Prohibition("habit", long, firstWeek = 1L))))
        compose.setContent { DiaryHabitsPage(state, state.data!!, {}, {}) }
        val layouts = textLayouts(long)
        assertEquals(1, layouts.size)
        assertEquals(2, layouts.single().lineCount)
        assertTrue(layouts.single().isLineEllipsized(1))
    }

    @Test fun `其他入口链接不受两行限制`() {
        // 场景：普通 DiaryLink 展示长标题，仍按可用高度完整换行（issue #157）
        val long = "刷".repeat(80)
        compose.setContent { DiaryLink(long, {}) }
        val layouts = textLayouts(long)
        assertEquals(1, layouts.size)
        assertTrue(layouts.single().lineCount > 2)
    }
}
