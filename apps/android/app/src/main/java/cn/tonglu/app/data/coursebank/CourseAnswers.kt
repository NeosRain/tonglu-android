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
