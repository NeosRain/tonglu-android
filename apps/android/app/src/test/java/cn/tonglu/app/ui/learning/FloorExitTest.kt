package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class FloorExitTest {
    private val exit = FloorExit(thresholdPx = 48f, velocityThreshold = 200f, bottomTolerancePx = 24f)

    @Test
    fun `滑到底的同一手势不会退出`() {
        // 场景：手势从列表中途开始，滑到底后仍有上推余量，松手不退出（issue #064）
        exit.start(remainingPx = 300f)
        assertEquals(0f, exit.drag(-300f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `推不够且没有甩动时弹回`() {
        // 场景：在底部上推 47px，慢速松手应回到原位（issue #100）
        exit.start(remainingPx = 0f)
        exit.drag(-47f, canScrollForward = false)
        assertEquals(47f, exit.offsetPx)
        assertFalse(exit.release())
        assertEquals(0f, exit.offsetPx)
    }

    @Test
    fun `上推多少首页就上来多少`() {
        // 场景：手势从底部开始，上推 300px 后首页同步上移，松手只退出一次（issue #100）
        exit.start(remainingPx = 0f)
        assertEquals(-300f, exit.drag(-300f, canScrollForward = false))
        assertEquals(300f, exit.offsetPx)
        assertTrue(exit.release())
        assertFalse(exit.release())
    }

    @Test
    fun `列表还能滚时上推不退出`() {
        // 场景：列表仍能滚动时上推，列表正常滚动且松手不退出（issue #064）
        exit.start(remainingPx = 300f)
        assertEquals(0f, exit.drag(-300f, canScrollForward = true))
        assertFalse(exit.release())
    }

    @Test
    fun `到底上推后往回拉取消退出`() {
        // 场景：在底部上推越线后往回拉，回到原位就取消，多余下拉交给列表（issue #064）
        exit.start(remainingPx = 0f)
        exit.drag(-300f, canScrollForward = false)
        exit.drag(80f, canScrollForward = false)
        assertEquals(220f, exit.offsetPx)
        assertEquals(220f, exit.drag(250f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `恰好上移四十八像素不退出`() {
        // 场景：在底部连续上推，页面恰好移动 48px 时松手应弹回（issue #100）
        exit.start(remainingPx = 0f)
        exit.drag(-20f, canScrollForward = false)
        exit.drag(-28f, canScrollForward = false)
        assertEquals(48f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `松手后的惯性余量不触发退出`() {
        // 场景：底部短推松手后没有新的按下，后续滚动不能累积位移（issue #064）
        exit.start(remainingPx = 0f)
        exit.drag(-30f, canScrollForward = false)
        assertFalse(exit.release())
        assertEquals(0f, exit.drag(-300f, canScrollForward = false))
        assertEquals(0f, exit.offsetPx)
        assertFalse(exit.release())
    }

    @Test
    fun `推过四十八dp松手回首页`() {
        // 场景：密度为 1 时推过 48dp，下行速度恰好在线上，仍按距离退出（issue #100）
        exit.start(remainingPx = 0f)
        exit.drag(-49f, canScrollForward = false)
        assertTrue(exit.release(velocityY = 200f))
    }

    @Test
    fun `只推一小段但向上快甩也回首页`() {
        // 场景：底部只推 12px，向上甩过速度线，松手退出（issue #100）
        exit.start(remainingPx = 0f)
        exit.drag(-12f, canScrollForward = false)
        assertTrue(exit.release(velocityY = -201f))
    }

    @Test
    fun `推过线后向下甩则取消`() {
        // 场景：回拉后仍越过距离线，向下快甩松手，取消退出（issue #100）
        exit.start(remainingPx = 0f)
        exit.drag(-150f, canScrollForward = false)
        exit.drag(20f, canScrollForward = false)
        assertFalse(exit.release(velocityY = 201f))
    }

    @Test
    fun `没有位移时快甩不退出`() {
        // 场景：在底部没有推起首页，即使向上快甩也留在刷题室（issue #100）
        exit.start(remainingPx = 0f)
        assertFalse(exit.release(velocityY = -2000f))
    }

    @Test
    fun `按下时离底部不到二十四dp也能接着推走`() {
        // 场景：离底 23dp 时起推，列表先滚完余量，剩下的上推才带动首页（issue #100）
        exit.start(remainingPx = 23f)
        assertEquals(0f, exit.drag(-23f, canScrollForward = true))
        assertEquals(0f, exit.offsetPx)
        assertEquals(-50f, exit.drag(-50f, canScrollForward = false))
        assertEquals(50f, exit.offsetPx)
        assertTrue(exit.release())
    }

    @Test
    fun `按下时距底部恰好二十四dp仍算滚动列表`() {
        // 场景：离底恰好 24dp 时起推，触底后再快甩也不退出（issue #100）
        exit.start(remainingPx = 24f)
        assertEquals(0f, exit.drag(-100f, canScrollForward = false))
        assertFalse(exit.release(velocityY = -2000f))
    }
}
