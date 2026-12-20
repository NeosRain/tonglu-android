package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.*
import org.junit.Test

class FloorPullTest {
    private val pull = PullRefreshMachine<String>(52f, 84f, "一言", floorTriggerPx = 144f)

    @Test
    fun `编辑小组件时下拉不刷新也不进二楼`() {
        // 场景：编辑小组件时短拉和长拉，均不消费、不露出一言、松手无动作（issue #059）
        val editing = PullRefreshMachine(52f, 84f, "一言", floorTriggerPx = 144f, enabled = false)
        for (distance in listOf(120f, 320f)) {
            assertEquals(0f, editing.drag(distance, PullSource.Finger))
            assertEquals(0f, editing.state.offsetPx)
            assertEquals(PullRelease.None, editing.releaseAction(0L))
            assertFalse(editing.state.spinning)
        }
    }

    @Test
    fun `短拉松手只刷新`() {
        // 场景：首页短拉过刷新线，松手后只刷新并显示一言。
        pull.drag(120f, PullSource.Finger)
        assertEquals(PullRelease.Refresh, pull.releaseAction(0L))
        pull.pageFinished()
        assertTrue(pull.state.reading)
        assertEquals("一言", pull.state.quote)
    }

    @Test
    fun `拉过二楼线松手进入二楼`() {
        // 场景：长拉越过二楼线，松手进入刷题室且不启动刷新。
        pull.drag(320f, PullSource.Finger)
        assertEquals(PullRelease.Floor, pull.releaseAction(0L))
        assertNull(pull.state.deadlineMillis)
        assertEquals(0f, pull.state.offsetPx)
    }

    @Test
    fun `过线又推回只刷新`() {
        // 场景：越过二楼线又回到两线之间，按松手位置刷新。
        pull.drag(320f, PullSource.Finger)
        pull.drag(-45f, PullSource.Finger)
        assertEquals(PullRelease.Refresh, pull.releaseAction(0L))
        assertTrue(pull.state.spinning)
    }
}
