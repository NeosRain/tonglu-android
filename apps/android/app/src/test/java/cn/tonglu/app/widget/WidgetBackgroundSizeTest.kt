package cn.tonglu.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetBackgroundSizeTest {
    @Test
    fun `背景图按部件尺寸缩放`() {
        // 场景：屏幕宽 1200px、部件 4×2 格，背景图长边不超过 1200 且宽高比与部件一致（issue #066）
        val size = widgetBackgroundSize(columns = 4, rows = 2, screenWidthPx = 1200)
        assertEquals(1200, size.width)
        assertEquals(600, size.height)
        assertTrue(maxOf(size.width, size.height) <= 1200)
        assertEquals(2f, size.width.toFloat() / size.height, 0.001f)
    }
}
