package cn.tonglu.app.data.coursebank

import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/** 原文只写了结果的计算题，请 AI 补步骤。步骤只进解析并标明来源，参考答案一个字都不动。 */
internal object CalcSteps {
    const val LABEL = "AI 补充步骤（原文没有）"
    private const val PAGE = 5
    private val number = Regex("""[-−]?\d+(?:\.\d+)?""")
    private val equals = Regex("""[=＝≈]""")
    private val operator = Regex("""[+＋×÷*/√∑Σ^]|\d\s*[-−]\s*\d""")

    private fun hasFormula(text: String) = equals.containsMatchIn(text) && operator.containsMatchIn(text)

    fun needed(q: CourseQuestion): Boolean {
        val answer = q.reference.orEmpty()
        // 两边都要有数字：题干没有数据的开放题不是计算题。
        return q.type == "open" && q.explanation == null && number.containsMatchIn(answer) &&
            number.findAll(q.prompt).count() >= 2 && !hasFormula(answer)
    }

    private fun numbers(text: String) = number.findAll(text.replace(",", "")).map { BigDecimal(it.value.replace('−', '-')) }.toList()

    /** 步骤最后算出的数，按原答案的小数位四舍五入后要和原答案里的某个数相等。 */
    fun matches(steps: List<String>, answer: String): Boolean {
        val result = numbers(steps.lastOrNull(::hasFormula)?.split(equals)?.last().orEmpty()).firstOrNull() ?: return false
        return numbers(answer).any { result.setScale(it.scale(), RoundingMode.HALF_UP).compareTo(it) == 0 }
    }

    suspend fun fill(bank: CourseBank, skip: Set<String>, progress: (Int, Int) -> Unit = { _, _ -> },
                     ask: suspend (String) -> String): CourseBank {
        val pages = bank.questions.filter { it.id !in skip && needed(it) }.chunked(PAGE)
        val added = mutableMapOf<String, String>()
        for ((n, page) in pages.withIndex()) {
            progress(n + 1, pages.size)
            try {
                val steps = parse(ask(message(page, bank)))
                for (q in page) {
                    val lines = steps[q.id].orEmpty().map(String::trim).filter(String::isNotEmpty)
                    if (matches(lines, q.reference.orEmpty())) added[q.id] = (listOf(LABEL) + lines).joinToString("\n")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                continue // 没补上就照原文，不提示也不要用户补。
            }
        }
        return if (added.isEmpty()) bank else bank.copy(questions = bank.questions.map { q ->
            added[q.id]?.let { q.copy(explanation = it) } ?: q
        })
    }

    private fun message(page: List<CourseQuestion>, bank: CourseBank): String {
        val items = JSONArray()
        page.forEach { q ->
            val item = JSONObject().put("id", q.id).put("题干", q.prompt).put("答案", q.reference)
            bank.materials.find { it.id == q.materialId }?.let { item.put("材料", it.content) }
            items.put(item)
        }
        return """本次不出题，只补计算步骤。下面的计算题只有结果，请写出能照抄到卷子上的步骤：一行一个算式，先写公式再代入数字，""" +
            """最后一行算出答案里的结果。不改答案；算不出同样的结果就给空数组。公式写成纯文本，不用 LaTeX。""" +
            """只输出 {"format":2,"steps":[{"id":"q1","lines":["第一行算式","第二行算式"]}]}。题目：$items"""
    }

    private fun parse(reply: String): Map<String, List<String>> {
        val steps = JSONObject(AiQuestionDraft.body(reply)).optJSONArray("steps") ?: return emptyMap()
        return (0 until steps.length()).mapNotNull { steps.optJSONObject(it) }.associate { item ->
            val lines = item.optJSONArray("lines") ?: JSONArray()
            item.optString("id") to (0 until lines.length()).map { lines.optString(it) }
        }
    }
}
