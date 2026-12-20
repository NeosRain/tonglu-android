package cn.tonglu.app.ui.pullrefresh

import org.junit.Assert.*
import org.junit.Test

class FloorSinkTest {
    @Test
    fun `过刷新线后首页整页下沉并露出二楼`() {
        // 场景：过刷新线后首页连续下沉，二楼线处露出 312dp，越线后继续跟手（issue #064）
        assertEquals(FloorSink(0f, 0f, 0f), floorSink(40f, 52f, 156f))
        assertEquals(FloorSink(0f, 0f, 0f), floorSink(52f, 52f, 156f))
        assertEquals(FloorSink(156f, 12f, .5f), floorSink(104f, 52f, 156f))
        assertEquals(FloorSink(312f, 24f, 1f), floorSink(156f, 52f, 156f))
        assertEquals(FloorSink(340f, 24f, 1f), floorSink(170f, 52f, 156f))
    }
}
