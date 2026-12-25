package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/** 程序取不回原文的题，请 AI 看着原文再挑一次。只有逐字核对通过的才换，其余保持原样等人确认。 */
internal object SourceRepair {
    private const val PAGE = 10

    private data class Task(val question: CourseQuestion, val field: String, val source: String)

    /** 只管题干和文字答案；选项、材料、公式图片对不上的 AI 也挑不出来。 */
    private fun task(q: CourseQuestion, doubt: Doubt, source: String): Task? {
        val field = when {
            doubt.reason == SourceText.ANSWER_REASON && !q.reference.isNullOrBlank() -> "答案"
            doubt.reason == SourceText.STEM_REASON && q.type != "blank" && SourceText.restore(source, q.prompt) == null -> "题干"
            else -> return null
        }
        return SourceText.context(source, q)?.let { Task(q, field, it) }
    }

    suspend fun rework(review: SourceReview, source: String, progress: (Int, Int) -> Unit = { _, _ -> },
                       ask: suspend (String) -> String): SourceReview {
        val byId = review.bank.questions.associateBy { it.id }
        val tasks = review.doubts.mapNotNull { (id, doubt) -> byId[id]?.let { task(it, doubt, source) } } +
            review.partial.mapNotNull { id -> byId[id]?.let { q -> SourceText.context(source, q)?.let { Task(q, "答案", it) } } }
        val fixed = mutableMapOf<String, CourseQuestion>()
        val pages = tasks.chunked(PAGE)
        for ((n, page) in pages.withIndex()) {
            progress(n + 1, pages.size)
            val picked = try {
                parse(ask(message(page)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 断网或回复坏了：这一页保持原样，进待确认，不影响已经转好的题。
                continue
            }
            for (task in page) {
                val text = picked[task.question.id]?.takeIf { SourceText.contains(task.source, it) } ?: continue
                // 查漏的题只能补长，不能换成别的。
                if (task.question.id in review.partial && !SourceText.contains(text, task.question.reference.orEmpty())) continue
                val candidate = if (task.field == "答案") task.question.copy(reference = text) else {
                    // 题干换得面目全非，多半挑成了别的题。
                    if (SourceText.likeness(task.question.prompt, text) < 0.4) continue
                    task.question.copy(prompt = text)
                }
                val checked = SourceText.review(review.bank.copy(questions = listOf(candidate), concepts = emptyList()), source)
                if (checked.doubts.isEmpty()) fixed[task.question.id] = checked.bank.questions.single()
            }
        }
        if (fixed.isEmpty()) return review
        val terms = fixed.values.filter { it.term != null }.associate { it.term to it.reference }
        return SourceReview(review.bank.copy(
            questions = review.bank.questions.map { fixed[it.id] ?: it },
            concepts = review.bank.concepts.map { c -> terms[c.term.trim()]?.let { c.copy(definition = it) } ?: c },
        ), review.doubts - fixed.keys, review.partial - fixed.keys)
    }

    private fun message(page: List<Task>): String {
        val items = JSONArray()
        page.forEach { task ->
            items.put(JSONObject().put("id", task.question.id).put("要改的", task.field).put("题干", task.question.prompt)
                .put("现在的内容", if (task.field == "答案") task.question.reference else task.question.prompt)
                .put("原文", task.source))
        }
        return """本次不出题，只核对。下面每道题「要改的」那一项和原文对不上，或者可能没抄全。请从该题的「原文」里找到它对应的完整内容，""" +
            """从头到尾逐字抄出来，保留分值、序号和换行，不改写、不合并、不补写，不要抄进下一道题。原文里没有就写空字符串。""" +
            """只输出 {"format":2,"fixes":[{"id":"q1","text":"抄出的原文"}]}。题目：$items"""
    }

    private fun parse(reply: String): Map<String, String> {
        val fixes = JSONObject(AiQuestionDraft.body(reply)).optJSONArray("fixes") ?: return emptyMap()
        return (0 until fixes.length()).mapNotNull { fixes.optJSONObject(it) }
            .associate { it.optString("id") to it.optString("text") }.filterValues(String::isNotBlank)
    }
}
