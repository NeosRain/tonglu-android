package cn.tonglu.app.data.coursebank

fun CourseQuestion.withAnswer(raw: String): CourseQuestion {
    val answer = raw.trim()
    return when (type) {
        "single", "multi" -> copy(choices = answer.uppercase().filterNot { it in " |,，、" }
            .map { if (it in 'A'..'Z') it - 'A' else -1 })
        "judge" -> copy(judge = when (answer.lowercase()) {
            "对", "正确", "true", "1", "√" -> true
            "错", "错误", "false", "0", "×" -> false
            else -> null
        })
        "blank" -> copy(blanks = answer.split('|').map { it.split('；').map(String::trim) })
        else -> copy(reference = raw)
    }
}

/** 选项按显示顺序排列；下标是写进作答记录的值（判断题 1=对，0=错），不随显示顺序变。 */
fun CourseQuestion.choiceRows(): List<IndexedValue<String>> =
    if (type == "judge") listOf(IndexedValue(1, "对"), IndexedValue(0, "错")) else options.withIndex().toList()

fun CourseQuestion.answerText(): String = when (type) {
    "single", "multi" -> choices.joinToString("、") {
        when (it) {
            in 0..25 -> ('A' + it).toString()
            in options.indices -> (it + 1).toString()
            else -> "?"
        }
    }
    "judge" -> judge?.let { if (it) "对" else "错" }.orEmpty()
    "blank" -> blanks.joinToString(" | ") { it.joinToString(" 或 ") }
    else -> reference.orEmpty()
}
