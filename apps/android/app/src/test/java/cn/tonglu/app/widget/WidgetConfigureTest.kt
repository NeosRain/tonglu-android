package cn.tonglu.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetConfigureTest {
    @Test
    fun `按部件识别种类`() {
        // 场景：按 appWidgetId 对应的 provider 类名识别部件种类，三个接收器各归其类，未知类名返回 null（issue #066）
        assertEquals(WidgetKind.Calendar, widgetKindForProvider("cn.tonglu.app.widget.CalendarWidgetReceiver"))
        assertEquals(WidgetKind.Today, widgetKindForProvider("cn.tonglu.app.widget.TodayWidgetReceiver"))
        assertEquals(WidgetKind.Week, widgetKindForProvider("cn.tonglu.app.widget.WeekWidgetReceiver"))
        assertNull(widgetKindForProvider("cn.tonglu.app.widget.UnknownReceiver"))
        assertNull(widgetKindForProvider(null))
    }
}
