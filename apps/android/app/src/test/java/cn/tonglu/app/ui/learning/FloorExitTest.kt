package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class FloorExitTest {
    private val exit = FloorExit(56f)

    @Test
    fun `内容区上推到底回到首页`() {
        // 场景：列表到底后累计上推，恰好 56dp 不退出，超过后抬手退出并清零（issue #061）
        exit.drag(-56f, canScrollForward = false)
        assertFalse(exit.release())
        exit.drag(-30f, canScrollForward = false)
        exit.drag(-27f, canScrollForward = false)
        assertTrue(exit.release())
        assertFalse(exit.release())
    }

    @Test
    fun `列表还能滚时上推不退出`() {
        // 场景：列表仍能滚动时上推，只有到底后的剩余距离计入退出手势（issue #061）
        exit.drag(-100f, canScrollForward = true)
        exit.drag(-10f, canScrollForward = false)
        assertFalse(exit.release())
    }

    @Test
    fun `到底上推后往回拉取消退出`() {
        // 场景：在底部上推越线后往回拉，松手留在刷题室（issue #061）
        exit.drag(-70f, canScrollForward = false)
        exit.drag(20f, canScrollForward = false)
        assertFalse(exit.release())
    }
}
