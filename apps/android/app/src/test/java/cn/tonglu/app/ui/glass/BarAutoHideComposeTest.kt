package cn.tonglu.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BarAutoHideComposeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `不足一屏的列表上推后两栏仍然露出`() {
        // 场景：列表不足一屏，手指上推超过收起阈值，顶栏和底栏仍然露出（issue #087）
        lateinit var bars: BarAutoHide
        compose.setContent {
            bars = rememberBarAutoHide()
            Box(Modifier.nestedScroll(bars.connection)) {
                LazyColumn(Modifier.size(240.dp)) {
                    item { Spacer(Modifier.size(48.dp)) }
                }
            }
        }
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(0f, bars.hiddenFraction, 0f) }
    }
}
