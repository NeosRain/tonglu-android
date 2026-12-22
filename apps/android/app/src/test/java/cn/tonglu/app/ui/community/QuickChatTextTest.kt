package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.QuickChatItem
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickChatTextTest {
    @Test fun 剩余时间文案() {
        // 场景：快聊剩余不足整小时的部分舍去，不足一小时提示即将消失（issue #099）
        assertEquals("剩 21 小时", quickChatExpiry(77_040_000L))
        assertEquals("剩 1 小时", quickChatExpiry(3_600_000L))
        assertEquals("即将消失", quickChatExpiry(2_400_000L))
        assertEquals(null, quickChatExpiry(0L))
    }

    @Test fun 只数上次打开之后别人发的未过期消息() {
        // 场景：排除到期、恰好在上次打开时发布和自己的消息（issue #099）
        val items = listOf(
            QuickChatItem("甲", "过期", 86_400_100),
            QuickChatItem("乙", "已读", 172_800_050),
            QuickChatItem("我", "自己", 172_800_060, mine = true),
            QuickChatItem("丙", "新", 172_800_051),
        )
        assertEquals(1, quickChatUnread(items, lastOpened = 86_400_050, now = 86_400_100))
        assertEquals(0, quickChatUnread(items.take(1), lastOpened = 0, now = 86_400_100))
    }

    @Test fun `没有新消息不显示数字，五十条显示五十加`() {
        // 场景：入口只显示非零计数，达到查询上限时提示五十加（issue #099）
        assertEquals(null, quickChatBadge(0))
        assertEquals("49 条新", quickChatBadge(49))
        assertEquals("50+ 条新", quickChatBadge(50))
    }
}
