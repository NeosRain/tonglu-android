package cn.tonglu.app.ui.learning

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi", application = android.app.Application::class)
class QuizFloorExitComposeTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var list: LazyListState
    private val state = FloorExitState()
    private var exits = 0

    private fun openFloor(first: Int) {
        compose.setContent {
            list = rememberLazyListState(first)
            Column(Modifier.size(300.dp, 320.dp)) {
                QuizFloorExitList(list, state, pulled = false, isClosing = { false }, exit = { exits++ }) {
                    items(6) { Spacer(Modifier.height(64.dp)) }
                }
            }
        }
    }

    private val bar get() = compose.onNodeWithText("上推返回")

    @Test
    fun `在底部条上往上推能回首页`() {
        // 场景：列表停在底部，从底部条边缘上推，松手回首页（issue #100）
        openFloor(first = 5)
        compose.runOnIdle { assertFalse(list.canScrollForward) }
        bar.assertHeightIsAtLeast(56.dp).performTouchInput {
            down(bottomRight - Offset(8f, 4f))
            moveBy(Offset(0f, -64f))
        }
        compose.runOnIdle {
            assertEquals(0, exits)
            assertEquals(64f, state.shift)
        }
        bar.performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(1, exits)
            assertEquals(64f, state.shift)
        }
    }

    @Test
    fun `列表停在中间时，推底部条也能回首页`() {
        // 场景：列表上下都能滚动，从底部条上推，直接回首页（issue #100）
        openFloor(first = 1)
        compose.runOnIdle { assertTrue(list.canScrollBackward && list.canScrollForward) }
        bar.performTouchInput { swipe(center, center - Offset(0f, 96f)) }
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun `点底部条仍然回首页且只触发一次`() {
        // 场景：手指在底部条按下并原地抬起，只返回一次（issue #100）
        openFloor(first = 1)
        bar.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, exits) }
    }

    @Test
    fun `从列表中间一路滑到底松手，仍留在刷题室`() {
        // 场景：列表中间起推，滑到底还有上推余量，松手不退出（issue #100）
        openFloor(first = 1)
        compose.runOnIdle { assertTrue(list.canScrollBackward && list.canScrollForward) }
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.runOnIdle {
            assertFalse(list.canScrollForward)
            assertEquals(0, exits)
        }
    }

    @Test
    fun `列表离底十六dp时先滚完余量再推起首页`() {
        // 场景：列表离底 16dp 时起推，同一手势滚到底后还能推起首页并退出（issue #100）
        openFloor(first = 5)
        compose.runOnIdle { runBlocking { list.scrollBy(-16f) } }
        compose.runOnIdle { assertTrue(list.canScrollForward) }
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        compose.runOnIdle {
            assertFalse(list.canScrollForward)
            assertEquals(1, exits)
        }
    }

    @Test
    fun `底部条短推快甩按速度退出`() {
        // 场景：底部条快速上推 24px，未过距离线也能退出并保留松手帧（issue #100）
        openFloor(first = 1)
        bar.performTouchInput {
            down(center)
            moveBy(Offset(0f, -12f), delayMillis = 12)
            moveBy(Offset(0f, -12f), delayMillis = 12)
            up()
        }
        compose.runOnIdle {
            assertEquals(1, exits)
            assertEquals(24f, state.shift)
        }
    }

    @Test
    fun `底部条慢推不足不会触发点击`() {
        // 场景：底部条慢推超过触摸容差但没有过距离线，松手只回弹（issue #100）
        openFloor(first = 1)
        bar.performTouchInput { swipe(center, center - Offset(0f, 32f), durationMillis = 600) }
        compose.runOnIdle {
            assertEquals(0, exits)
            assertEquals(0f, state.shift)
        }
    }
}
