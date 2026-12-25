package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OriginDialogTest {
    private val screenCenter = Offset(500f, 800f)

    @Test fun `marked element wins over the recent press and is consumed once`() {
        val tracker = LaunchOriginTracker { 10L }
        tracker.touch(Offset(20f, 30f), Offset.Zero)
        tracker.armFromScreen(Rect(50f, 50f, 90f, 90f))

        assertEquals(Offset(70f, 70f), tracker.takeDialogOrigin(screenCenter))
        assertEquals(screenCenter, tracker.takeDialogOrigin(screenCenter))
    }

    @Test fun `container source wins over the recent press`() {
        val tracker = LaunchOriginTracker { 10L }
        val source = Rect(60f, 70f, 140f, 130f)
        tracker.touch(Offset(20f, 30f), Offset.Zero)
        tracker.arm(ContainerOrigin(source, 12f, LaunchSource(12f, Color.White)))

        assertEquals(source.center, tracker.takeDialogOrigin(screenCenter))
    }

    @Test fun `裸触点不会成为弹窗来源`() {
        // 场景：用户最近按过屏幕但没有登记按钮来源时，弹窗按无来源处理并清掉触点（issue #177）
        var now = 0L
        val tracker = LaunchOriginTracker { now }
        val press = Offset(20f, 30f)
        tracker.touch(press, Offset.Zero)
        now = 900L
        assertEquals(screenCenter, tracker.takeDialogOrigin(screenCenter))
        assertNull(tracker.take(96f))

        tracker.touch(press, Offset.Zero)
        now += 901L
        assertEquals(screenCenter, tracker.takeDialogOrigin(screenCenter))
        assertNull(tracker.take(96f))
    }

    @Test fun `上一个弹窗里的按点不会成为下一个弹窗的来源`() {
        // 场景：在弹窗里按过按钮后关闭，再打开下一个弹窗时不能把弹窗内触点当来源（issue #177）
        val tracker = LaunchOriginTracker { 10L }
        val firstWindow = Offset(320f, 600f)
        val mainWindow = Offset(50f, 90f)
        tracker.touch(firstWindow + Offset(20f, 70f), mainWindow, inDialog = true)

        assertEquals(screenCenter, tracker.takeDialogOrigin(screenCenter))
        assertNull(tracker.take(96f))
    }

    @Test fun `an alert without a source starts at ninety percent of its measured size`() {
        val size = Size(500f, 300f)
        val start = centeredDialogFrame(progress = 0f, reducedMotion = false)

        assertEquals(Rect(25f, 15f, 475f, 285f), start.bounds(size))
        assertEquals(0f, start.alpha, 0f)
    }

    @Test fun `a centered alert settles at its measured size`() {
        val size = Size(360f, 215f)
        val end = centeredDialogFrame(progress = 1f, reducedMotion = false)

        assertEquals(Rect(Offset.Zero, size), end.bounds(size))
        assertEquals(1f, end.alpha, 0f)
    }

    @Test fun `reduced motion shows the measured size immediately`() {
        val size = Size(280f, 140f)
        val frame = centeredDialogFrame(progress = 0f, reducedMotion = true)

        assertEquals(Rect(Offset.Zero, size), frame.bounds(size))
        assertEquals(1f, frame.alpha, 0f)
    }

    @Test fun `close requests share one exit and callback follows the animation`() {
        val dismissal = OriginDialogDismissal()
        val completions = mutableListOf<() -> Unit>()
        var callbacks = 0
        dismissal.request({ callbacks++ }, { completions.add(it) })
        dismissal.request({ callbacks++ }, { completions.add(it) })

        assertEquals(0, callbacks)
        assertEquals(1, completions.size)
        completions.single().invoke()
        dismissal.finish()
        dismissal.request({ callbacks++ }, { completions.add(it) })
        assertEquals(1, completions.size)
        assertEquals(1, callbacks)
    }
}
