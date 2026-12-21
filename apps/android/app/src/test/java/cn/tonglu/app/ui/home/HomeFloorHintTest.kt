package cn.tonglu.app.ui.home

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.learning.FloorOverview
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class HomeFloorHintTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `横条随列表滚走`() {
        // 场景：首页横条可见，上滑到后续卡片，横条离开视口（issue #068）
        compose.setContent {
            HomeWidgetList(Modifier.height(240.dp), rememberLazyListState(), 0.dp, false, FloorOverview(), {}) {
                items(12) { Text("卡片 $it", Modifier.height(100.dp)) }
            }
        }
        val hint = compose.onNodeWithText("下拉进入刷题室", substring = true)
        hint.assertIsDisplayed()
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(6)
        compose.onNodeWithText("卡片 5").assertIsDisplayed()
        hint.assertIsNotDisplayed()
        list.performScrollToKey("quiz_floor_hint")
        hint.assertIsDisplayed()
    }
}
