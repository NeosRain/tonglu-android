package cn.tonglu.app.widget

import org.junit.Assert.assertTrue
import org.junit.Test

class WeekGridArtworkTest {
    @Test
    fun `有背景图时网格位图预算变小`() {
        // 场景：完整课表启用 1200×900 背景图后，网格位图渲染预算扣掉背景那份，缩放倍数比无图时小（issue #066）
        val without = WeekGridArtwork.scaleFor(320f, 7, 1200, 2608, 3f, 3)
        val with = WeekGridArtwork.scaleFor(320f, 7, 1200, 2608, 3f, 3, backgroundBytes = 1200L * 900L * 4L)
        assertTrue(with < without)
    }
}
