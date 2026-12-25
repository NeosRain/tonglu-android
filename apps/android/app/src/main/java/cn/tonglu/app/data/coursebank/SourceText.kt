package cn.tonglu.app.data.coursebank

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** [partial] 里的题答案和原文一致，但后面还有话，可能没抄全；只请 AI 再看一眼，不麻烦人确认。 */
internal data class SourceReview(val bank: CourseBank, val doubts: Map<String, Doubt>, val partial: Set<String> = emptySet())

internal data class SourceMatch(val text: String, val start: Int, val end: Int, val similarity: Double)

/** 对照原文还原文字；找不到对应原文时返回 null，不替 AI 改内容。 */
internal object SourceText {
    const val STEM_REASON = "题干和原文对不上"
    const val ANSWER_REASON = "答案和原文对不上"
    const val MARKER_REASON = "原文有公式或图片没读出来"

    private data class CharRef(val start: Int, val end: Int)
    private data class Ignored(val start: Int, val end: Int)
    private class Scanned(val raw: String, val key: String, val refs: List<CharRef>, val ignored: List<Ignored>) {
        /** 每个题号行的起点，从前到后。 */
        val questionStarts: List<Int> by lazy {
            buildList {
                var at = 0
                while (at < raw.length) {
                    val end = raw.indexOf('\n', at).let { if (it < 0) raw.length else it }
                    if (questionLine.containsMatchIn(raw.substring(at, end))) add(at)
                    at = end + 1
                }
            }
        }
    }

    private val score = Regex("""^(?:每条|共)?\d+分$""")
    private val blank = Regex("""_{4,}""")
    private val questionLine = Regex("""^\s*(?:第\s*\d{1,5}\s*题|\d{1,5}\s*[、.．:：)）](?!\d))""")
    private val answerBracket = Regex(
        """[（(]\s*(?:[A-H](?:\s*[、,，]?\s*[A-H])*|[√×✓✗✔✘对错])\s*[）)]""" +
            """(?=\s*(?:[（(]\s*(?:共|每条)?\d+\s*分\s*[）)]|[。；;，,.!?！？]?\s*$))"""
    )
    private val answerAt = Regex("""^[（(]\s*(?:[A-H](?:\s*[、,，]?\s*[A-H])*|[√×✓✗✔✘对错])\s*[）)]""")
    private val emptyBracket = Regex("""[ \t]*[（(][ \t\u3000]*[）)]""")
    private val trailingEmpty = Regex("""[ \t]*[（(][ \t\u3000]*[）)]\s*$""")
    private val punctuation = "，。；：、！？,.;:!?\"'”’）)]}】》」』"
    private val markers = listOf("【公式】", "【图片】")

    private fun markerOpen(source: String, at: Int): Boolean =
        source.startsWith("【标记：", at) || source.startsWith("【标记:", at)

    private fun scoreParen(source: String, at: Int): Int {
        if (at >= source.length || source[at] !in "（(") return 0
        var close = at + 1
        while (close < source.length && close <= at + 16) {
            val ch = source[close]
            if (ch in "）)") {
                val inner = Normalizer.normalize(source.substring(at + 1, close), Normalizer.Form.NFKC)
                    .filterNot(Char::isWhitespace)
                return if (score.matches(inner)) close - at + 1 else 0
            }
            if (ch == '\n' || ch == '\r' || ch in "（(") return 0
            close++
        }
        return 0
    }

    private fun scan(source: String): Scanned {
        val key = StringBuilder()
        val refs = ArrayList<CharRef>()
        val ignored = ArrayList<Ignored>()
        var markers = 0
        var i = 0
        while (i < source.length) {
            if (markerOpen(source, i)) {
                ignored += Ignored(i, i + 4)
                markers++
                i += 4
                continue
            }
            if (source[i] == '】' && markers > 0) {
                ignored += Ignored(i, i + 1)
                markers--
                i++
                continue
            }
            val scoreLength = scoreParen(source, i)
            if (scoreLength > 0) {
                i += scoreLength
                continue
            }
            val codePoint = source.codePointAt(i)
            val chars = Character.charCount(codePoint)
            val normalized = Normalizer.normalize(source.substring(i, i + chars), Normalizer.Form.NFKC).lowercase()
            for (ch in normalized) if (ch.isLetterOrDigit()) {
                key.append(ch)
                refs += CharRef(i, i + chars)
            }
            i += chars
        }
        return Scanned(source, key.toString(), refs, ignored)
    }

    private fun key(text: String): String = scan(text).key

    private fun crossesQuestion(sc: Scanned, start: Int, end: Int): Boolean {
        val at = sc.questionStarts.binarySearch(start + 1).let { if (it < 0) -it - 1 else it }
        return at < sc.questionStarts.size && sc.questionStarts[at] < end
    }

    private fun expandLeadingNumber(source: String, start: Int): Int {
        if (start <= 0 || source[start - 1] !in "（(" || !source[start].isDigit()) return start
        var at = start
        while (at < source.length && source[at].isDigit()) at++
        return if (at < source.length && source[at] in "）)") start - 1 else start
    }

    private fun answerBracketAt(source: String, at: Int): Int {
        if (at >= source.length) return 0
        val match = answerAt.find(source.substring(at)) ?: return 0
        var next = at + match.value.length
        while (next < source.length && (source[next] == ' ' || source[next] == '\t')) next++
        return if (scoreParen(source, next) > 0 || next >= source.length || source[next] == '\n' || source[next] == '\r')
            match.value.length else 0
    }

    private fun extendEnd(source: String, from: Int, ignored: List<Ignored>): Int {
        var end = from
        while (end < source.length) {
            ignored.firstOrNull { it.start == end }?.let {
                end = it.end
                continue
            }
            val marker = markers.firstOrNull { source.startsWith(it, end) }
            if (marker != null) {
                end += marker.length
                continue
            }
            val scoreLength = scoreParen(source, end)
            if (scoreLength > 0) {
                end += scoreLength
                continue
            }
            val answerLength = answerBracketAt(source, end)
            if (answerLength > 0) {
                end += answerLength
                continue
            }
            emptyBracket.matchAt(source, end)?.let {
                end += it.value.length
                continue
            }
            val ch = source[end]
            if (ch in punctuation || !ch.isLetterOrDigit() && !ch.isWhitespace() && !ch.isSurrogate() && ch !in "（([{【《「『<＜|") {
                end++
                continue
            }
            if (ch == ' ' || ch == '\t') {
                var next = end
                while (next < source.length && (source[next] == ' ' || source[next] == '\t')) next++
                if (next < source.length && (source[next] in punctuation || scoreParen(source, next) > 0 ||
                        answerBracketAt(source, next) > 0 || ignored.any { it.start == next })) {
                    end = next
                    continue
                }
            }
            break
        }
        return end
    }

    private fun unwrap(source: String, start: Int, end: Int, ignored: List<Ignored>): String {
        val tokens = ignored.filter { it.start >= start && it.end <= end }.sortedBy { it.start }
        val out = StringBuilder()
        var at = start
        for (token in tokens) {
            if (token.start > at) out.append(source, at, token.start)
            at = max(at, token.end)
        }
        if (at < end) out.append(source, at, end)
        return out.toString()
    }

    private fun includeLeadingMarkers(source: String, at: Int): Int {
        var start = at
        while (true) {
            val next = markers.firstNotNullOfOrNull { marker ->
                when {
                    start > 0 && source.startsWith(marker, start - 1) -> start - 1
                    start >= marker.length && source.startsWith(marker, start - marker.length) -> start - marker.length
                    else -> null
                }
            } ?: return start
            if (next == start) return start
            start = next
        }
    }

    private fun han(ch: Char) = Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.HAN

    /** 减号有好几种写法，全角半角也不同，比符号前先统一。 */
    private fun symbol(ch: Char): Char = when (ch) {
        '−', '–', '—', '－' -> '-'
        else -> Normalizer.normalize(ch.toString(), Normalizer.Form.NFKC).firstOrNull() ?: ch
    }

    /** 开头的「-」「[」「（」核对时不参与比较，AI 写了、原文也有就一起取回来。 */
    private fun includeLeadingSymbols(source: String, at: Int, ai: Scanned): Int {
        val lead = ai.raw.take(ai.refs.first().start).filterNot(Char::isWhitespace).map(::symbol)
        var start = at
        for (want in lead.asReversed()) {
            var before = start - 1
            while (before >= 0 && source[before] in " \t") before--
            if (before < 0 || symbol(source[before]) != want) break
            start = before
        }
        return start
    }

    private fun extract(sc: Scanned, from: Int, to: Int, similarity: Double, ai: Scanned): SourceMatch {
        val rawStart = includeLeadingSymbols(sc.raw, sc.refs[from].start, ai)
        val start = expandLeadingNumber(sc.raw, includeLeadingMarkers(sc.raw, rawStart))
        val end = extendEnd(sc.raw, sc.refs[to - 1].end, sc.ignored)
        // 从 PDF 转来的原文常在词中间断开一个空格；AI 那里没有空格、两边又都是汉字就不带回来。
        val stray = if (to - from != ai.key.length || similarity < 1.0) emptyList() else (1 until ai.key.length).mapNotNull { n ->
            val gap = sc.refs[from + n - 1].end
            val aiGap = ai.refs[n - 1].end
            Ignored(gap, gap + 1).takeIf {
                sc.refs[from + n].start == gap + 1 && sc.raw[gap] == ' ' && ai.refs[n].start == aiGap &&
                    han(sc.raw[gap - 1]) && han(sc.raw[gap + 1])
            }
        }
        val text = unwrap(sc.raw, start, end, sc.ignored + stray)
        // 原文这一句后面还有话时，结尾的逗号、顿号属于后面。
        val tidy = if (ai.raw.trimEnd().lastOrNull()?.let { it in "，、," } == true) text else text.trimEnd('，', '、', ',')
        return SourceMatch(tidy, start, end, similarity)
    }

    private fun exact(sc: Scanned, ai: Scanned, after: Int): SourceMatch? {
        val target = ai.key
        if (target.isEmpty()) return null
        var at = sc.key.indexOf(target)
        while (at >= 0) {
            val start = sc.refs[at].start
            val end = sc.refs[at + target.length - 1].end
            if (start >= after) return extract(sc, at, at + target.length, 1.0, ai)
            at = sc.key.indexOf(target, at + 1)
        }
        return null
    }

    private fun similarity(left: String, right: String): Double {
        val longest = max(left.length, right.length)
        if (longest == 0) return 1.0
        var previous = IntArray(right.length + 1) { it }
        for (i in 1..left.length) {
            val current = IntArray(right.length + 1)
            current[0] = i
            for (j in 1..right.length) {
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1,
                    previous[j - 1] + if (left[i - 1] == right[j - 1]) 0 else 1)
            }
            previous = current
        }
        return 1.0 - previous[right.length].toDouble() / longest
    }

    private fun fuzzy(sc: Scanned, ai: Scanned, after: Int, minimum: Double): SourceMatch? {
        val target = ai.key
        if (target.isEmpty()) return null
        val minLength = max(1, ceil(target.length * 0.6).toInt())
        val maxLength = max(minLength, floor(target.length * 1.6).toInt())
        if (sc.key.length < minLength) return null
        val anchor = if (target.length >= 16) 8 else max(1, target.length / 3)
        val prefix = target.take(anchor)
        val suffix = target.takeLast(anchor)
        val starts = mutableListOf<Int>()
        var start = sc.key.indexOf(prefix)
        while (start >= 0) {
            if (sc.refs[start].start >= after) starts += start
            start = sc.key.indexOf(prefix, start + 1)
        }
        if (starts.isEmpty()) return null
        val ends = mutableListOf<Int>()
        var end = sc.key.indexOf(suffix)
        while (end >= 0) {
            ends += end + suffix.length
            end = sc.key.indexOf(suffix, end + 1)
        }
        var best: SourceMatch? = null
        for (from in starts) for (to in ends) {
            if (to - from !in minLength..maxLength) continue
            val rawStart = sc.refs[from].start
            val rawEnd = sc.refs[to - 1].end
            if (crossesQuestion(sc, rawStart, rawEnd)) continue
            val score = similarity(sc.key.substring(from, to), target)
            if (best == null || score > best.similarity || abs(score - best.similarity) < 1e-9 && rawStart < best.start) {
                best = extract(sc, from, to, score, ai)
            }
        }
        return best?.takeIf { it.similarity >= minimum }
    }

    /** 先往后找最近的；后面没有就从头找（AI 出题顺序和原文不同，或答案在另一个文件里）。 */
    private fun locate(sc: Scanned, text: String, after: Int): SourceMatch? {
        val ai = scan(text)
        return exact(sc, ai, after) ?: (if (after > 0) exact(sc, ai, 0) else null)
            ?: fuzzy(sc, ai, after, 0.85) ?: (if (after > 0) fuzzy(sc, ai, 0, 0.85) else null)
    }

    fun restore(source: String, text: String, after: Int = 0): String? {
        val scanned = scan(source)
        return locate(scanned, text, after)?.text
    }

    private fun window(source: String, anchor: Int, maxLength: Int = 400): String {
        if (source.isEmpty()) return ""
        if (source.length <= maxLength) return source.trim()
        val start = when {
            anchor + maxLength <= source.length -> anchor.coerceAtLeast(0)
            else -> (source.length - maxLength).coerceAtLeast(0)
        }
        return source.substring(start, min(source.length, start + maxLength)).trim()
    }

    fun excerpt(source: String, text: String, after: Int): String {
        val marker = listOf("【公式】", "【图片】").firstOrNull { it in text }
        if (marker != null) {
            val found = source.indexOf(marker, after.coerceIn(0, source.length)).takeIf { it >= 0 }
                ?: source.indexOf(marker)
            if (found >= 0) return window(source, (found - 80).coerceAtLeast(0)).take(400)
        }
        val scanned = scan(source)
        val match = located(scanned, text, after)
        if (match != null && match.text.isNotBlank()) return match.text.take(400)
        var start = after.coerceIn(0, source.length)
        while (start < source.length && source[start].isWhitespace()) start++
        if (start >= source.length) start = (source.length - 400).coerceAtLeast(0)
        return window(source, start).take(400)
    }

    private fun located(sc: Scanned, text: String, after: Int): SourceMatch? {
        val ai = scan(text)
        return exact(sc, ai, after) ?: exact(sc, ai, 0) ?: fuzzy(sc, ai, after, 0.0)
    }

    private fun stripAnswer(source: String): String {
        var text = source
        repeat(2) { text = answerBracket.replace(text, "") }
        return text.trimEnd()
    }

    private val answerLabel = Regex("""^\s*(?:【(?:参考)?答案】|(?:参考答案|答案|答)\s*[:：])\s*""")
    private val answerPage = Regex("""^(?:参考)?答案(?:与解析|及解析|解析|汇总|部分|页)?\s*[:：]?$""")
    private val numberedLine = Regex("""^\s*(?:第\s*)?(\d{1,5})\s*(?:题|[、.．:：)）])(?!\d)""")
    private val chapter = Regex("""^\s*第[一二三四五六七八九十百\d]+[章节]""")
    private val bareSection = Regex("""^\s*[一二三四五六七八九十]+\s*[、.．]""")

    /** 原文里的一处题干：[start] 是所在行的行首，[end] 是题干结尾，[number] 是题号。 */
    private data class Stem(val start: Int, val end: Int, val number: Int?)

    /** 题干在原文中独占一行（前面最多一个题号，后面空着或直接写「答案：」）的每一处。空白版和答案版会各有一处。 */
    private fun stems(sc: Scanned, prompt: String): List<Stem> {
        val ai = scan(prompt.withoutTermPrefix())
        if (ai.key.isEmpty()) return emptyList()
        val out = mutableListOf<Stem>()
        var at = sc.key.indexOf(ai.key)
        while (at >= 0) {
            val start = sc.refs[at].start
            val line = sc.raw.lastIndexOf('\n', start - 1) + 1
            val before = sc.raw.substring(line, start)
            val number = numberedLine.find(before)
            if (before.none { it.isLetterOrDigit() } || number != null && before.substring(number.range.last + 1).none { it.isLetterOrDigit() }) {
                val end = extendEnd(sc.raw, sc.refs[at + ai.key.length - 1].end, sc.ignored)
                val rest = sc.raw.substring(end, sc.raw.indexOf('\n', end).let { if (it < 0) sc.raw.length else it })
                if (rest.isBlank() || answerLabel.containsMatchIn(rest)) out += Stem(line, end, number?.groupValues?.get(1)?.toInt())
            }
            at = sc.key.indexOf(ai.key, at + 1)
        }
        return out
    }

    /** 每道题的题干位置，再加上原文里有题号、AI 却没转出来的题。 */
    private fun stops(sc: Scanned, bank: CourseBank): List<Stem> =
        (bank.questions.map { it.prompt } + SourceCheck.sections(listOf(sc.raw)).flatten().map { it.prompt })
            .distinct().flatMap { stems(sc, it) }.distinctBy { it.start }.sortedBy { it.start }

    /** 从题干后面到下一道题之间的原文。拿不准边界（页末统一给答案、夹着没标题的「一、」）就返回 null。 */
    private fun answerAfter(sc: Scanned, stem: Stem, stops: List<Stem>): String? {
        val following = stops.firstOrNull { it.start > stem.start }
        val next = following?.start ?: sc.raw.length
        // 已经知道下一题在哪，中间出现的题号就都是分点。
        val certain = following?.number != null && following.number == stem.number?.plus(1)
        val out = StringBuilder()
        var point = 0
        var closed = following == null || certain || following.number == 1
        var at = stem.end
        while (at < next) {
            val end = sc.raw.indexOf('\n', at).let { if (it < 0 || it > next) next else it }
            val line = sc.raw.substring(at, end)
            if (SourceCheck.isTitle(line) || chapter.containsMatchIn(line)) {
                closed = true
                break
            }
            if (bareSection.containsMatchIn(line)) return null
            if (answerPage.matches(line.trim())) {
                // 前一道题后面没有答案，这里又另起一页写「答案」，是整页的统一答案。
                val previous = stops.lastOrNull { it.start < stem.start }
                if (previous != null && sc.raw.substring(previous.start, stem.start).trim().lines().size == 1) return null
            }
            val number = numberedLine.find(line)?.groupValues?.get(1)?.toInt()
            if (number != null && !certain) {
                if (number == stem.number?.plus(1) && number != 1) {
                    if (point == number - 1) return null // 可能是分点，也可能是漏转的下一题
                    closed = true
                    break
                }
                point = number
            }
            out.append(unwrap(sc.raw, at, min(end + 1, next), sc.ignored))
            at = end + 1
        }
        if (!closed) return null // 一直读到一道没题号的题，中间可能夹着别的标题
        val text = out.toString().trim().lines().joinToString("\n") { it.trimEnd() }.replaceFirst(answerLabel, "").trim()
        return text.takeIf { key(it).isNotEmpty() && it.length <= 3000 }
    }

    private val nextPoint = Regex("""^(?:[（(]?\d{1,2}\s*[、.．)）]|[①-⑳]|[（(]?[一二三四五六七八九十]\s*(?:[、)）]|是))""")

    /** 抄到的地方后面还有话：同一行没完，或者下一行接着是分点。 */
    private fun goesOn(source: String, end: Int): Boolean {
        val line = source.substring(end).lineSequence().first()
        if (line.any { it.isLetterOrDigit() }) return true
        return source.substring(min(source.length, end + line.length)).trimStart().let { nextPoint.containsMatchIn(it) }
    }

    private fun overlap(a: String, b: String): Int {
        val pairs = key(b).windowed(2).toSet()
        return key(a).windowed(2).count { it in pairs }
    }

    /** 题干后面的原文答案；有几处时取和 AI 答案最像的一处。没有题号的资料分不清下一段是不是标题，不取。 */
    private fun answer(sc: Scanned, question: CourseQuestion, stops: List<Stem>): String? =
        stems(sc, question.prompt).filter { it.number != null }.mapNotNull { answerAfter(sc, it, stops) }
            .maxByOrNull { overlap(question.reference.orEmpty(), it) }

    /** 给 AI 返工看的原文：题干往后一段；题干也没找到时，取答案最像的位置。 */
    fun context(source: String, question: CourseQuestion): String? {
        val sc = scan(source)
        val at = stems(sc, question.prompt).map { it.start }.maxByOrNull {
            overlap(question.reference.orEmpty(), source.substring(it, min(source.length, it + 1500)))
        } ?: (located(sc, question.prompt, 0) ?: question.reference?.let { located(sc, it, 0) })?.start ?: return null
        val from = max(0, at - 100)
        return unwrap(source, from, min(source.length, at + 1500), sc.ignored)
    }

    /** 两段文字像不像，1 为完全一样（不看标点和空白）。 */
    fun likeness(a: String, b: String): Double = similarity(key(a), key(b))

    fun contains(source: String, text: String): Boolean = key(text).let { it.isNotEmpty() && it in key(source) }

    private data class Checked(val question: CourseQuestion, val cursor: Int, val doubt: Doubt?, val partial: Boolean)

    private fun check(
        question: CourseQuestion, sc: Scanned, cursor: Int, materials: Map<String, String>,
        missingMaterials: Set<String>, stops: () -> List<Stem>,
    ): Checked {
        val q = question
        var stem = q.prompt
        var local = cursor
        var anchor = cursor
        var stemMissing = false
        var optionMissing = false
        var missingText: String? = null

        if (q.type == "blank") {
            var search = cursor
            var matched = true
            for (part in q.prompt.split(blank)) {
                if (key(part).isEmpty()) continue
                val found = locate(sc, part, search)
                if (found == null) {
                    matched = false
                } else {
                    search = found.end
                    local = found.end
                    anchor = found.end
                }
            }
            stemMissing = !matched
            if (!matched) missingText = q.prompt
        } else {
            var found = locate(sc, q.prompt, cursor)
            var restored = found?.text
            val term = q.term
            if (found == null && term != null) {
                val body = q.prompt.withoutTermPrefix()
                val bodyFound = if (body != q.prompt) locate(sc, body, cursor) else null
                if (bodyFound != null) {
                    found = bodyFound
                    restored = q.prompt.substringBefore(body) + bodyFound.text
                }
            }
            if (found == null) {
                stemMissing = true
                missingText = q.prompt
            } else {
                stem = if (term != null) q.prompt else restored ?: found.text
                if (q.type in setOf("single", "multi", "judge")) stem = stripAnswer(stem)
                if (q.type == "judge") stem = stem.replace(trailingEmpty, "")
                local = found.end
                anchor = found.end
            }
        }

        val options = q.options.map { option ->
            if (key(option).isEmpty()) return@map option
            val found = locate(sc, option, local)
            if (found == null) {
                optionMissing = true
                if (missingText == null) missingText = option
                option
            } else {
                local = found.end
                found.text
            }
        }

        var reference = q.reference?.takeIf(String::isNotBlank)
        var answerMissing = false
        var partial = false
        var answerMissingText: String? = null
        if (reference != null) {
            val found = locate(sc, reference, local)
            // 对不上就取题干后面的整段原文；对得上但明显只抄了一截的，也补成整段。
            var whole = if (q.type in setOf("short", "essay", "open") && !stemMissing) answer(sc, q, stops()) else null
            if (whole != null && found != null && found.similarity == 1.0) {
                val part = key(reference)
                val all = key(whole)
                partial = part != all && part in all && !goesOn(sc.raw, found.end)
                if (part == all || part !in all || partial) whole = null
            }
            if (whole != null) {
                reference = whole
            } else if (found == null) {
                answerMissing = true
                answerMissingText = reference
            } else {
                reference = found.text
                local = found.end
            }
        }

        // 填空的空：至少有一个写法在原文里。
        q.blanks.firstOrNull { ways -> ways.any { key(it).isNotEmpty() } && ways.none { key(it).let { k -> k.isNotEmpty() && k in sc.key } } }
            ?.let { ways ->
                answerMissing = true
                answerMissingText = ways.first()
            }

        val points = when {
            reference != null -> {
                val referenceKey = key(reference)
                if (q.points.all { key(it).let { part -> part.isNotEmpty() && part in referenceKey } }) q.points else emptyList()
            }
            q.points.isEmpty() -> q.points
            else -> q.points.map { point ->
                val found = locate(sc, point, local)
                if (found == null) {
                    answerMissing = true
                    if (answerMissingText == null) answerMissingText = point
                    point
                } else {
                    local = found.end
                    found.text
                }
            }
        }

        val explanation = q.explanation?.takeIf { key(it).let { part -> part.isNotEmpty() && part in sc.key } }
        val linked = q.materialId?.let(materials::get).orEmpty()
        val missingLink = q.materialId?.let { it in missingMaterials } == true
        if (missingLink && missingText == null) missingText = linked
        val markedTexts = listOfNotNull(stem, reference, explanation, linked.takeIf { it.isNotEmpty() }) +
            options + points + q.blanks.flatten()
        val marked = markedTexts.any { "【公式】" in it || "【图片】" in it }
        val reason = when {
            marked -> MARKER_REASON
            answerMissing -> ANSWER_REASON
            stemMissing || optionMissing || missingLink -> STEM_REASON
            else -> null
        }
        val excerptText = when (reason) {
            MARKER_REASON -> markedTexts
                .firstOrNull { "【公式】" in it || "【图片】" in it }.orEmpty()
            ANSWER_REASON -> answerMissingText ?: q.reference ?: q.points.firstOrNull().orEmpty()
            else -> missingText ?: q.prompt
        }
        val replacement = when {
            reason == ANSWER_REASON && answerMissingText == q.reference -> q.reference
            reason == STEM_REASON && stemMissing && q.type != "blank" -> q.prompt
            else -> null
        }?.let { fuzzy(sc, scan(it), 0, 0.5)?.text }
        val doubt = reason?.let { Doubt(it, excerpt(sc.raw, excerptText, anchor), replacement) }
        return Checked(q.copy(prompt = stem, options = options, reference = reference, points = points,
            explanation = explanation), anchor, doubt, partial)
    }

    fun review(bank: CourseBank, source: String, skipKeys: Set<String> = emptySet()): SourceReview {
        val sc = scan(source)
        val restoredMaterials = bank.materials.map { material ->
            val found = locate(sc, material.content, 0)
            (if (found == null) material else material.copy(content = found.text)) to (found != null)
        }
        val materials = restoredMaterials.map { it.first }
        val materialText = materials.associate { it.id to it.content }
        val missingMaterials = restoredMaterials.filterNot { it.second }.map { it.first.id }.toSet()
        val stops by lazy { stops(sc, bank) }
        val doubts = linkedMapOf<String, Doubt>()
        val partial = mutableSetOf<String>()
        val questions = mutableListOf<CourseQuestion>()
        var cursor = 0
        for (question in bank.questions) {
            if (question.type.isEmpty() || CourseDedupe.key(question.prompt) in skipKeys) {
                questions += question
                continue
            }
            val checked = check(question, sc, cursor, materialText, missingMaterials) { stops }
            questions += checked.question
            cursor = checked.cursor
            checked.doubt?.let { doubts[question.id] = it }
            if (checked.doubt == null && checked.partial) partial += question.id
        }
        val terms = questions.filter { it.id !in doubts }.associate { it.term to it.reference }
        val concepts = bank.concepts.map { concept ->
            val definition = locate(sc, concept.definition, 0)?.text ?: terms[concept.term.trim()]
            if (definition.isNullOrBlank()) concept else concept.copy(definition = definition)
        }
        return SourceReview(bank.copy(materials = materials, questions = questions, concepts = concepts), doubts, partial)
    }
}
