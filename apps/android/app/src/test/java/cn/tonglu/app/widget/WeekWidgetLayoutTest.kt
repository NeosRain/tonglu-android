package cn.tonglu.app.widget

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekWidgetLayoutTest {
    @Test
    fun `拉高后滚动区跟着变高`() {
        // 场景：头部行高不变，卡片从 320dp 拉到 500dp，滚动预算增加 180dp（issue #065）
        assertEquals(240.dp, WeekWidgetLayout.listHeight(320.dp, 18.dp, 15.dp, 12.dp))
        assertEquals(420.dp, WeekWidgetLayout.listHeight(500.dp, 18.dp, 15.dp, 12.dp))
    }
}
