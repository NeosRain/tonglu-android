package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.coursebank.CourseBankPublish
import cn.tonglu.app.data.coursebank.CourseQuestion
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
}
