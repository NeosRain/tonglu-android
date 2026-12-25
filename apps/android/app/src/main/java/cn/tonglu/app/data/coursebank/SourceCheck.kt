package cn.tonglu.app.data.coursebank

/** 只核对有明确标题、题号的主观题。目录没有 type，只按题头核对，出题后再按题型抵扣改写。 */
internal object SourceCheck {
    private val section = Regex("""^(?:[一二三四五六七八九十百]+[、.．：:\s]|第[一二三四五六七八九十百\d]+大题[、.．：:]?|[（(][一二三四五六七八九十]+[）)])\s*""")
    private val checkedTitles = setOf("名词解释", "解释名词", "简答", "问答", "论述", "计算")
    private val title = Regex("""^(${checkedTitles.joinToString("|")}|单项选择|多项选择|单选|多选|选择|判断|填空|材料分析|案例分析|综合)题?(?:\s*[：:（(【\s].*)?$""")
    private val numbered = Regex("""^(?:第\s*|[（(])?(\d{1,5})\s*(?:题\s*[、.．：:]?|[、.．:：)）])\s*(.+)$""")
    private val brackets = Regex("""[（(][^（）()]*[）)]""")

    private fun key(text: String) = CourseDedupe.key(text.withoutTermPrefix().replace(brackets, ""))

    data class Item(val title: String, val number: Int, val prompt: String) {
        val key = SourceCheck.key(prompt)
        val kind = when (title) {
            "名词解释", "解释名词" -> "term"
            "论述" -> "essay"
            "计算" -> "open"
            else -> "short"
        }
    }

    /**
     * 一串题号里哪些是题、哪些是答案分点。题号逐个加 1；中途回到 1 的是上一题的分点，
     * 一直到题号接回原序列。分点数到了下一题的题号时看后面：接着又出现同一个题号，
     * 或者到这个大题结束都没接回去，就还是分点。
     */
    private fun questions(run: List<Item>): List<Item> {
        val out = mutableListOf<Item>()
        var last = 0
        var point = 0 // 正在数的分点，0 表示不在分点里
        run.forEachIndexed { i, item ->
            val n = item.number
            val next = last + 1
            val inPoints = point > 0 && n == point + 1 && (n != next || run.pointsGoOn(i))
            when {
                last > 0 && n == 1 -> point = 1
                inPoints -> point = n
                n == next || n > next && point == 0 || last == 0 -> { out += item; last = n; point = 0 }
            }
        }
        return out
    }

    private fun List<Item>.pointsGoOn(start: Int): Boolean {
        var end = start + 1
        while (end < size && this[end].number == this[end - 1].number + 1) end++
        return end == size || this[end].number == this[start].number
    }

    // 分段可能切在同一大题中间；同一大题也常分几页各写一次标题，题号接着往下排。
    fun sections(parts: List<String>): List<List<Item>> {
        val runs = mutableListOf<MutableList<Pair<Int, Item>>>()
        var current: String? = null
        var fresh = true // 刚遇到标题或新文件
        var newFile = true
        var bracketed = false
        parts.forEachIndexed { part, text ->
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                val heading = line.replaceFirst(section, "").trimStart()
                val name = title.matchEntire(heading)?.groupValues?.get(1)
                val file = line.startsWith("=== 文件：")
                if (heading != line || name != null || file) {
                    current = name?.takeIf { it in checkedTitles }
                    fresh = true
                    if (file) newFile = true
                    continue
                }
                val label = current ?: continue
                val match = numbered.matchEntire(line) ?: continue
                val number = match.groupValues[1].toInt()
                val item = Item(label, number, match.groupValues[2].trim().let {
                    if (label == "名词解释" || label == "解释名词") it.substringBefore('：').substringBefore(':').trim() else it
                })
                val bracket = line[0] in "（("
                // 题用「3、」时，「（3）」是答案分点，反过来也一样。
                if (!newFile && !(fresh && number == 1) && runs.last().last().second.title == label && bracket != bracketed) continue
                if (newFile || fresh && (number == 1 || runs.last().last().second.title != label)) runs += mutableListOf<Pair<Int, Item>>().also { bracketed = bracket }
                runs.last() += part to item
                fresh = false
                newFile = false
            }
        }
        val kept = runs.flatMap { run ->
            val real = questions(run.map { it.second }).toCollection(java.util.Collections.newSetFromMap(java.util.IdentityHashMap()))
            run.filter { it.second in real }
        }
        return parts.indices.map { part ->
            kept.filter { it.first == part }.map { it.second }.filter { it.key.isNotEmpty() }.distinctBy { it.key }
        }
    }

    fun missing(items: List<Item>, heads: List<String>, concepts: Collection<CourseConcept>): List<Item> {
        val keys = (heads.map(::key) + concepts.map { key(it.term) }).toSet()
        return items.filterNot { it.key in keys || it.prompt.length > 20 && key(it.prompt.take(20)) in keys }
    }

    fun notice(files: List<String>, bank: CourseBank): String? {
        val items = sections(files).flatten().distinctBy { it.key }
        if (items.isEmpty()) return null
        val found = bank.questions.filter { it.type.isNotEmpty() }.associate { key(it.prompt) to it.kind }.toMutableMap()
        bank.concepts.forEach { found[key(it.term)] = "term" }
        val unmatched = items.filter { found.remove(it.key) == null }
        val spare = found.values.groupingBy { it }.eachCount().toMutableMap()
        val lost = unmatched.filter {
            val count = spare[it.kind] ?: 0
            if (count > 0) spare[it.kind] = count - 1
            count == 0
        }
        if (lost.isEmpty()) return null
        var previous = ""
        return lost.take(5).joinToString("、", "可能漏了 ${lost.size} 题：") {
            val label = if (it.title == previous) "" else it.title + "题"
            previous = it.title
            "${label}第 ${it.number} 题「${it.prompt}」"
        }
    }
}
