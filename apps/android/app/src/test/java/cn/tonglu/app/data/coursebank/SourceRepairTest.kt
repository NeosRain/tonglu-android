package cn.tonglu.app.data.coursebank

import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class SourceRepairTest {
    private val source = "简答题\n1、区域有哪些基本属性？\n答：\n1. 区域是地球表面的一部分（1分）\n2. 区域有一定的范围和界线（1分）\n" +
        "2、什么是区位？\n区位是事物占有的场所（2分）"

    private fun short(id: String, prompt: String, answer: String) = CourseQuestion(id, "short", prompt, reference = answer)
    private fun bank(vararg questions: CourseQuestion) = CourseBank(emptyList(), questions.toList())
    private fun answers(review: SourceReview) = review.bank.questions.map { it.reference }

    @Test fun `答案被改写太多时直接取题干后面的原文`() {
        // 场景：AI 把答案整个改写了，题干还在原文里，直接取题干后面的原文，不用人确认（issue #185）
        val review = SourceText.review(bank(short("q1", "什么是区位？", "指某种东西所在的地方")), source)
        assertEquals("区位是事物占有的场所（2分）", review.bank.questions.single().reference)
        assertEquals(emptyMap<String, Doubt>(), review.doubts)
    }

    @Test fun `答案只抄了一半时补成整段`() {
        // 场景：AI 只抄了第 1 个分点就停了，后面的分点按原文补齐（issue #185）
        val review = SourceText.review(bank(short("q1", "区域有哪些基本属性？", "1. 区域是地球表面的一部分"),
            short("q2", "什么是区位？", "区位是事物占有的场所")), source)
        assertEquals("1. 区域是地球表面的一部分（1分）\n2. 区域有一定的范围和界线（1分）", review.bank.questions[0].reference)
    }

    @Test fun `下一道题的内容不会带进答案`() {
        // 场景：第 2 题 AI 漏转了，取第 1 题的答案时停在第 2 题的题干前（issue #185）
        val review = SourceText.review(bank(short("q1", "区域有哪些基本属性？", "完全改写过的说法")), source)
        assertEquals("1. 区域是地球表面的一部分（1分）\n2. 区域有一定的范围和界线（1分）", review.bank.questions.single().reference)
    }

    @Test fun `答案自己的编号不当成下一道题`() {
        // 场景：资料没写大题标题，答案分点也用「1、」「2、」编号，整段都是这道题的答案（issue #185）
        val text = "3、简述发展条件\n1、自然条件\n2、经济条件\n3、社会条件\n4、简述发展阶段\n先后分为三个阶段"
        val review = SourceText.review(bank(short("q1", "简述发展条件", "条件很多"), short("q2", "简述发展阶段", "阶段很多")), text)
        assertEquals(listOf("1、自然条件\n2、经济条件\n3、社会条件", "先后分为三个阶段"), answers(review))
    }

    @Test fun `空白版和答案版都有题干时取有答案的那一处`() {
        // 场景：空白版在前、答案版在后，同一题干出现两次，取后面真有答案的那一处（issue #185）
        val text = "=== 文件：空白版 ===\n1、什么是区位？\n2、什么是区域？\n=== 文件：答案版 ===\n" +
            "1、什么是区位？\n事物占有的场所\n2、什么是区域？\n地球表面的一部分"
        val review = SourceText.review(bank(short("q1", "什么是区位？", "改写甲"), short("q2", "什么是区域？", "改写乙")), text)
        assertEquals(listOf("事物占有的场所", "地球表面的一部分"), answers(review))
    }

    @Test fun `答案集中在页末时不乱取`() {
        // 场景：题目连着排，答案统一写在最后，不能把整页答案都给最后一题（issue #185）
        val text = "1、什么是区位？\n2、什么是区域？\n参考答案\n1、事物占有的场所\n2、地球表面的一部分"
        val review = SourceText.review(bank(short("q1", "什么是区位？", "改写甲"), short("q2", "什么是区域？", "改写乙")), text)
        assertEquals(listOf("改写甲", "改写乙"), answers(review))
        assertEquals(setOf("q1", "q2"), review.doubts.keys)
    }

    private val loose = "什么是区位？\n区位是事物占有的场所\n什么是区域？\n区域是地球表面的一部分"
    private fun loose() = SourceText.review(bank(short("q1", "什么是区位？", "改写甲"), short("q2", "什么是区域？", "改写乙")), loose)

    @Test fun `AI返工后和原文一致就不用人确认`() = runBlocking {
        // 场景：资料没题号，程序不敢取；AI 看着原文挑出来，逐字核对通过就换上（issue #185）
        val review = SourceRepair.rework(loose(), loose) {
            """{"format":2,"fixes":[{"id":"q1","text":"区位是事物占有的场所"},{"id":"q2","text":"区域是地球表面的一部分"}]}"""
        }
        assertEquals(listOf("区位是事物占有的场所", "区域是地球表面的一部分"), answers(review))
        assertEquals(emptyMap<String, Doubt>(), review.doubts)
    }

    @Test fun `AI返工仍对不上的才进待确认`() = runBlocking {
        // 场景：一题挑对了，另一题还是自己编的，编的那题保持原样等人确认，且只返工一轮（issue #185）
        var calls = 0
        val review = SourceRepair.rework(loose(), loose) {
            calls++
            """{"format":2,"fixes":[{"id":"q1","text":"区位是事物占有的场所"},{"id":"q2","text":"又编了一个说法"}]}"""
        }
        assertEquals(listOf("区位是事物占有的场所", "改写乙"), answers(review))
        assertEquals(setOf("q2"), review.doubts.keys)
        assertEquals(1, calls)
    }

    @Test fun `返工时断网不丢已有题目`() = runBlocking {
        // 场景：返工时连不上 AI，已转好的题原样保留，对不上的进待确认（issue #185）
        val before = loose()
        val review = SourceRepair.rework(before, loose) { throw IOException("断网") }
        assertEquals(before.bank, review.bank)
        assertEquals(setOf("q1", "q2"), review.doubts.keys)
    }

    @Test fun `导入时自动返工并补好步骤`() = runBlocking {
        // 场景：从文件导入，一题答案被改写、一道计算题只有结果；转完两题都可发布，进度里能看到核对和补步骤（issue #185）
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), "repair")
        val text = "什么是区位？\n区位是事物占有的场所\n计算：800 除以 300 的结果，保留两位小数\n约为 2.67"
        val messages = mutableListOf<String>()
        val row = CourseImporter(store) { message ->
            when {
                "整理目录" in message -> """{"format":2,"outline":[{"n":1,"head":"什么是区位？"},{"n":2,"head":"计算：800 除以 300"}]}"""
                "只核对" in message -> """{"format":2,"fixes":[{"id":"q1","text":"区位是事物占有的场所"}]}"""
                "只补计算步骤" in message -> """{"format":2,"steps":[{"id":"q2","lines":["S = P₁ ÷ P₂","S = 800 ÷ 300 ≈ 2.67"]}]}"""
                else -> """{"format":2,"questions":[{"id":"1","type":"short","prompt":"什么是区位？","reference":"改写甲"},
                    {"id":"2","type":"open","prompt":"计算：800 除以 300 的结果，保留两位小数","reference":"约为 2.67"}]}"""
            }
        }.run(CourseImportPlan.plan(listOf("地理.txt")), mapOf("地理.txt" to text.toByteArray())) { rows -> messages += rows.map { it.message } }.single()
        assertEquals("2 题 · 可发布", row.message)
        val questions = store.downloads("地理").single().bank.questions
        assertEquals(listOf("区位是事物占有的场所", "约为 2.67"), questions.map { it.reference })
        assertEquals("AI 补充步骤（原文没有）\nS = P₁ ÷ P₂\nS = 800 ÷ 300 ≈ 2.67", questions[1].explanation)
        assertTrue(messages.containsAll(listOf("正在核对原文 1 / 1", "正在补计算步骤 1 / 1")))
    }

    @Test fun `可能没抄全的答案请AI补全`() = runBlocking {
        // 场景：分点没有编号，AI 只抄了第一行；程序分不清后面是不是别的标题，请 AI 看原文补全，补不出也不麻烦人（issue #185）
        val text = "1、区域发展定位的原则有哪些？\n客观性原则\n全局性原则\n动态性原则\n2、什么是区位？\n事物占有的场所"
        val review = SourceText.review(bank(short("q1", "区域发展定位的原则有哪些？", "客观性原则"),
            short("q2", "什么是区位？", "事物占有的场所")), text)
        assertEquals(emptyMap<String, Doubt>(), review.doubts)
        val fixed = SourceRepair.rework(review, text) {
            """{"format":2,"fixes":[{"id":"q1","text":"客观性原则\n全局性原则\n动态性原则"}]}"""
        }
        assertEquals(listOf("客观性原则\n全局性原则\n动态性原则", "事物占有的场所"), answers(fixed))
        val kept = SourceRepair.rework(review, text) { """{"format":2,"fixes":[{"id":"q1","text":"事物占有的场所"}]}""" }
        assertEquals("客观性原则", kept.bank.questions[0].reference)
        assertEquals(emptyMap<String, Doubt>(), kept.doubts)
    }
}
