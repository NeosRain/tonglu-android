package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRefreshMachineTest {
    private val machine = PullRefreshMachine(52f, 84f, "上一条一言")

    @Test
    fun `列表在顶部手指下拉时下拉区跟手出现并显示上一条一言`() {
        // 场景：列表在顶部时，手指下拉 60 像素，下拉区跟手露出 30 像素并显示上一条一言（issue #001）
        assertEquals(30f, machine.drag(60f, PullSource.Finger), 0f)
        assertEquals(30f, machine.state.offsetPx, 0f)
        assertTrue(machine.state.dragging)
        assertFalse(machine.state.spinning)
        assertEquals("上一条一言", machine.state.quote)
    }

    @Test
    fun `没拉到触发距离就松手时收回且不刷新`() {
        // 场景：距离触发点还差 1 像素时，松手后下拉区收回且不刷新（issue #001）
        machine.drag(102f, PullSource.Finger)
        assertEquals(51f, machine.state.offsetPx, 0f)
        assertFalse(machine.release(100L))
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.dragging)
        assertNull(machine.state.deadlineMillis)
    }

    @Test
    fun `拉过触发距离松手时停在转圈位置并同时开始刷新页面和取一言`() {
        // 场景：手指拉过触发点时，松手停在转圈位置并发出同时开始页面刷新和一言请求的动作（issue #001）
        assertTrue(startRefresh())
        assertEquals(84f, machine.state.offsetPx, 0f)
        assertTrue(machine.state.spinning)
        assertEquals(10_100L, machine.state.deadlineMillis)
    }

    @Test
    fun `页面刷新完成就停转并保留一言供阅读`() {
        // 场景：刷新完成时，停止转圈并保留旧一言供阅读（issue #024）
        startRefresh()
        assertTrue(machine.state.spinning)
        machine.pageFinished()
        assertEquals(84f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.spinning)
        assertNull(machine.state.deadlineMillis)
        assertEquals("上一条一言", machine.state.quote)
        assertNull(machine.timeout(10_100L))
    }

    @Test
    fun `一言到达就替换成新的一条没取到就保留上一条且不影响收起`() {
        // 场景：阅读结束后，空结果保留旧句，之后有新句到达就替换且仍保持收起（issue #024）
        startRefresh()
        machine.pageFinished()
        machine.readingFinished()
        machine.quoteArrived(null)
        assertEquals("上一条一言", machine.state.quote)
        assertEquals(0f, machine.state.offsetPx, 0f)
        machine.quoteArrived("新的一言")
        assertEquals("新的一言", machine.state.quote)
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.spinning)
    }

    @Test
    fun `页面十秒没回来时收起并提示网络不太好`() {
        // 场景：页面刷新满十秒仍未完成时，收回下拉区并只提示一次指定文案（issue #001）
        startRefresh()
        assertNull(machine.timeout(10_099L))
        assertTrue(machine.state.spinning)
        assertEquals("网络不太好，稍后再下拉试试", machine.timeout(10_100L))
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.spinning)
        assertNull(machine.timeout(10_101L))
    }

    @Test
    fun `刷新中往上推时下拉区跟手收回刷新后台继续完成后不再弹出`() {
        // 场景：页面仍在刷新时，手指把下拉区往上推再松开，下拉区跟手收回且页面完成后不再弹出（issue #001）
        startRefresh()
        assertEquals(-30f, machine.drag(-30f, PullSource.Finger), 0f)
        assertEquals(54f, machine.state.offsetPx, 0f)
        assertFalse(machine.release(200L))
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.spinning)
        assertEquals(10_100L, machine.state.deadlineMillis)
        machine.pageFinished()
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertNull(machine.state.deadlineMillis)
    }

    @Test
    fun `刷新中再次下拉能看到转圈但不重复发起刷新松手回到转圈位置`() {
        // 场景：页面刷新期间已把下拉区完全推回时，再次下拉能看到转圈，松手停住且不重发请求（issue #001）
        startRefresh()
        assertEquals(-84f, machine.drag(-100f, PullSource.Finger), 0f)
        machine.release(200L)
        machine.drag(40f, PullSource.Finger)
        assertEquals(20f, machine.state.offsetPx, 0f)
        assertTrue(machine.state.spinning)
        assertFalse(machine.release(300L))
        assertEquals(84f, machine.state.offsetPx, 0f)
        assertEquals(10_100L, machine.state.deadlineMillis)
    }

    @Test
    fun `惯性滑到顶时不带出下拉区`() {
        // 场景：列表先因惯性滑到顶部时，下拉区保持隐藏，随后手指下拉才跟手出现（issue #001）
        assertEquals(0f, machine.drag(130f, PullSource.Inertia), 0f)
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.state.dragging)
        assertEquals(20f, machine.drag(40f, PullSource.Finger), 0f)
    }

    @Test
    fun `下拉中手势被横向翻页抢走时收回且不刷新`() {
        // 场景：已下拉超过触发点时，横向翻页接管手势，刷新区收回且最后抬手不会刷新（issue #001）
        machine.drag(120f, PullSource.Finger)
        assertEquals(60f, machine.state.offsetPx, 0f)
        machine.cancelGesture()
        assertEquals(0f, machine.drag(120f, PullSource.Finger), 0f)
        assertEquals(0f, machine.state.offsetPx, 0f)
        assertFalse(machine.release(100L))
        assertNull(machine.state.deadlineMillis)
        assertEquals(20f, machine.drag(40f, PullSource.Finger), 0f)
    }

    private fun startRefresh(): Boolean {
        machine.drag(120f, PullSource.Finger)
        return machine.release(100L)
    }
}
