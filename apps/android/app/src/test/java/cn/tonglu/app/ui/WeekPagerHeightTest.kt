package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WeekPagerHeightTest {
    @Test fun `滑到一半高度正好在两页中间`() {
        // 场景：手指把课表拖过相邻两页的正中间，容器高度正好是两页高度的一半（issue #178）
        val heights = mapOf(0 to 200f, 1 to 120f)
        assertEquals(160f, weekPagerHeight(0, .5f, heights::get, 200f), 0f)
        assertEquals(160f, weekPagerHeight(1, -.5f, heights::get, 200f), 0f)
        assertEquals(180f, weekPagerHeight(0, .25f, heights::get, 200f), 0f)
    }

    @Test fun `停稳后等于当前页高度`() {
        // 场景：课表停在某一页时，容器高度等于这一页实测的高度（issue #178）
        val heights = mapOf(0 to 200f, 1 to 120f, 2 to 300f)
        assertEquals(120f, weekPagerHeight(1, 0f, heights::get, 200f), 0f)
        assertEquals(300f, weekPagerHeight(2, 0f, heights::get, 200f), 0f)
    }

    @Test fun `相邻页还没量到时保持当前高度`() {
        // 场景：滑向还没量到高度的相邻页时，容器先保持当前高度不跳动（issue #178）
        val heights = mapOf(0 to 200f)
        assertEquals(200f, weekPagerHeight(0, .25f, heights::get, 200f), 0f)
        assertEquals(200f, weekPagerHeight(1, -.25f, heights::get, 200f), 0f)
        assertEquals(180f, weekPagerHeight(4, .25f, heights::get, 180f), 0f)
    }
}
