package cn.tonglu.app.data.coursebank

internal enum class ReciteKind(val title: String) { Term("名词解释"), Short("简答"), Essay("论述") }

internal data class ReciteItem(
    val id: String, val prompt: String, val points: List<String>, val chapter: String, val extracted: Boolean = false,
    val materialId: String? = null,
)

internal data class ReciteSection(val title: String, val items: List<ReciteItem>)

internal object Recite {
    private val written = setOf("short", "essay", "open")
    private val boundary = Regex("""[\r\n]+|(?=[①-⑳]|（[0-9０-９]+）)""")

    fun points(reference: String): List<String> =
        reference.split(boundary).map(String::trim).filter(String::isNotEmpty)

    private fun chapter(tags: List<String>) = tags.firstOrNull()?.takeIf(String::isNotBlank) ?: "未分章节"

    fun items(bank: CourseBank, extracted: List<CourseConcept> = emptyList()): Map<ReciteKind, List<ReciteItem>> {
        val terms = linkedMapOf<String, ReciteItem>()
        val short = mutableListOf<ReciteItem>()
        val essays = mutableListOf<ReciteItem>()
        fun addConcept(c: CourseConcept, local: Boolean) {
            val term = c.term.trim()
            terms.putIfAbsent(term, ReciteItem(c.id, term, listOf(c.definition).filter(String::isNotBlank),
                chapter(c.tags), local))
        }
        bank.concepts.forEach { addConcept(it, false) }
        for (q in bank.questions) {
            if (q.type !in written) continue
            val term = q.term
            val item = ReciteItem(q.id, term ?: q.prompt.trim(), q.points.ifEmpty { points(q.reference.orEmpty()) },
                chapter(q.tags), materialId = q.materialId)
            when {
                term != null -> terms.putIfAbsent(term, item)
                q.type == "short" -> short += item
                else -> essays += item
            }
        }
        extracted.forEach { addConcept(it, true) }
        return linkedMapOf(ReciteKind.Term to terms.values.toList(), ReciteKind.Short to short,
            ReciteKind.Essay to essays).filterValues { it.isNotEmpty() }
    }

    fun pool(sections: List<ReciteSection>): List<ReciteItem> = sections.asSequence()
        .flatMap { it.items }
        .filter { it.points.any(String::isNotBlank) }
        .distinctBy { it.id }
        .toList()

    fun missed(ratings: Map<String, SelfRating>) = ratings.filterValues { it != SelfRating.KNOWN }.keys

    /** 置顶用进入背诵时的快照，筛选用当前评分，避免刚评完题目就跳到别处。 */
    fun sections(
        items: List<ReciteItem>, previous: Set<String> = emptySet(), ratings: Map<String, SelfRating> = emptyMap(),
        onlyMissed: Boolean = false,
    ): List<ReciteSection> = buildList {
        val visible = if (onlyMissed) items.filter { ratings[it.id] != SelfRating.KNOWN } else items
        val first = visible.filter { it.id in previous }
        if (first.isNotEmpty()) add(ReciteSection("上次没背会", first))
        visible.filterNot { it.id in previous }.groupBy { it.chapter }.forEach { (chapter, rows) ->
            add(ReciteSection(chapter, rows))
        }
    }
}
