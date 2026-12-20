package cn.tonglu.app.widget

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarWidgetLayoutTest {
    @Test
    fun `拉高后多显示一条倒计时`() {
        // 场景：有两条倒计时，卡片从 62dp 拉到 80dp，第二条刚好放得下（issue #065）
        assertEquals(1, CalendarWidgetLayout.countdownRowsFor(62.dp, 2))
        assertEquals(1, CalendarWidgetLayout.countdownRowsFor(79.dp, 2))
        assertEquals(2, CalendarWidgetLayout.countdownRowsFor(80.dp, 2))
    }
}
