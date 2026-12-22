package cn.tonglu.app.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class PagerSettleComposeTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var outer: PagerState
    private val viewport get() = compose.onNodeWithTag("viewport")

    private fun open(innerPages: Int) {
        compose.setContent {
            outer = rememberPagerState(initialPage = 1) { 3 }
            val viewport = Modifier.fillMaxWidth().height(320.dp).testTag("viewport")
            HorizontalPager(outer, viewport.settleOnRelease(outer)) { page ->
                Box(Modifier.fillMaxSize()) {
                    if (page == 0) {
                        val inner = rememberPagerState { innerPages }
                        HorizontalPager(inner, Modifier.fillMaxWidth().height(160.dp)) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun interruptReturn() {
        viewport.performTouchInput {
            down(Offset(width * .1f, height * .75f))
            repeat(8) { moveBy(Offset(width * .065f, 0f), 16) }
            up()
        }
        compose.mainClock.advanceTimeUntil(1_000) {
            outer.currentPage == 0 && outer.currentPageOffsetFraction in 0.12f..0.32f
        }
        assertTrue(outer.isScrollInProgress)
        viewport.performTouchInput {
            down(Offset(width * .45f, height * .25f))
        }
        compose.mainClock.advanceTimeBy(96)
        viewport.performTouchInput {
            // 第一段位移直接越过触摸阈值，才能让内层抢到拖动。小步起滑会由外层正常归位。
            moveBy(Offset(-width * .08f, 0f), 16)
            repeat(3) { moveBy(Offset(-width * .03f, 0f), 16) }
        }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("横拖时应偏离整页", outer.currentPageOffsetFraction != 0f)
    }

    private fun assertSettled() {
        compose.mainClock.advanceTimeBy(2_000)
        compose.runOnIdle {
            assertFalse(outer.isScrollInProgress)
            assertEquals(0f, outer.currentPageOffsetFraction, 0f)
        }
    }

    @Test fun `外层没停稳时从内层卡片横滑松手，最终停在整页`() {
        // 场景：外层回首页途中从单页卡片快速左滑，松手后不能卡在两页中间（issue #088）
        open(1)
        interruptReturn()
        viewport.performTouchInput { up() }
        assertSettled()
        assertEquals(1, outer.currentPage)
    }

    @Test fun 双页卡片横滑松手后外层停在整页() {
        // 场景：外层回首页途中从双页卡片快速左滑，松手后外层也要归位（issue #088）
        open(2)
        interruptReturn()
        viewport.performTouchInput { up() }
        assertSettled()
        assertEquals(1, outer.currentPage)
    }

    @Test fun 手势被系统取消后也停在整页() {
        // 场景：嵌套拖动期间系统取消触摸，外层应回到最近一页（issue #088）
        open(2)
        interruptReturn()
        viewport.performTouchInput { cancel() }
        assertSettled()
        assertEquals(0, outer.currentPage)
    }

    @Test fun 最后一根手指抬起后才归位() {
        // 场景：快滑后换指按住，不能提前归位，第二指静止松手时不沿用第一指速度（issue #088）
        open(2)
        interruptReturn()
        viewport.performTouchInput {
            down(1, Offset(width * .4f, height * .25f))
            up(0)
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertFalse(outer.isScrollInProgress)
        assertTrue(outer.currentPageOffsetFraction != 0f)
        viewport.performTouchInput { up(1) }
        assertSettled()
        assertEquals(0, outer.currentPage)
    }

    @Test fun `停稳后正常滑动，落点和不接修饰符时一致`() {
        // 场景：分页已停稳，从空白处慢拖或快滑相同距离，保留原生分页的目标（issue #088）
        lateinit var control: PagerState
        compose.setContent {
            control = rememberPagerState(initialPage = 1) { 3 }
            outer = rememberPagerState(initialPage = 1) { 3 }
            val size = Modifier.fillMaxWidth().height(160.dp)
            Column {
                HorizontalPager(control, size.testTag("control")) { Box(Modifier.fillMaxSize()) }
                HorizontalPager(outer, size.testTag("viewport").settleOnRelease(outer)) { Box(Modifier.fillMaxSize()) }
            }
        }
        fun compareLanding(duration: Long, expected: Int) {
            for (tag in listOf("control", "viewport")) {
                compose.onNodeWithTag(tag).performTouchInput {
                    swipe(center, center - Offset(width * .3f, 0f), duration)
                }
                compose.waitForIdle()
            }
            assertEquals(expected, control.currentPage)
            assertEquals(control.currentPage, outer.currentPage)
            assertEquals(0f, outer.currentPageOffsetFraction, 0f)
        }
        compareLanding(duration = 480, expected = 1)
        compareLanding(duration = 96, expected = 2)
    }

    @Test fun `归位途中再次按下，跟随手指而不是继续动画`() {
        // 场景：补归位尚未结束时再次按下，动画停止且反向拖动能改变位置（issue #088）
        open(2)
        interruptReturn()
        viewport.performTouchInput { up() }
        compose.mainClock.advanceTimeUntil(1_000) { outer.currentPage == 1 }
        assertTrue(outer.isScrollInProgress)
        viewport.performTouchInput { down(Offset(width * .2f, height * .25f)) }
        compose.mainClock.advanceTimeByFrame()
        val held = outer.currentPage + outer.currentPageOffsetFraction
        compose.mainClock.advanceTimeBy(500)
        assertEquals(held, outer.currentPage + outer.currentPageOffsetFraction, .001f)
        viewport.performTouchInput { moveBy(Offset(width * .15f, 0f)) }
        compose.mainClock.advanceTimeByFrame()
        assertTrue(outer.currentPage + outer.currentPageOffsetFraction < held)
        viewport.performTouchInput { up() }
        assertSettled()
    }
}
