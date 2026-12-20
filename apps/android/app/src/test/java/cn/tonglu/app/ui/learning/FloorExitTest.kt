package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class FloorExitTest {
    private val exit = FloorExit(96f)

    @Test
    fun `滑到底的同一手势不会退出`() {
        // 场景：手势从列表中途开始，滑到底后仍有上推余量，松手不退出（issue #064）
        exit.start(canScrollForward = true)
        assertEquals(0f, exit.drag(-300f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `上推不够松手弹回`() {
        // 场景：在底部上推 150px，松手应回到原位（issue #064）
        exit.start(canScrollForward = false)
        exit.drag(-150f, canScrollForward = false)
        assertEquals(75f, exit.offsetPx)
        assertFalse(exit.release())
        assertEquals(0f, exit.offsetPx)
    }

    @Test
    fun `在底部重新上推跟手并退出`() {
        // 场景：手势从底部开始，上推 300px 后松手退出且只退出一次（issue #064）
        exit.start(canScrollForward = false)
        assertEquals(-300f, exit.drag(-300f, canScrollForward = false))
        assertEquals(150f, exit.offsetPx)
        assertTrue(exit.release())
        assertFalse(exit.release())
    }

    @Test
    fun `列表还能滚时上推不退出`() {
        // 场景：列表仍能滚动时上推，列表正常滚动且松手不退出（issue #064）
        exit.start(canScrollForward = true)
        assertEquals(0f, exit.drag(-300f, canScrollForward = true))
        assertFalse(exit.release())
    }

    @Test
    fun `到底上推后往回拉取消退出`() {
        // 场景：在底部上推越线后往回拉，回到原位就取消，多余下拉交给列表（issue #064）
        exit.start(canScrollForward = false)
        exit.drag(-300f, canScrollForward = false)
        exit.drag(80f, canScrollForward = false)
        assertEquals(110f, exit.offsetPx)
        assertEquals(220f, exit.drag(250f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `恰好上移九十六像素不退出`() {
        // 场景：在底部连续上推，页面恰好移动 96px 时松手应弹回（issue #064）
        exit.start(canScrollForward = false)
        exit.drag(-100f, canScrollForward = false)
        exit.drag(-92f, canScrollForward = false)
        assertEquals(96f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `松手后的惯性余量不触发退出`() {
        // 场景：底部短推松手后没有新的按下，后续滚动不能累积位移（issue #064）
        exit.start(canScrollForward = false)
        exit.drag(-60f, canScrollForward = false)
        assertFalse(exit.release())
        assertEquals(0f, exit.drag(-300f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }
}
