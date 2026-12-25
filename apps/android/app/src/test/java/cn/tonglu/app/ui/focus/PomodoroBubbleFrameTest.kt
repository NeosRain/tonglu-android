package cn.tonglu.app.ui.focus

import org.junit.Assert.assertEquals
import org.junit.Test

class PomodoroBubbleFrameTest {
    private val collapsed = PomodoroBubbleSize(42f, 46f, 18f, 3f)
    private val expanded = PomodoroBubbleSize(232f, 180f, 20f, 6f)

    private fun frame(progress: Float, right: Boolean = true, collapsedInset: Float = 8f) = pomodoroBubbleFrame(
        progress = progress,
        screenWidth = 1000f,
        screenHeight = 2000f,
        collapsed = collapsed,
        expanded = expanded,
        anchorRight = right,
        collapsedInset = collapsedInset,
        yFraction = .5f,
        edgeInset = 8f,
        topInset = 80f,
        bottomInset = 140f,
    )

    @Test fun `收起时是小头像大小`() {
        // 场景：番茄钟小窗收起时，卡片应贴在右侧且是小头像的大小和圆角（issue #176）
        val frame = frame(0f)
        assertEquals(950f, frame.x, 0f)
        assertEquals(1000f, frame.y, 0f)
        assertEquals(42f, frame.width, 0f)
        assertEquals(46f, frame.height, 0f)
        assertEquals(18f, frame.corner, 0f)
        assertEquals(3f, frame.shadow, 0f)
        assertEquals(0f, frame.contentAlpha, 0f)
    }

    @Test fun `展开后是完整卡片大小`() {
        // 场景：番茄钟小窗完全展开后，卡片应是完整卡片的宽高、圆角、阴影和内容（issue #176）
        val frame = frame(1f)
        assertEquals(760f, frame.x, 0f)
        assertEquals(1000f, frame.y, 0f)
        assertEquals(232f, frame.width, 0f)
        assertEquals(180f, frame.height, 0f)
        assertEquals(20f, frame.corner, 0f)
        assertEquals(6f, frame.shadow, 0f)
        assertEquals(1f, frame.contentAlpha, 0f)
    }

    @Test fun `靠右时右边缘始终不离开屏幕边`() {
        // 场景：小窗贴在右侧展开或收起时，右边缘始终保持在屏幕右侧留白处（issue #176）
        for (step in 0..100) {
            val frame = frame(step / 100f)
            assertEquals(992f, frame.x + frame.width, 0f)
        }
    }

    @Test fun `卡片内容随展开逐渐出现`() {
        // 场景：小窗展开到一半时，卡片内容半透明，不是突然冒出来（issue #176）
        assertEquals(0f, frame(0f).contentAlpha, 0f)
        assertEquals(.5f, frame(.5f).contentAlpha, 0f)
        assertEquals(1f, frame(1f).contentAlpha, 0f)
    }

    @Test fun `收起时藏进屏幕边一小截展开后完整露出`() {
        // 场景：小窗收起时有 10 藏在屏幕外少挡内容，展开后离屏幕边 8；左右两侧一样（issue #176）
        assertEquals(1010f, frame(0f, collapsedInset = -10f).let { it.x + it.width }, 0f)
        assertEquals(992f, frame(1f, collapsedInset = -10f).let { it.x + it.width }, 0f)
        assertEquals(-10f, frame(0f, right = false, collapsedInset = -10f).x, 0f)
        assertEquals(8f, frame(1f, right = false, collapsedInset = -10f).x, 0f)
    }
}
