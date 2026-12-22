package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Test

class CommunityTabsTest {
    @Test fun 社区顶栏不再有热榜Tab() {
        // 场景：打开社区，频道只保留关注、头条、圈子并按此顺序滑动（issue #091）
        assertEquals(listOf("following", "recommended", "circles"), communityFeedTabs.map { it.savedValue })
    }

    @Test fun 恢复旧的热榜Tab时回退到头条() {
        // 场景：升级前保存的是热榜，恢复频道时进入头条（issue #091）
        assertEquals(CommunityHomeTab.Recommended, restoreCommunityHomeTab("hot"))
    }
}
