package cn.tonglu.app.ui.learning

import org.junit.Assert.*
import org.junit.Test

class FloorTransitionTest {
    @Test
    fun `从下拉进入时二楼不从顶部滑入`() {
        // 场景：越线后松手，首页从松手位置继续下移，二楼保持原位（issue #069）
        assertEquals(FloorTransition(340f, 0f, 1f), floorEnter(true, 340f, 800f, 0f))
        assertEquals(FloorTransition(570f, 0f, 1f), floorEnter(true, 340f, 800f, .5f))
        assertEquals(FloorTransition(800f, 0f, 1f), floorEnter(true, 340f, 800f, 1f))
    }

    @Test
    fun `返回时二楼全程不透明`() {
        // 场景：上推从零到整屏，二楼始终不透明且静止（issue #069）
        for (shift in 0..800 step 10) {
            val frame = floorReturn(800f, shift.toFloat(), 0f)
            assertEquals(1f, frame.floorAlpha)
            assertEquals(0f, frame.floorPx)
        }
    }

    @Test
    fun `返回时首页从下方升起`() {
        // 场景：按返回或上推松手，首页从当前位置单调升到原位（issue #069）
        val positions = listOf(0f, .25f, .5f, .75f, 1f).map { floorReturn(800f, 0f, it).paperPx }
        assertEquals(listOf(800f, 600f, 400f, 200f, 0f), positions)
        assertEquals(680f, floorReturn(800f, 120f, 0f).paperPx)
        assertEquals(340f, floorReturn(800f, 120f, .5f).paperPx)
    }

    @Test
    fun `下拉进场中途按返回从当前帧回到首页`() {
        // 场景：下拉进场只播到一半就返回，纸从当前帧升到零位，不在松手处跳回（issue #069）
        assertEquals(570f, floorReverse(340f, 800f, .5f, .5f).paperPx)
        assertEquals(285f, floorReverse(340f, 800f, .5f, .25f).paperPx)
        assertEquals(0f, floorReverse(340f, 800f, .5f, 0f).paperPx)
    }

    @Test
    fun `按钮进入仍从顶部滑入`() {
        // 场景：点击横条，二楼从屏幕上方滑到原位（issue #069）
        assertEquals(-800f, floorEnter(false, 0f, 800f, 0f).floorPx)
        assertEquals(-400f, floorEnter(false, 0f, 800f, .5f).floorPx)
        assertEquals(0f, floorEnter(false, 0f, 800f, 1f).floorPx)
    }
}
