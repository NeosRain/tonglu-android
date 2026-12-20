package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.*
import org.junit.Test

class FloorPullTest {
    private val pull = PullRefreshMachine<String>(52f, 84f, "一言", floorTriggerPx = 156f)

    @Test
    fun `到二楼线要明显多拉一段`() {
        // 场景：手指拉到 312px 再拉到 420px，仍未到 156px 的二楼线（issue #064）
        pull.drag(312f, PullSource.Finger)
        assertTrue(pull.state.offsetPx < 156f)
        pull.drag(108f, PullSource.Finger)
        assertTrue(pull.state.offsetPx < 156f)
    }

    @Test
    fun `越往下拉阻力越大但始终跟手`() {
        // 场景：从起步连续等距下拉到越过二楼线，位移增量逐段减小且始终为正（issue #064）
        var previous = pull.drag(25f, PullSource.Finger)
        repeat(27) {
            val movement = pull.drag(25f, PullSource.Finger)
            assertTrue(movement > 0f && movement < previous)
            previous = movement
        }
        assertTrue(pull.state.offsetPx > 156f)
    }

    @Test
    fun `编辑小组件时下拉不刷新也不进二楼`() {
        // 场景：编辑小组件时短拉和长拉，均不消费、不露出一言、松手无动作（issue #059、#064）
        val editing = PullRefreshMachine(52f, 84f, "一言", floorTriggerPx = 156f, enabled = false)
        for (distance in listOf(120f, 520f)) {
            assertEquals(0f, editing.drag(distance, PullSource.Finger))
            assertEquals(0f, editing.state.offsetPx)
            assertEquals(PullRelease.None, editing.releaseAction(0L))
            assertFalse(editing.state.spinning)
        }
    }

    @Test
    fun `短拉松手只刷新`() {
        // 场景：首页短拉过刷新线，松手后只刷新并显示一言（issue #064）
        pull.drag(120f, PullSource.Finger)
        assertEquals(PullRelease.Refresh, pull.releaseAction(0L))
        pull.pageFinished()
        assertTrue(pull.state.reading)
        assertEquals("一言", pull.state.quote)
    }

    @Test
    fun `拉过二楼线松手进入二楼`() {
        // 场景：长拉越过二楼线，松手进入刷题室且不启动刷新（issue #064）
        pull.drag(520f, PullSource.Finger)
        assertEquals(PullRelease.Floor, pull.releaseAction(0L))
        assertNull(pull.state.deadlineMillis)
        assertEquals(0f, pull.state.offsetPx)
    }

    @Test
    fun `过二楼线又推回松手就取消`() {
        // 场景：越过二楼线又回到两线之间，松手收回，不刷新也不进刷题室（issue #064）
        pull.drag(520f, PullSource.Finger)
        assertTrue(pull.state.offsetPx > 156f)
        pull.drag(-60f, PullSource.Finger)
        assertTrue(pull.state.offsetPx in 52f..<156f)
        assertEquals(PullRelease.None, pull.releaseAction(0L))
        assertEquals(0f, pull.state.offsetPx)
        assertNull(pull.state.deadlineMillis)
        assertFalse(pull.state.spinning)
    }

    @Test
    fun `退回后略微下拉仍未到二楼线也取消`() {
        // 场景：越线退回后松手前有少量下拉，仍应记住已取消的二楼意图（issue #064）
        pull.drag(520f, PullSource.Finger)
        pull.drag(-70f, PullSource.Finger)
        pull.drag(6f, PullSource.Finger)
        assertEquals(PullRelease.None, pull.releaseAction(0L))
    }
}
