package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Test

class HotPageTest {
    @Test fun 前三名用金银铜色其余灰色() {
        // 场景：展示热榜，前三名依名次着色，第四名及以后使用灰色（issue #091）
        assertEquals(0xFFE0A33A, hotRankColor(1))
        assertEquals(0xFF94A3B8, hotRankColor(2))
        assertEquals(0xFFC2410C, hotRankColor(3))
        assertEquals(0xFF808080, hotRankColor(4))
        assertEquals(0xFF808080, hotRankColor(20))
    }
}
