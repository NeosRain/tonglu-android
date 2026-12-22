package cn.tonglu.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class PagerSettleTest {
    @Test fun `慢拖过半松手去下一页，不过半回原页`() {
        // 场景：慢拖过半后 Pager 已切换 currentPage，松手应选最近一页（issue #088）
        assertEquals(1, settleTarget(1, -.4f, 20f, 50f, 3))
        assertEquals(0, settleTarget(0, .4f, 20f, 50f, 3))
    }

    @Test fun `快滑按抬手方向翻页，即使没过半`() {
        // 场景：快速滑动时按页码增减方向选相邻整页，过半后不能再跳一页（issue #088）
        assertEquals(2, settleTarget(1, .1f, 800f, 50f, 3))
        assertEquals(0, settleTarget(1, -.1f, -800f, 50f, 3))
        assertEquals(1, settleTarget(1, -.2f, 800f, 50f, 3))
    }

    @Test fun 第一页和最后一页不越界() {
        // 场景：在首页或末页向外快滑，目标始终在页码范围内（issue #088）
        assertEquals(0, settleTarget(0, -.1f, -800f, 50f, 3))
        assertEquals(2, settleTarget(2, .1f, 800f, 50f, 3))
    }
}
