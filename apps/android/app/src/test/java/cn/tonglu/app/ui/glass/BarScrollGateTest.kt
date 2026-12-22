package cn.tonglu.app.ui.glass

import cn.tonglu.app.ui.glass.BarScrollGate.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class BarScrollGateTest {
    private val gate = BarScrollGate(hideThreshold = 56f, showThreshold = 20f)

    @Test fun `短页面往上推时内容没滚动，两栏保持显示`() {
        // 场景：短页面上推 300px，内容没有滚动，两栏保持显示（issue #087）
        assertEquals(Action.None, gate.onPreScroll(-300f))
        assertEquals(Action.None, gate.onPostScroll(0f))
    }

    @Test fun `内容真的往上滚过阈值才收起`() {
        // 场景：内容上滚刚到阈值时保持显示，再滚 1px 才收起（issue #087）
        assertEquals(Action.None, gate.onPreScroll(-56f))
        assertEquals(Action.None, gate.onPostScroll(-56f))
        assertEquals(Action.None, gate.onPreScroll(-1f))
        assertEquals(Action.Hide, gate.onPostScroll(-1f))
    }

    @Test fun `收起后手指往下拉过阈值就露出，即使内容已经到顶`() {
        // 场景：两栏收起后列表已到顶，手指下拉超过阈值，两栏露出（issue #087）
        assertEquals(Action.Hide, gate.onPostScroll(-60f))
        assertEquals(Action.None, gate.onPreScroll(20f))
        assertEquals(Action.None, gate.onPostScroll(0f))
        assertEquals(Action.Show, gate.onPreScroll(1f))
        assertEquals(Action.None, gate.onPostScroll(0f))
    }

    @Test fun `来回小幅蹭动不会累积触发收起`() {
        // 场景：上滚未达阈值，下移一点再上滚，两段距离不合并（issue #087）
        assertEquals(Action.None, gate.onPostScroll(-40f))
        assertEquals(Action.None, gate.onPreScroll(1f))
        assertEquals(Action.None, gate.onPostScroll(0f))
        assertEquals(Action.None, gate.onPreScroll(-40f))
        assertEquals(Action.None, gate.onPostScroll(-40f))
    }

    @Test fun `只推动了一小段就到底的页面不收起`() {
        // 场景：手指上推 300px，内容只滚了 30px 就到底，两栏保持显示（issue #087）
        assertEquals(Action.None, gate.onPreScroll(-300f))
        assertEquals(Action.None, gate.onPostScroll(-30f))
    }

    @Test fun `收起后反向上推即使没滚动也会清零下拉距离`() {
        // 场景：收起后两次短下拉之间反向上推，内容没动，两栏也不会提前露出（issue #087）
        assertEquals(Action.Hide, gate.onPostScroll(-60f))
        assertEquals(Action.None, gate.onPreScroll(15f))
        assertEquals(Action.None, gate.onPreScroll(-1f))
        assertEquals(Action.None, gate.onPostScroll(0f))
        assertEquals(Action.None, gate.onPreScroll(15f))
        assertEquals(Action.Show, gate.onPreScroll(6f))
    }
}
