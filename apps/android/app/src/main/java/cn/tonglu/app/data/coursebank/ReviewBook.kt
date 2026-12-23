package cn.tonglu.app.data.coursebank

import cn.tonglu.app.data.listening.QuestionAttempt

enum class ReviewTab(val title: String) { Wrong("错题"), Favorite("收藏"), Mastered("已掌握") }

data class ReviewItem(
    val saved: SavedBank, val question: CourseQuestion, val last: QuestionAttempt?,
    val wrongCount: Int, val guessed: Boolean, val favorite: Boolean,
) {
    /** 不同题库的题号会重复，跨题库时一律用这个键。 */
    val key get() = "${saved.info.id}:${question.id}"
    val course get() = saved.info.courseName
}

/**
 * 复习本：错题、收藏和已掌握都从作答记录现算，不另存一份。
 *
 * 错题看最近一次作答：答错，或答对但标了「蒙的」（记的是那次作答的 ID）。
 * 之后再答对，最近一次作答换了，题目自然转入已掌握。
 */
class ReviewBook(private val items: Map<ReviewTab, List<ReviewItem>> = emptyMap()) {
    /** course 为空表示全部课程。 */
    fun pick(tab: ReviewTab, course: String? = null): List<ReviewItem> {
        val rows = items[tab].orEmpty()
        val key = course?.let(::courseKeyOf) ?: return rows
        return rows.filter { courseKeyOf(it.course) == key }
    }

    /** 当前分类里有题的课程和题数，题多的在前。 */
    fun courses(tab: ReviewTab): List<Pair<String, Int>> = items[tab].orEmpty()
        .groupBy { courseKeyOf(it.course) }.values.map { it.first().course to it.size }
        .sortedByDescending { it.second }

    companion object {
        fun of(banks: List<SavedBank>, attempts: List<QuestionAttempt>,
               favorites: (String) -> Set<String>, guessed: (String) -> Set<String>): ReviewBook {
            val history = attempts.groupBy { it.questionKey }
            val all = banks.flatMap { saved ->
                val liked = favorites(saved.info.id)
                val guesses = guessed(saved.info.id)
                saved.bank.questions.map { question ->
                    val rows = history["${saved.info.id}:${question.id}"].orEmpty()
                    val last = rows.maxByOrNull { it.answeredAt }
                    ReviewItem(saved, question, last, rows.count { !it.correct || it.id in guesses },
                        last != null && last.correct && last.id in guesses, question.id in liked)
                }
            }
            val (missed, right) = all.filter { it.wrongCount > 0 }
                .sortedByDescending { it.last!!.answeredAt }
                .partition { !it.last!!.correct || it.guessed }
            return ReviewBook(mapOf(ReviewTab.Wrong to missed, ReviewTab.Favorite to all.filter { it.favorite },
                ReviewTab.Mastered to right))
        }
    }
}

/** 一次跨题库重练。题号换成「题库:题号」避免撞号，作答和收藏仍写回原题库。 */
class ReviewSet(val title: String, items: List<ReviewItem>) {
    private val origins = items.associateBy { it.key }
    val favorites = items.filter { it.favorite }.mapTo(mutableSetOf()) { it.key }.toSet()
    val saved: SavedBank

    init {
        val questions = items.map { item ->
            item.question.copy(id = item.key, materialId = item.question.materialId?.let { "${item.saved.info.id}:$it" })
        }
        val materials = items.map { it.saved }.distinctBy { it.info.id }.flatMap { source ->
            source.bank.materials.map { it.copy(id = "${source.info.id}:${it.id}") }
        }
        val info = CourseBankInfo(ID, "复习本", title, null, 0, questions.size,
            questions.groupingBy { it.type }.eachCount(), "", 0, 0, null, mine = true, starred = false)
        saved = SavedBank(info, CourseBank(materials, questions))
    }

    fun origin(id: String) = origins.getValue(id)

    /** 把原题库的作答记录对到这一组题上，总结页的累计数据才有依据。 */
    fun history(rows: List<QuestionAttempt>) = rows.filter { it.questionKey in origins }
        .map { it.copy(questionId = it.questionKey, questionKey = "$ID:${it.questionKey}") }

    companion object { const val ID = "review" }
}

/** 把作答记录里的选择还原成文字。填空没有存原文，返回空。 */
fun CourseQuestion.chosenText(chosen: Int): String? = when (type) {
    "judge" -> choiceRows().find { it.index == chosen }?.value
    "single" -> optionText(chosen)
    "multi" -> if (chosen <= 0) null else options.indices.filter { it < 31 && chosen shr it and 1 == 1 }
        .mapNotNull(::optionText).joinToString("、").ifBlank { null }
    "blank" -> null
    else -> SelfRating.entries.find { it.chosen == chosen }?.let { "自评 · ${it.label}" }
}

/** 带选项内容的正确答案；简答类返回参考答案。 */
fun CourseQuestion.rightText(): String = when (type) {
    "single", "multi" -> choices.mapNotNull(::optionText).joinToString("、")
    else -> answerText().ifBlank { points.joinToString("\n") }
}

private fun CourseQuestion.optionText(index: Int) =
    options.getOrNull(index)?.let { "${if (index < 26) 'A' + index else index + 1} $it" }
