package cn.tonglu.app.data.coursebank

import org.apache.commons.csv.CSVFormat

data class CsvImport(val drafts: List<DraftQuestion>, val errors: List<String>)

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

object CourseBankCsv {
    const val HEADER = "题型,题干,选项,答案,解析,章节"

    fun parse(text: String): CsvImport {
        val drafts = mutableListOf<DraftQuestion>()
        val errors = mutableListOf<String>()
        CSVFormat.DEFAULT.parse(text.removePrefix("\uFEFF").reader()).use { rows ->
            try {
                for (row in rows) {
                    val cells = row.map(String::trim)
                    if (row.recordNumber == 1L && cells.first() == "题型") continue
                    if (cells.size != 6) {
                        errors += "第 ${row.recordNumber} 行需要 6 列"
                        continue
                    }
                    val type = courseTypes.entries.find { it.value == cells[0].removeSuffix("题") }?.key ?: cells[0]
                    val question = CourseQuestion("q${drafts.size + 1}", type, cells[1],
                        options = if (cells[2].isBlank()) emptyList() else cells[2].split('|').map(String::trim),
                        explanation = cells[4].ifBlank { null }, tags = listOf(cells[5]).filter(String::isNotBlank))
                    drafts += DraftQuestion.of(question.withAnswer(cells[3]))
                }
            } catch (e: java.io.UncheckedIOException) {
                errors += "第 ${rows.currentLineNumber} 行 CSV 格式错误，已保留前面的题目"
            }
        }
        return CsvImport(drafts, errors)
    }
}
