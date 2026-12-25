package cn.tonglu.app.data.coursebank

/** 一次「用原文」：记下换之前的题和理由，撤销时只还原这几题，不动期间改过的其他题。 */
internal class SourceSwap private constructor(val before: Map<String, Pair<CourseQuestion, Doubt>>) {
    fun apply(draft: LocalDraft): LocalDraft = draft.copy(
        bank = draft.bank.copy(questions = draft.bank.questions.map { q ->
            before[q.id]?.let { (_, doubt) -> q.withSource(doubt) } ?: q
        }),
        doubts = draft.doubts - before.keys,
    )

    fun revert(draft: LocalDraft): LocalDraft {
        val kept = draft.bank.questions.map { it.id }.toSet()
        return draft.copy(
            bank = draft.bank.copy(questions = draft.bank.questions.map { before[it.id]?.first ?: it }),
            doubts = draft.doubts + before.filterKeys { it in kept }.mapValues { it.value.second },
        )
    }

    companion object {
        fun available(draft: LocalDraft): Set<String> =
            draft.bank.questions.filter { draft.doubts[it.id]?.replacement != null }.map { it.id }.toSet()

        fun of(draft: LocalDraft, ids: Set<String>) = SourceSwap(draft.bank.questions.filter { it.id in ids }
            .mapNotNull { q -> draft.doubts[q.id]?.takeIf { it.replacement != null }?.let { q.id to (q to it) } }.toMap())
    }
}
