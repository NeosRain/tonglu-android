package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.Doubt
import cn.tonglu.app.data.coursebank.DraftQuestion
import cn.tonglu.app.data.coursebank.courseKinds
import cn.tonglu.app.data.coursebank.kind

/** 「第 6 题「题头…」没识别出来」对应的待补题；补好或删掉后为 null。 */
internal fun noticeTarget(notice: String, rows: List<DraftQuestion>): Int? = lostHead(notice)
    ?.let { head -> rows.indexOfFirst { it.pending && it.question.prompt == head }.takeIf { it >= 0 } }

internal fun lostHead(notice: String): String? = Regex("""^第 \d+ 题「(.*)」没识别出来""").find(notice)?.groupValues?.get(1)

/** 人工核对进度只管当前编辑页。发布仍须检查原始题目，不能用确认代替补全答案。 */
internal data class ReviewFilter(
    val pending: Set<String>,
    val pendingOnly: Boolean = pending.isNotEmpty(),
    /** 只看这一种题型；null 为不限（#097）。 */
    val type: String? = null,
) {
    companion object {
        fun of(rows: List<DraftQuestion>, doubts: Map<String, Doubt> = emptyMap()) = ReviewFilter(
            (rows.filter { it.pending }.map { it.question.id } +
                doubts.keys.filter { id -> rows.any { it.question.id == id } }).toSet()
        )
    }

    private fun inScope(row: DraftQuestion) = !pendingOnly || row.question.id in pending

    fun indices(rows: List<DraftQuestion>) =
        rows.indices.filter { inScope(rows[it]) && (type == null || rows[it].question.kind == type) }

    /** 题库里有的题型，按固定顺序；数量按当前「待确认 / 全部」范围算。 */
    fun typeCounts(rows: List<DraftQuestion>): Map<String, Int> = courseKinds.keys
        .filter { key -> rows.any { it.question.kind == key } }
        .associateWith { key -> rows.count { it.question.kind == key && inScope(it) } }

    // 不能在刚输入第一个字、校验转为通过时移走编辑中的题。
    // 改了题型也一样：筛选跟着换到新题型，编辑中的题留在眼前。
    fun edited(row: DraftQuestion) = copy(
        pending = if (row.pending) pending + row.question.id else pending,
        type = type?.let { row.question.kind },
    )

    fun canPublish(blockers: List<String>) = pending.isEmpty() && blockers.isEmpty()

    fun confirm(id: String): ReviewFilter {
        val left = pending - id
        return copy(pending = left, pendingOnly = pendingOnly && left.isNotEmpty())
    }

    fun publishLabel(action: String = "发布题库") =
        if (pending.isEmpty()) action else "$action（还有 ${pending.size} 题待确认）"
}
