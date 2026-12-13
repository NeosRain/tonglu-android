package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableWindowMotionTest {
    private val screen = Size(1080f, 2400f)
    private val card = Rect(40f, 600f, 1040f, 1400f)
    private val current = Rect(40f, 500f, 1040f, 1300f)

    @Test fun 窗口首帧前不起表() = runBlocking {
        // 场景：独立窗口尚未绘制，展开保持在起点，首帧后才启动 320ms 动画（issue #032）
        val window = TimetableWindowMotion()
        var duration = 0
        val enter = launch(start = CoroutineStart.UNDISPATCHED) { window.enter { duration = it } }
        assertEquals(0, duration)
        window.onDrawn()
        enter.join()
        assertEquals(320, duration)
    }

    @Test fun 展开到一半时位于卡片与全屏正中() {
        // 场景：首页课表展开一半，四边和圆角均在中点（issue #032）
        val frame = timetableFrame(.5f, card, screen)
        assertEquals(Rect(20f, 300f, 1060f, 1900f), frame.bounds)
        assertEquals(12.dp, frame.corner)
        assertEquals(1f, frame.alpha)
    }

    @Test fun 侧滑松手后从手指位置继续收回卡片() {
        // 场景：左侧滑到一半松手，保留最后一帧缩放和位移并收回新位置（issue #033）
        val held = timetableFrame(1f, card, screen, .5f, true)
        assertEquals(151.2f, held.bounds.left, .001f)
        assertEquals(2304f, held.bounds.bottom, .001f)
        assertEquals(held, held.returnTo(current, 0f))
        assertEquals(95.6f, held.returnTo(current, .5f).bounds.left, .001f)
        assertEquals(current, held.returnTo(current, 1f).bounds)
    }

    @Test fun 返回键收回到卡片当前位置() {
        // 场景：全屏按返回或关闭，连续缩回当前课表卡片（issue #033）
        val full = timetableFrame(1f, card, screen)
        assertEquals(Rect(0f, 0f, 1080f, 2400f), full.returnTo(current, 0f).bounds)
        assertEquals(Rect(20f, 250f, 1060f, 1850f), full.returnTo(current, .5f).bounds)
        assertEquals(current, full.returnTo(current, 1f).bounds)
    }

    @Test fun 来源卡片不在屏幕上时淡出() {
        // 场景：来源滚出屏幕或已移除，收起时只降低透明度（issue #033）
        val full = timetableFrame(1f, card, screen)
        val halfway = full.returnTo(Rect.Zero, .5f)
        assertEquals(Rect(0f, 0f, 1080f, 2400f), halfway.bounds)
        assertEquals(.5f, halfway.alpha)
        assertEquals(0f, full.returnTo(Rect(40f, -900f, 1040f, -100f), 1f).alpha)
    }

    @Test fun 下拖时卡片已移出屏幕也不飞向默认矩形() {
        // 场景：卡片已经滚走，下拖再松手应在原位连续淡出（issue #033）
        val drag = timetableFrame(.75f, Rect.Zero, screen)
        assertEquals(Rect(0f, 0f, 1080f, 2400f), drag.bounds)
        assertEquals(.75f, drag.alpha)
        assertEquals(.375f, drag.returnTo(Rect.Zero, .5f).alpha)
    }

    @Test fun 右侧滑松手时保留向左的位移() {
        // 场景：从右侧向内拖动后松手，首帧保留负偏移（issue #033）
        val held = timetableFrame(1f, card, screen, .5f, false)
        assertEquals(-151.2f, held.returnTo(current, 0f).bounds.left, .001f)
        assertEquals(current, held.returnTo(current, 1f).bounds)
    }
}
