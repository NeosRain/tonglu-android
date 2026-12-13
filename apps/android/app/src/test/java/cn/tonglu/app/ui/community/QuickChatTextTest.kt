package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickChatTextTest {
    @Test fun 剩余时间文案() {
        // 场景：快聊剩余不足整小时的部分舍去，不足一小时提示即将消失（12-12 条目16）
        assertEquals("21h后消", quickChatExpiry(77_040_000L))
        assertEquals("1h后消", quickChatExpiry(3_600_000L))
        assertEquals("即将消失", quickChatExpiry(2_400_000L))
        assertEquals(null, quickChatExpiry(0L))
    }
}
