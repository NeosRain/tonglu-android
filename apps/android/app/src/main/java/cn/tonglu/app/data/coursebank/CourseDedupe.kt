package cn.tonglu.app.data.coursebank

import java.text.Normalizer

/** 能不能判分：客观题要有答案；主观题本来就靠自评，没有参考答案也能自评。 */
fun CourseQuestion.gradable(): Boolean = type in setOf("short", "essay", "open") || hasAnswer()

fun CourseQuestion.hasAnswer(): Boolean = when (type) {
    "single", "multi" -> choices.isNotEmpty()
    "judge" -> judge != null
    "blank" -> blanks.isNotEmpty() && blanks.all { group -> group.isNotEmpty() && group.none(String::isBlank) }
    "short", "essay", "open" -> !reference.isNullOrBlank() || points.isNotEmpty()
    else -> false
}

/** 带答案版和空白版里的同一道题只留一道，有答案的优先，其余保持原顺序。 */
object CourseDedupe {
    private val number = Regex("""^\s*(第\s*\d+\s*题|[（(]\d+[)）]|\d+[.．、:：)）])\s*""")

    fun key(prompt: String): String = Normalizer.normalize(prompt.replace(number, ""), Normalizer.Form.NFKC)
        .filter(Char::isLetterOrDigit).lowercase()

    data class Merged(val bank: CourseBank, val duplicates: Int)

    fun merge(bank: CourseBank): CourseBank = mergeWithCount(bank).bank

    fun mergeWithCount(bank: CourseBank): Merged {
        val picked = linkedMapOf<String, CourseQuestion>()
        var duplicates = 0
        for (q in bank.questions) {
            val key = key(q.prompt).ifEmpty { q.id }
            val old = picked[key]
            if (old == null) picked[key] = q else {
                duplicates++
                if (!old.hasAnswer() && q.hasAnswer()) picked[key] = q
            }
        }
        // 别的文件里已经有完整的这道题，就不再留「没识别出来」的占位。
        val lost = picked.filter { (key, q) -> q.type.isEmpty() && picked.keys.any { it != key && it.startsWith(key) } }.keys
        picked.keys.removeAll(lost)
        val questions = picked.values.mapIndexed { i, q -> q.copy(id = "q${i + 1}") }
        val used = questions.mapNotNull { it.materialId }.toSet()
        val concepts = bank.concepts.distinctBy { it.term.trim() }.mapIndexed { i, c -> c.copy(id = "c${i + 1}") }
        return Merged(bank.copy(materials = bank.materials.filter { it.id in used }, questions = questions, concepts = concepts),
            duplicates)
    }
}
