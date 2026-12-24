package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.MainTabNavigator
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CommunityChannelTabsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 从首页直接去二手书不会停在社区() {
        // 场景：刚打开 App，社区页还没出现过，点「二手书」要一次到位（issue #168）
        lateinit var pager: PagerState
        lateinit var navigator: MainTabNavigator
        compose.setContent {
            pager = rememberPagerState { 4 }
            val scope = rememberCoroutineScope()
            navigator = MainTabNavigator(pager, scope)
            HorizontalPager(pager) { page ->
                Box(Modifier.fillMaxSize()) {
                    if (page == 1) CommunityChannelTabs(CommunityHomeTab.Recommended, {}, {}, true)
                }
            }
        }
        compose.runOnIdle { navigator.select(2) }
        compose.waitForIdle()
        assertEquals(2, pager.currentPage)
    }

    @Test fun 屏幕窄时选中的频道会露出来() {
        // 场景：频道栏放不下时切到最后一个频道，它自己滚到可见处（issue #168）
        var tab by mutableStateOf(communityFeedTabs.first())
        compose.setContent {
            Box(Modifier.width(190.dp)) { CommunityChannelTabs(tab, {}, {}, true) }
        }
        compose.runOnIdle { tab = communityFeedTabs.last() }
        compose.onNodeWithText("圈子").assertIsDisplayed()
    }
}
