package cn.tonglu.app.data.coursebank

/** 题目与答案的显示结构。只换排法：每个字都来自原文，认不准就整段照原样放。 */
internal sealed interface QuizBlock {
    data class Paragraph(val text: String) : QuizBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : QuizBlock
    data class Formula(val lines: List<String>) : QuizBlock
    data class Values(val items: List<String>) : QuizBlock
    data class Bullets(val items: List<String>) : QuizBlock
    data class Step(val number: Int?, val title: String?, val body: List<QuizBlock>) : QuizBlock
    data class Conclusion(val label: String, val text: String) : QuizBlock
    /** 自带 Markdown 表格或 LaTeX 的内容，交给现成的 MarkdownBody。 */
    data class Rich(val markdown: String) : QuizBlock
}

private const val NUM = "[-−]?\\d+(?:\\.\\d+)?%?"
private const val NUMS = "$NUM(?:\\s*[、，,]\\s*$NUM){2,}"
private val latex = Regex("\\$[^$\\n]*[\\\\^_=][^$\\n]*\\$|\\$\\$|\\\\\\(|\\\\\\[|\\\\frac|\\\\sqrt")
private val pipeTable = Regex("(?m)^\\s*\\|?\\s*:?-{3,}:?\\s*\\|")

private fun rich(text: String) = latex.containsMatchIn(text) || pipeTable.containsMatchIn(text)

// ---------- 题干 ----------

private class Region(val start: Int, val end: Int, val table: QuizBlock.Table)

internal fun promptBlocks(source: String): List<QuizBlock> {
    val text = source.trim()
    if (rich(text)) return listOf(QuizBlock.Rich(text))
    val region = matrixRegion(text) ?: bracketRegion(text) ?: pairedRegion(text) ?: yearRegion(text)
        ?: return paragraph(breakItems(text))
    val before = text.substring(0, region.start).trimEnd()
    val lead = if (before.isEmpty() || before.last() in "：:。；，") before else "$before："
    val after = text.substring(region.end).trimStart { it in "。，；、,; \n" }
    return paragraph(breakItems(lead)) + region.table + paragraph(breakItems(after))
}

private fun paragraph(text: String) = if (text.isBlank()) emptyList() else listOf(QuizBlock.Paragraph(text.trim()))

private fun numbers(text: String) = Regex(NUM).findAll(text).map { it.value }.toList()

private val matrix = Regex("\\[\\s*\\[[^\\[\\]]+\\](?:\\s*[,，;；]\\s*\\[[^\\[\\]]+\\])+\\s*\\]")

private fun matrixRegion(text: String): Region? {
    val hit = matrix.find(text) ?: return null
    val rows = Regex("\\[([^\\[\\]]+)\\]").findAll(hit.value).map { numbers(it.groupValues[1]) }.toList()
    if (rows.first().size < 2 || rows.any { it.size != rows.first().size }) return null
    return Region(hit.range.first, hit.range.last + 1, QuizBlock.Table(
        listOf("") + rows.first().indices.map { "第${it + 1}列" },
        rows.mapIndexed { i, row -> listOf("第${i + 1}行") + row }))
}

private class Series(val start: Int, val end: Int, val label: String, val values: List<String>)

/** 从第一组起，取首尾相接（中间只有分隔符）且数目相同的几组。 */
private fun joined(text: String, all: List<Series>): List<Series>? {
    for (i in all.indices) {
        val run = mutableListOf(all[i])
        for (next in all.drop(i + 1)) {
            val gap = text.substring(run.last().end, next.start)
            if (next.values.size != all[i].values.size || gap.any { it !in "、，；,; \n" }) break
            run += next
        }
        if (run.size >= 2) return run
    }
    return null
}

private val bracket = Regex("([^、，；。：:,;\\[\\]\\n]{1,12}?)\\s*(?:→|=|为)?\\s*\\[\\s*($NUM(?:\\s*[、，,]\\s*$NUM)+)\\s*\\]")

private fun bracketRegion(text: String): Region? {
    val run = joined(text, bracket.findAll(text).map {
        Series(it.range.first, it.range.last + 1, it.groupValues[1].trim(), numbers(it.groupValues[2]))
    }.toList()) ?: return null
    val size = run.first().values.size
    val labels = run.map { it.label }
    val square = size == run.size && Regex("转移|→").containsMatchIn(text)
    val noun = Regex("${size}个([\\u4e00-\\u9fa5]{2,4})的").find(text)?.groupValues?.get(1)
    val header = when {
        square -> listOf("从 \\ 到") + labels
        noun != null -> listOf("") + (1..size).map { "$noun$it" }
        else -> listOf("") + (1..size).map { "$it" }
    }
    return Region(run.first().start, run.last().end, QuizBlock.Table(header, run.map { listOf(it.label) + it.values }))
}

private val colonSeries = Regex("([^，。；：:、\\n]{1,24})[：:]\\s*($NUMS)(?![\\d.])")
private val respectively = Regex("([^，。；、\\n]{2,40}?)(?:分别|依次)为[：:]?\\s*($NUMS)(?![\\d.])")

private fun pairedRegion(text: String): Region? {
    val run = joined(text, colonSeries.findAll(text).map {
        Series(it.range.first, it.range.last + 1, it.groupValues[1].trim(), numbers(it.groupValues[2]))
    }.toList()) ?: joined(text, respectively.findAll(text).map {
        // 「某省三个经济区的地区生产总值」只取最后一个「的」后面当表头
        val raw = it.groupValues[1]
        val cut = raw.lastIndexOf('的') + 1
        Series(it.range.first + cut, it.range.last + 1, raw.substring(cut).trim(), numbers(it.groupValues[2]))
    }.toList()) ?: return null
    val rows = run.map { listOf(it.label) + it.values }
    return Region(run.first().start, run.last().end, QuizBlock.Table(rows.first(), rows.drop(1)))
}

private fun yearRegion(text: String): Region? {
    val years = Regex("(\\d{4})年?\\s*[—–~～-]+\\s*(\\d{4})年").find(text) ?: return null
    val range = years.groupValues[1].toInt()..years.groupValues[2].toInt()
    val hit = Regex("(?:分别|依次)为[：:]?\\s*($NUMS)(?![\\d.])").find(text, years.range.last) ?: return null
    val values = numbers(hit.groupValues[1])
    if (values.size != range.count()) return null
    return Region(hit.groups[1]!!.range.first, hit.range.last + 1,
        QuizBlock.Table(listOf("年份") + range.map(Int::toString), listOf(listOf("数值") + values)))
}

// ---------- 序号 ----------

private class Mark(val start: Int, val end: Int, val number: Int)

private val marker = Regex("[（(](\\d{1,2})[)）]|([①-⑳])|(?m)^[ \\t]*(\\d{1,2})[.、．](?!\\d)")

/** 真正的条目序号：在句子开头，并且从 1 起逐个递增。「式（1）」「x(1)」这类不算。 */
private fun marks(text: String): List<Mark> {
    val found = mutableListOf<Mark>()
    for (hit in marker.findAll(text)) {
        val previous = text.substring(0, hit.range.first).trimEnd(' ', '\t').lastOrNull()
        if (previous != null && previous !in "。；;：:，,、！？!?\n") continue
        val number = when {
            hit.groupValues[2].isNotEmpty() -> hit.groupValues[2][0] - '①' + 1
            else -> (hit.groupValues[1] + hit.groupValues[3]).toInt()
        }
        if (number == 1 || number == (found.lastOrNull()?.number ?: 0) + 1) found += Mark(hit.range.first, hit.range.last + 1, number)
    }
    return if (found.any { it.number == 2 }) found else emptyList()
}

private fun breakItems(text: String): String {
    val out = StringBuilder(text)
    marks(text).asReversed().forEach { if (it.start > 0 && text[it.start - 1] != '\n') out.insert(it.start, "\n") }
    return out.toString()
}

// ---------- 答案 ----------

private val equation = Regex("[=≈＝]")
private val calculated = Regex("[=≈＝]\\s*[-−]?[\\d(（√]")
private val closing = Regex("^(结论|含义|判断|判定|评价|排序|综上|答)\\s*[：:]\\s*")

internal fun answerBlocks(source: String): List<QuizBlock> {
    val text = source.trim()
    if (text.isEmpty()) return emptyList()
    if (rich(text)) return listOf(QuizBlock.Rich(text))
    val calc = calculated.findAll(text).count() >= 2
    val marks = marks(text)
    val blocks = when {
        marks.isNotEmpty() -> itemBlocks(text, marks, calc)
        calc -> text.lines().filter(String::isNotBlank).flatMap { split(it, "。") }.map { sentence(it) }
        else -> text.lines().filter(String::isNotBlank).flatMap(::prose)
    }
    return if (calc) number(if (marks.isEmpty()) conclude(blocks) else blocks) else blocks
}

private fun line(text: String): QuizBlock {
    val hit = closing.find(text.trim()) ?: return QuizBlock.Paragraph(text.trim())
    return QuizBlock.Conclusion(hit.groupValues[1], text.trim().substring(hit.range.last + 1))
}

private val label = Regex("(?:^|(?<=。))([^，。；：:、（(\\n]{2,12})[：:]")

/** 一段里有「原理区别：……。应用区别：……」这样的并列小标题时按小标题分段。 */
private fun prose(source: String): List<QuizBlock> {
    val text = source.trim()
    val heads = label.findAll(text).toList()
    if (heads.size < 2) return listOf(line(text))
    val out = mutableListOf<QuizBlock>()
    if (heads.first().range.first > 0) out += QuizBlock.Paragraph(text.substring(0, heads.first().range.first))
    heads.forEachIndexed { i, head ->
        val body = text.substring(head.range.last + 1, heads.getOrNull(i + 1)?.range?.first ?: text.length).trim()
        out += when {
            body.isEmpty() -> QuizBlock.Paragraph(head.value)
            closing.containsMatchIn(head.value) -> QuizBlock.Conclusion(head.groupValues[1], body)
            else -> QuizBlock.Step(null, head.groupValues[1], listOf(QuizBlock.Paragraph(body)))
        }
    }
    return out
}

private fun itemBlocks(text: String, marks: List<Mark>, calc: Boolean): List<QuizBlock> {
    val out = mutableListOf<QuizBlock>()
    var heading = text.substring(0, marks.first().start).trim()
    if (heading.isNotEmpty()) out += heading.lines().filter(String::isNotBlank)
        .flatMap { if (calc && calculated.containsMatchIn(it)) listOf(sentence(it)) else prose(it) }
    marks.forEachIndexed { i, mark ->
        val next = marks.getOrNull(i + 1)
        var body = text.substring(mark.end, next?.start ?: text.length).trim()
        heading = ""
        if (next?.number == 1) {
            // 「……评估。战略性：（1）……」里「战略性：」是下一组的小标题
            val cut = body.trimEnd('：', ':').lastIndexOfAny(charArrayOf('。', '\n')) + 1
            if (cut > 0 && body.last() in "：:") { heading = body.substring(cut).trim(); body = body.substring(0, cut).trim() }
        }
        val lines = body.lines().filter(String::isNotBlank).toMutableList()
        // 一组的最后一条后面另起的段落、「。作用：……」这样的新小标题，都不属于这一条
        val last = next == null || next.number == 1
        if (last && !calc && lines.isNotEmpty()) label.findAll(lines[0]).firstOrNull { it.range.first > 0 }?.let {
            lines.add(1, lines[0].substring(it.range.first))
            lines[0] = lines[0].substring(0, it.range.first)
        }
        out += item(mark.number, (if (last) lines.take(1) else lines).joinToString("\n"), calc)
        if (last) lines.drop(1).forEach { out += line(it) }
        if (heading.isNotEmpty()) out += QuizBlock.Paragraph(heading)
    }
    return out
}

private fun item(number: Int, source: String, calc: Boolean): QuizBlock.Step {
    val text = source.trim().trimEnd('；', ';')
    if (calc) (sentence(text) as? QuizBlock.Step)?.let { return it.copy(number = number) }
    val title = Regex("^([^：:。；;，,\\n]{2,24})[：:]\\s*(.+)$", RegexOption.DOT_MATCHES_ALL).find(text)
    val body = title?.groupValues?.get(2) ?: text
    val parts = split(body.trimEnd('。'), "；;")
    val content = if (title != null && parts.size >= 3 && '。' !in body.trimEnd('。')) QuizBlock.Bullets(parts)
        else QuizBlock.Paragraph(body)
    return QuizBlock.Step(number, title?.groupValues?.get(1), listOf(content))
}

/** 按分隔符拆开，括号里的不拆。 */
private fun split(text: String, separators: String): List<String> {
    val out = mutableListOf<String>()
    var depth = 0
    var from = 0
    text.forEachIndexed { i, c ->
        when {
            c in "(（[" -> depth++
            c in ")）]" -> depth = maxOf(0, depth - 1)
            depth == 0 && c in separators -> { out += text.substring(from, i); from = i + 1 }
        }
    }
    out += text.substring(from)
    return out.map(String::trim).filter(String::isNotEmpty)
}

private fun han(text: String) = text.count { it in '\u4e00'..'\u9fa5' }
private val inBrackets = Regex("\\([^()]*\\)|（[^（）]*）")
private fun isEquation(text: String) =
    equation.containsMatchIn(text.replace(inBrackets, "")) && han(text.replace(inBrackets, "")) <= 18 && '。' !in text

/** 一句计算：小标题 + 算式行；不像算式的部分保持成句。 */
private fun sentence(source: String): QuizBlock {
    val text = source.trim().trimEnd('。')
    closing.find(text)?.let { return QuizBlock.Conclusion(it.groupValues[1], text.substring(it.range.last + 1)) }
    Regex("^【([^】]+)】\\s*(.+)$").find(text)?.let {
        return QuizBlock.Step(null, it.groupValues[1], lines(it.groupValues[2]))
    }
    val whole = split(text, "；;")
    val title = Regex("^([^：:（(]{2,20})[：:]\\s*(.+)$").find(whole.first())
        ?.takeIf { whole.drop(1).none { part -> Regex("[：:]").containsMatchIn(part) } }
    if (title == null) return QuizBlock.Step(null, null, lines(text))
    return QuizBlock.Step(null, title.groupValues[1], lines(text.substring(title.groups[2]!!.range.first)))
}

private fun lines(text: String): List<QuizBlock> {
    val out = mutableListOf<QuizBlock>()
    fun formula(rows: List<String>) {
        val last = out.lastOrNull()
        when {
            rows.size >= 3 && rows.all { it.length <= 14 && equation.findAll(it).count() == 1 } -> out += QuizBlock.Values(rows)
            last is QuizBlock.Formula -> out[out.lastIndex] = QuizBlock.Formula(last.lines + rows)
            else -> out += QuizBlock.Formula(rows)
        }
    }
    split(text, "；;").forEach { part ->
        // 「F(j)=Σw·Z：区县1=……」公式和代入各占一行
        val pieces = split(part, "，").flatMap { piece ->
            val cut = piece.indexOf('：')
            if (cut > 0 && isEquation(piece.substring(0, cut)) && isEquation(piece.substring(cut + 1)))
                listOf(piece.substring(0, cut + 1), piece.substring(cut + 1)) else listOf(piece)
        }
        val rest = pieces.drop(1)
        when {
            pieces.all(::isEquation) -> formula(pieces)
            rest.size >= 2 && rest.all(::isEquation) -> { out += QuizBlock.Paragraph(pieces.first()); formula(rest) }
            else -> out += QuizBlock.Paragraph(part)
        }
    }
    return out
}

/** 最后一句如果是在下判断而不是继续算，就当结论。 */
private fun conclude(blocks: List<QuizBlock>): List<QuizBlock> {
    if (blocks.size < 2) return blocks
    val last = blocks.last() as? QuizBlock.Step ?: return blocks
    if (last.title != null || last.body.any { it !is QuizBlock.Paragraph }) return blocks
    val text = last.body.joinToString("；") { (it as QuizBlock.Paragraph).text }
    if (text.startsWith("（") || text.startsWith("(")) return blocks.dropLast(1) + QuizBlock.Paragraph(text)
    return blocks.dropLast(1) + QuizBlock.Conclusion("结论", text)
}

/** 补序号；只有一步就不编号。没有小标题、只有一句话的单步直接当段落。 */
private fun number(blocks: List<QuizBlock>): List<QuizBlock> {
    val loose = blocks.filterIsInstance<QuizBlock.Step>().filter { it.number == null }
    if (loose.isEmpty() || loose.size != blocks.count { it is QuizBlock.Step }) return blocks
    if (loose.size == 1) return blocks.flatMap { if (it is QuizBlock.Step && it.title == null) it.body else listOf(it) }
    var next = 0
    return blocks.map { if (it is QuizBlock.Step) it.copy(number = ++next) else it }
}

// ---------- 算式 ----------

internal sealed interface MathNode {
    data class Plain(val text: String) : MathNode
    data class Power(val text: String) : MathNode
    data class Fraction(val top: List<MathNode>, val bottom: List<MathNode>) : MathNode
}

private val lowered = "0123456789ijkmn".zip("₀₁₂₃₄₅₆₇₈₉ᵢⱼₖₘₙ").toMap()

/** S_i → Sᵢ：写明了下划线，正文里也能放心换。 */
internal fun marked(text: String): String =
    text.replace(Regex("(?<=[A-Za-z])_([0-9ijkmn]{1,2})(?![A-Za-z0-9_])")) { hit ->
        hit.groupValues[1].map(lowered::getValue).joinToString("")
    }

/** e1 → e₁、xi → xᵢ、S_i → Sᵢ，只用在算式里。 */
internal fun subscripts(text: String): String = marked(text)
    .replace(Regex("(?<![A-Za-z0-9.])([A-Za-zλσμ])(\\d{1,2})(?![\\d.A-Za-z%])")) { hit ->
        hit.groupValues[1] + hit.groupValues[2].map(lowered::getValue).joinToString("")
    }
    .replace(Regex("(?<![A-Za-z])wij(?![A-Za-z])"), "wᵢⱼ")
    .replace(Regex("(?<![A-Za-z])([xyzwpS])i(?![A-Za-z])"), "$1ᵢ")

/** 算式后面的长说明「（A=0 均匀，越大越集中）」单独放一行，不当算式拆。 */
internal fun mathNote(text: String): Pair<String, String?> {
    val note = Regex("（[^（）]{8,}）$").find(text)?.takeIf { it.range.first > 0 } ?: return text to null
    return text.substring(0, note.range.first).trim() to note.value
}

/** 断行单位：等号和它右边的内容不分开。 */
internal fun mathChunks(nodes: List<MathNode>): List<List<MathNode>> {
    val out = mutableListOf<MutableList<MathNode>>()
    nodes.flatMap { node ->
        if (node is MathNode.Plain) node.text.split(Regex("(?=[=≈＝])")).filter(String::isNotBlank).map { MathNode.Plain(it) }
        else listOf(node)
    }.forEach { node ->
        val head = (node as? MathNode.Plain)?.text?.first()
        val previous = out.lastOrNull()
        val open = previous?.last() as? MathNode.Plain
        if (previous == null || head != null && head in "=≈＝" || open == null || open.text.trim() !in setOf("=", "≈", "＝")) out += mutableListOf(node)
        else previous += node
    }
    return out
}

internal fun mathNodes(source: String): List<MathNode> = MathReader(subscripts(source)
    .replace(Regex("\\s*/\\s*"), "/")
    .replace(Regex("\\b(ln|log|exp)\\s+(?=[\\d(])"), "$1")
    .replace(Regex("\\s*([=≈＝])\\s*"), " $1 ")).read()

/** 只认「a/b」这一种结构，把它变成上下分数；单位（人/平方公里）和认不出的斜杠照原样。 */
private class MathReader(private val s: String) {
    private var i = 0

    fun read(): List<MathNode> = sequence(null)

    private fun sequence(close: Char?): List<MathNode> {
        val out = mutableListOf<MathNode>()
        var term = 0 // out 里当前乘积项的起点
        while (i < s.length && s[i] != close) {
            val c = s[i]
            when {
                c == '/' -> {
                    val top = out.subList(term, out.size).toList()
                    val mark = i++
                    val bottom = if (usable(top)) factor() else emptyList()
                    if (bottom.isEmpty()) { i = mark + 1; out += MathNode.Plain("/") } else {
                        while (out.size > term) out.removeAt(out.lastIndex)
                        out += MathNode.Fraction(strip(top), strip(bottom))
                    }
                }
                c in "×·*" -> { out += MathNode.Plain(c.toString()); i++ }
                else -> {
                    val atom = factor()
                    if (atom.isEmpty()) { out += MathNode.Plain(c.toString()); i++; term = out.size } else out += atom
                }
            }
        }
        return merge(out)
    }

    /** 紧挨着的一串：3.2、ln3、Σ(…)(…)²、√(…)。遇到运算符、汉字、空格停下。 */
    private fun factor(): List<MathNode> {
        val out = mutableListOf<MathNode>()
        while (i < s.length) {
            val c = s[i]
            if (c == '(') {
                if (!closes(i)) break
                i++
                val inner = sequence(')')
                i++
                out += MathNode.Plain("("); out += inner; out += MathNode.Plain(")")
            } else if (c == '^' && out.isNotEmpty() && i + 1 < s.length) {
                val end = if (s[i + 1] == '(') s.indexOf(')', i) else {
                    var e = i + 1
                    while (e + 1 < s.length && (s[e + 1].isLetterOrDigit() && s[e + 1] !in '\u4e00'..'\u9fa5')) e++
                    e
                }
                if (end < 0) break
                out += MathNode.Power(s.substring(i + 1, end + 1).removeSurrounding("(", ")"))
                i = end + 1
            } else if (c in "/×·*÷+＋-−=＝≈<>≤≥,，。；;：:、|（）)[]~～→" || c.isWhitespace() || c in '\u4e00'..'\u9fa5') break
            else { out += MathNode.Plain(c.toString()); i++ }
        }
        return out
    }

    /** 先确认括号配得上再往里读，漏了右括号的文字按原样放。 */
    private fun closes(open: Int): Boolean {
        var depth = 0
        for (at in open until s.length) when (s[at]) {
            '(' -> depth++
            ')' -> if (--depth == 0) return true
        }
        return false
    }

    private fun usable(top: List<MathNode>) = top.isNotEmpty() && top.none { it is MathNode.Fraction } &&
        !Regex("\\d(mm|cm|km|kg|m|g|t)$").containsMatchIn(top.joinToString("") { (it as? MathNode.Plain)?.text.orEmpty() })

    /** 整个分子（分母）只是一对括号时，分数线已经表达了括号。 */
    private fun strip(nodes: List<MathNode>): List<MathNode> {
        if (nodes.size < 3 || nodes.first() != MathNode.Plain("(") || nodes.last() != MathNode.Plain(")")) return merge(nodes)
        var depth = 0
        nodes.forEachIndexed { index, node ->
            (node as? MathNode.Plain)?.text?.forEach { if (it == '(') depth++ else if (it == ')') depth-- }
            if (depth == 0 && index < nodes.lastIndex) return merge(nodes)
        }
        return merge(nodes.subList(1, nodes.lastIndex))
    }

    private fun merge(nodes: List<MathNode>): List<MathNode> = nodes.fold(mutableListOf()) { out, node ->
        val last = out.lastOrNull()
        if (node is MathNode.Plain && last is MathNode.Plain) out[out.lastIndex] = MathNode.Plain(last.text + node.text)
        else out += node
        out
    }
}
