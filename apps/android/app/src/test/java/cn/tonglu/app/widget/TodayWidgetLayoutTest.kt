package cn.tonglu.app.widget

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayWidgetLayoutTest {
    @Test
    fun `拉高后显示更多节次`() {
        // 场景：课程列表可用高度从 110dp 拉到 250dp，标准行容量从两节增至五节（issue #065）
        assertEquals(2, TodayWidgetLayout.rowsFor(110.dp))
        assertEquals(5, TodayWidgetLayout.rowsFor(250.dp))
    }
}
