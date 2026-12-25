package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CalcStepsTest {
    private val question = CourseQuestion("q1", "open", "最大城市 800 万人，第二位 300 万人，求首位度", reference = "首位度约为 2.67")

    private fun fill(q: CourseQuestion, reply: String) = runBlocking {
        CalcSteps.fill(CourseBank(emptyList(), listOf(q)), emptySet()) { reply }.questions.single()
    }

    @Test fun `原文有步骤的计算题不再请AI补`() {
        // 场景：原文答案里已经有算式；或者只是没有数据的开放题，都不请 AI（issue #185）
        var calls = 0
        val bank = CourseBank(emptyList(), listOf(question.copy(reference = "S＝800÷300≈2.67"),
            question.copy(id = "q2", prompt = "设计一种评价方法", reference = "选 5 个指标")))
        assertEquals(bank, runBlocking { CalcSteps.fill(bank, emptySet()) { calls++; "" } })
        assertEquals(0, calls)
    }

    @Test fun `补的步骤结果和原答案一致才放进解析`() {
        // 场景：算到 2.6667 四舍五入是原答案 2.67，放进解析；算成 2.76 就不放（issue #185）
        assertEquals("AI 补充步骤（原文没有）\nS = P₁ ÷ P₂\nS = 800 ÷ 300 = 2.6667", fill(question,
            """{"format":2,"steps":[{"id":"q1","lines":["S = P₁ ÷ P₂","S = 800 ÷ 300 = 2.6667"]}]}""").explanation)
        assertNull(fill(question, """{"format":2,"steps":[{"id":"q1","lines":["S = 800 ÷ 300 = 2.76"]}]}""").explanation)
        assertNull(fill(question, "不是 JSON").explanation)
    }

    @Test fun `补步骤不改原答案`() {
        // 场景：AI 顺手给了新答案，原答案仍一个字不变（issue #185）
        assertEquals("首位度约为 2.67", fill(question,
            """{"format":2,"steps":[{"id":"q1","reference":"新答案","lines":["S = 800 ÷ 300 ≈ 2.67"]}]}""").reference)
    }
}
