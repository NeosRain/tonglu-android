package cn.tonglu.app.data.coursebank

/** 只核对有明确标题、题号的主观题。目录没有 type，只按题头核对，出题后再按题型抵扣改写。 */
internal object SourceCheck {
    private val section = Regex("""^(?:[一二三四五六七八九十百]+[、.．：:\s]|第[一二三四五六七八九十百\d]+大题[、.．：:]?|[（(][一二三四五六七八九十]+[）)])\s*""")
    private val checkedTitles = setOf("名词解释", "解释名词", "简答", "问答", "论述", "计算")
    private val title = Regex("""^(${checkedTitles.joinToString("|")}|单项选择|多项选择|单选|多选|选择|判断|填空|材料分析|案例分析|综合)题?(?:\s*[：:（(【\s].*)?$""")
    private val numbered = Regex("""^(?:第\s*|[（(])?(\d{1,5})\s*(?:题\s*[、.．：:]?|[、.．:：)）])\s*(.+)$""")
    private val brackets = Regex("""[（(][^（）()]*[）)]""")
    private data class Block(val title: String, val lines: MutableList<String>)

    /** 大题标题、章节标题或下一个文件。 */
    fun isTitle(line: String): Boolean = line.trim().let {
        it.startsWith("=== 文件：") || title.matches(it.replaceFirst(section, "").trimStart())
    }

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

    private fun blocks(parts: List<String>): List<Block> {
        val out = mutableListOf<Block>()
        var current: Block? = null
        fun close() {
            current?.let { block -> if (block.lines.any(String::isNotBlank)) out += block }
            current = null
        }
        parts.forEach { part ->
            for (raw in part.lineSequence()) {
                val line = raw.trim()
                val heading = line.replaceFirst(section, "").trimStart()
                val name = title.matchEntire(heading)?.groupValues?.get(1)
                if (line.startsWith("=== 文件：")) {
                    close()
                    continue
                }
                if (heading != line || name != null) {
                    close()
                    if (name != null) current = Block(name, mutableListOf())
                    continue
                }
                current?.lines?.add(line)
            }
        }
        close()
        return out
    }

    private fun covered(block: Block, bank: CourseBank): Boolean {
        val content = CourseDedupe.key(block.lines.joinToString("\n"))
        if (content.isEmpty()) return false
        fun hit(value: String?): Boolean {
            val normalized = CourseDedupe.key(value?.withoutTermPrefix().orEmpty())
            // 太短的词在哪都能碰上，不能说明这块转出来了。
            return normalized.length >= minOf(6, content.length) && normalized in content || content.length >= 8 && content in normalized
        }
        return bank.questions.any { q ->
            q.type.isNotEmpty() && (hit(q.prompt) || hit(q.reference) ||
                q.reference.orEmpty().split('\n', '。', '；', '：').any { CourseDedupe.key(it).length >= 8 && hit(it) } || hit(q.term) || q.options.any(::hit) || hit(q.explanation))
        } || bank.materials.any { hit(it.content) } || bank.concepts.any { hit(it.term) || hit(it.definition) }
    }

    fun notice(files: List<String>, bank: CourseBank): String? {
        val items = sections(files).flatten().distinctBy { it.key }
        val found = bank.questions.filter { it.type.isNotEmpty() }.associate { key(it.prompt) to it.kind }.toMutableMap()
        bank.concepts.forEach { found[key(it.term)] = "term" }
        val unmatched = items.filter { found.remove(it.key) == null }
        val spare = found.values.groupingBy { it }.eachCount().toMutableMap()
        val lost = unmatched.filter {
            val count = spare[it.kind] ?: 0
            if (count > 0) spare[it.kind] = count - 1
            count == 0
        }
        val lostNotice = if (lost.isEmpty()) null else {
            var previous = ""
            lost.take(5).joinToString("、", "可能漏了 ${lost.size} 题：") {
                val label = if (it.title == previous) "" else it.title + "题"
                previous = it.title
                "${label}第 ${it.number} 题「${it.prompt}」"
            }
        }
        val emptyBlocks = blocks(files)
            // 简答、名词解释等有题号的已经逐题核对过；材料分析等大题里的编号往往只是答题步骤，按整块看。
            .filterNot { block -> block.title in checkedTitles && block.lines.any { numbered.matchEntire(it) != null } }
            // 只有「1-5 ABCDE」「1.√」的是答案页，不是漏题。
            .filterNot { block -> block.lines.joinToString("").count { it.isLetter() && it !in 'A'..'H' && it !in "对错正确误答案" } < 6 }
            .filterNot { covered(it, bank) }
            .map { "「${it.title}题」这部分没有转出题目" }
            .distinct()
        val emptyNotice = emptyBlocks.takeIf { it.isNotEmpty() }?.joinToString("；")
        return listOfNotNull(lostNotice, emptyNotice).takeIf { it.isNotEmpty() }?.joinToString("；")
    }
}
