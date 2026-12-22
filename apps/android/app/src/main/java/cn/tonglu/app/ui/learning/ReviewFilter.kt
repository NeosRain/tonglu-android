package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.DraftQuestion

/** 人工核对进度只管当前编辑页。发布仍须检查原始题目，不能用确认代替补全答案。 */
internal data class ReviewFilter(val pending: Set<String>, val pendingOnly: Boolean = pending.isNotEmpty()) {
    companion object {
        fun of(rows: List<DraftQuestion>) = ReviewFilter(rows.filter { it.pending }.map { it.question.id }.toSet())
    }

    fun indices(rows: List<DraftQuestion>) = rows.indices.filter { !pendingOnly || rows[it].question.id in pending }

    // 不能在刚输入第一个字、校验转为通过时移走编辑中的题。
    fun edited(row: DraftQuestion) = if (row.pending) copy(pending = pending + row.question.id) else this

    fun canPublish(blockers: List<String>) = pending.isEmpty() && blockers.isEmpty()

    fun confirm(id: String): ReviewFilter {
        val left = pending - id
        return copy(pending = left, pendingOnly = pendingOnly && left.isNotEmpty())
    }

    fun publishLabel(action: String = "发布题库") =
        if (pending.isEmpty()) action else "$action（还有 ${pending.size} 题待确认）"
}
