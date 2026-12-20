package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRefreshMachineTest {
    private val machine = PullRefreshMachine(52f, 84f, "上一条一言")

    @Test
    fun `起步下拉手感不变`() {
        // 场景：手指下拉 100px，刷新线附近仍跟手移动 45 到 50px（issue #064）
        val home = PullRefreshMachine<String>(52f, 84f, floorTriggerPx = 156f)
        for (pull in listOf(machine, home)) {
            pull.drag(100f, PullSource.Finger)
            assertTrue(pull.state.offsetPx in 45f..50f)
        }
    }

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

    @Test
    fun `刷新周期内到达的新句不替换当前句`() {
        // 场景：转圈和阅读时各收到新句，始终显示松手时的句子（issue #030）
        startRefresh()
        machine.quoteArrived("预取的一言")
        assertEquals("上一条一言", machine.state.quote)
        machine.pageFinished()
        machine.quoteArrived("阅读时到达的一言")
        assertEquals("上一条一言", machine.state.quote)
    }

    @Test
    fun `收起后下次下拉显示预取的新句`() {
        // 场景：阅读时预取成功，收起后再次下拉显示预取的句子（issue #030）
        startRefresh()
        machine.pageFinished()
        machine.quoteArrived("下一条一言")
        machine.readingFinished()
        machine.drag(60f, PullSource.Finger)
        assertEquals("下一条一言", machine.state.quote)
    }

    @Test
    fun `刷新超时收起后显示预取的新句`() {
        // 场景：页面刷新超时，收起后再次下拉显示预取的句子（issue #030）
        startRefresh()
        machine.quoteArrived("下一条一言")
        machine.timeout(10_100L)
        machine.drag(60f, PullSource.Finger)
        assertEquals("下一条一言", machine.state.quote)
    }

    @Test
    fun `未触发刷新时收起后才换句`() {
        // 场景：轻拉时收到新句，松手未触发刷新，下一次下拉才换句（issue #030）
        machine.drag(60f, PullSource.Finger)
        machine.quoteArrived("下一条一言")
        assertEquals("上一条一言", machine.state.quote)
        machine.release(100L)
        machine.drag(60f, PullSource.Finger)
        assertEquals("下一条一言", machine.state.quote)
    }

    @Test
    fun `没有当前句时新句直接显示`() {
        // 场景：首次下拉没有缓存，刷新期间收到首句就直接显示（issue #030）
        val empty = PullRefreshMachine<String>(52f, 84f)
        empty.drag(120f, PullSource.Finger)
        empty.release(100L)
        empty.quoteArrived("第一条一言")
        assertEquals("第一条一言", empty.state.quote)
    }

    @Test
    fun `阅读时长按字数夹在1500到2500`() {
        // 场景：阅读短句、普通句和长句，按每字 80 毫秒计时并限制上下界（issue #030）
        assertEquals(1500L, quoteReadingMillis("字".repeat(5)))
        assertEquals(2000L, quoteReadingMillis("字".repeat(25)))
        assertEquals(2500L, quoteReadingMillis("字".repeat(60)))
    }

    private fun startRefresh(): Boolean {
        machine.drag(120f, PullSource.Finger)
        return machine.release(100L)
    }
}
