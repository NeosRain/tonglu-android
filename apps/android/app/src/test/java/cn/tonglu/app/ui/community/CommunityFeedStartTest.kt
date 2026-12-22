package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.school.CommunityScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CommunityFeedStartTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 启动时帖子加载完停在第一条() {
        // 场景：打开 App 进社区，先显示加载圈再到 20 条帖子，列表停在第一条而不是跳到中间或末尾（issue #105）
        var posts by mutableStateOf(emptyList<String>())
        val state = LazyListState()
        compose.setContent {
            LazyColumn(state = state) {
                feedRows(posts, { it }, { Text("加载中", Modifier.height(48.dp)) }) { Text(it, Modifier.height(200.dp)) }
            }
        }
        compose.onNodeWithText("加载中").assertIsDisplayed()
        compose.runOnIdle { posts = List(20) { "帖子${it + 1}" } }
        compose.onNodeWithText("帖子1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, state.firstVisibleItemIndex) }
    }

    @Test fun 列表不在顶部时横幅收起不盖帖子() {
        // 场景：列表停在中间时顶栏仍展开，今日热门横幅高度收为 0，回到顶部再展开（issue #105）
        var collapse by mutableFloatStateOf(0f)
        compose.setContent {
            Column(Modifier.testTag("header")) {
                CommunityChannelHeader(
                    search = "", onSearchChange = {}, onClear = {}, tab = CommunityHomeTab.Recommended, onSelect = {},
                    openSearch = {}, range = CommunityScope.PROVINCE, schoolSelected = true, onScope = {}, onHot = {},
                    banner = { Box(Modifier.fillMaxWidth().height(150.dp)) }, bannerCollapse = { collapse },
                )
            }
        }
        fun height() = compose.onNodeWithTag("header").fetchSemanticsNode().size.height
        val open = height()
        compose.runOnIdle { collapse = 1f }
        compose.waitForIdle()
        assertEquals(150f, (open - height()) / compose.density.density, 1f)
        compose.runOnIdle { collapse = 0f }
        compose.waitForIdle()
        assertEquals(open, height())
    }
}
