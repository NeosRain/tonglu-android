package cn.tonglu.app.ui.community

import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.ui.pullrefresh.PullRefreshMachine
import cn.tonglu.app.ui.pullrefresh.PullSource
import cn.tonglu.app.ui.pullrefresh.quoteReadingMillis
import org.junit.Assert.*
import org.junit.Test

class CommunityIssuesTest {
    @Test fun `刷新完诗句至少停留一秒半`() {
        // 场景：页面先完成，短句至少保留一秒半再收起（issue #024）
        val machine = PullRefreshMachine(52f, 84f, "春风")
        machine.drag(120f, PullSource.Finger)
        machine.release(100L)
        machine.pageFinished()
        assertTrue(machine.state.reading)
        assertEquals(84f, machine.state.offsetPx, 0f)
        assertEquals(1500L, quoteReadingMillis("春风"))
        assertEquals(1500L, quoteReadingMillis("一二三四五六七八九十一二三四五六")) // 16 字×80=1280，按 #030 新规则夹到 1500
        machine.readingFinished()
        assertEquals(0f, machine.state.offsetPx, 0f)
    }

    @Test fun `下拉中途上推时刷新区跟手收回`() {
        // 场景：下拉过线后上推，仍高于阈值时松手也不应反弹刷新（issue #001）
        val machine = PullRefreshMachine<String>(52f, 84f)
        machine.drag(160f, PullSource.Finger)
        val pulled = machine.state.offsetPx
        assertTrue(pulled > 52f) // 已过刷新线（#064 起 60dp 后有渐进阻尼，不再是整 80）
        assertEquals(-10f, machine.drag(-10f, PullSource.Finger), 0f)
        assertEquals(pulled - 10f, machine.state.offsetPx, 0.001f) // 上推不加阻尼，完全跟手
        assertFalse(machine.release(100L))
        assertEquals(0f, machine.state.offsetPx, 0f)
    }

    @Test fun `阅读中上推不会被旧的收起动作打断`() {
        // 场景：手指已接管阅读区，原来的阅读结束事件不改变当前位移（issue #001）
        val machine = PullRefreshMachine(52f, 84f, "春风")
        machine.drag(120f, PullSource.Finger)
        machine.release(100L)
        machine.pageFinished()
        machine.drag(-10f, PullSource.Finger)
        machine.readingFinished()
        assertEquals(74f, machine.state.offsetPx, 0f)
        assertFalse(machine.release(300L))
        assertEquals(0f, machine.state.offsetPx, 0f)
    }

    @Test fun `顶部标签是关注头条热榜圈子`() {
        // 场景：移除顶部话题后，左右滑动依次经过四个频道。
        assertEquals(listOf("following", "recommended", "hot", "circles"), communityFeedTabs.map { it.savedValue })
    }

    @Test fun `发帖范围只有本校和辽宁`() {
        // 场景：发帖和筛选使用同一份范围，只允许本校和辽宁。
        assertEquals(listOf("本校", "辽宁"), CommunityScope.entries.map { it.label })
    }

    @Test fun `列表底部留出FAB空间`() {
        // 场景：底栏比系统边距高时，最后一张卡仍能滚到按钮上方（issue #026）
        assertEquals(184.dp, communityBottomPadding(96.dp, 24.dp))
    }

    @Test fun `横向滑动由横幅接住`() {
        // 场景：超过阈值锁定方向，后续斜滑不切换归属（issue #027）
        val horizontal = BannerGesture()
        assertFalse(horizontal.move(3f, 1f, 8f))
        assertTrue(horizontal.move(12f, 5f, 8f))
        assertTrue(horizontal.move(13f, 30f, 8f))
        val vertical = BannerGesture()
        assertFalse(vertical.move(4f, 12f, 8f))
        assertFalse(vertical.move(30f, 13f, 8f))
    }

    @Test fun `触摸横幅时暂停轮播`() {
        // 场景：按下或松手惯性滚动中都不翻页，停稳才恢复（issue #027）
        assertFalse(bannerCanAdvance(true, false))
        assertFalse(bannerCanAdvance(false, true))
        assertTrue(bannerCanAdvance(false, false))
    }
}
