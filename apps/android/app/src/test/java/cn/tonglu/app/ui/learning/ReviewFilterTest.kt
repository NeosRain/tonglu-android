package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.CourseBankPublish
import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.coursebank.Doubt
import cn.tonglu.app.data.coursebank.PublishForm
import cn.tonglu.app.data.coursebank.DraftQuestion
import org.junit.Assert.*
import org.junit.Test

class ReviewFilterTest {
    private val rows = (1..341).map {
        DraftQuestion.of(CourseQuestion("$it", "judge", "题干", judge = if (it <= 12) null else true))
    }

    @Test fun 校对默认只看待确认() {
        // 场景：三百四十一题中十二题待确认，进入只显示十二题，无待确认时显示全部（issue #072）
        val review = ReviewFilter.of(rows)
        assertTrue(review.pendingOnly)
        assertEquals(12, review.indices(rows).size)
        val valid = rows.drop(12)
        val all = ReviewFilter.of(valid)
        assertFalse(all.pendingOnly)
        assertEquals(329, all.indices(valid).size)
    }

    @Test fun 点没问题后待确认数减一() {
        // 场景：逐题确认时同步更新待确认数量和发布按钮，最后一题确认后去掉提示（issue #072）
        val review = ReviewFilter.of(rows).confirm("1")
        assertEquals(11, review.pending.size)
        assertEquals(1, review.indices(rows).first())
        assertEquals("发布题库（还有 11 题待确认）", review.publishLabel())
        assertEquals("发布题库", ReviewFilter.of(rows.take(1)).confirm("1").publishLabel())
    }

    @Test fun 人工确认不能放行缺答案的题() {
        // 场景：缺答案的题点没问题，人工核对结束后原有发布校验仍然生效（issue #072）
        val items = rows.take(1)
        val review = ReviewFilter.of(items).confirm("1")
        val blockers = CourseBankPublish.blockers(items, PublishForm("地理", "期末", "", true))
        assertFalse(review.canPublish(blockers))
        assertTrue(review.canPublish(emptyList()))
    }

    @Test fun 修改中途补齐答案不会移走正在编辑的题() {
        // 场景：已通过的题改成缺答案再补全，待确认列表保留到手动确认（issue #072）
        val valid = DraftQuestion.of(rows.first().question.copy(judge = false))
        val review = ReviewFilter.of(listOf(valid)).edited(rows.first()).edited(valid)
        assertEquals(setOf("1"), review.pending)
        assertFalse(review.canPublish(emptyList()))
        assertTrue(review.confirm("1").canPublish(emptyList()))
    }

    @Test fun 按题型筛选只留该题型并保持原题号() {
        // 场景：单选、简答混排，点「简答」只看到第 2、4 题；数量跟随待确认或全部范围（issue #097）
        val mixed = listOf("single", "short", "single", "short").mapIndexed { i, type ->
            DraftQuestion.of(CourseQuestion("$i", type, "题干", options = listOf("甲", "乙"), choices = listOf(0),
                reference = if (i == 1) null else "答案"))
        }
        val all = ReviewFilter(setOf("1"), pendingOnly = false)
        assertEquals(linkedMapOf("single" to 2, "short" to 2), all.typeCounts(mixed))
        assertEquals(listOf(1, 3), all.copy(type = "short").indices(mixed))
        assertEquals(linkedMapOf("single" to 0, "short" to 1), all.copy(pendingOnly = true).typeCounts(mixed))
    }

    @Test fun 筛选中改题型筛选跟着走() {
        // 场景：在「简答」里把一题改成论述，筛选切到论述，编辑中的题不消失；没筛选时不受影响（issue #097）
        val essay = DraftQuestion.of(CourseQuestion("1", "essay", "题干", reference = "答案"))
        assertEquals("essay", ReviewFilter(emptySet(), type = "short").edited(essay).type)
        assertNull(ReviewFilter(emptySet()).edited(essay).type)
    }

    @Test fun `对不上的题确认后不再出现`() {
        // 场景：原文对不上的题进入待确认，点确认后面板移除该题且不再拦住发布（issue #184）
        val valid = (1..3).map { DraftQuestion.of(CourseQuestion("$it", "judge", "题干$it", judge = true)) }
        val doubts = mapOf("2" to Doubt("答案和原文对不上", "原文片段"))
        val review = ReviewFilter.of(valid, doubts)
        assertTrue(review.pendingOnly)
        assertEquals(listOf(1), review.indices(valid))
        assertFalse(review.canPublish(emptyList()))
        val done = review.confirm("2")
        assertTrue(done.pending.isEmpty())
        assertFalse(done.pendingOnly)
        assertEquals(listOf(0, 1, 2), done.indices(valid))
        assertTrue(done.canPublish(emptyList()))
    }
}
