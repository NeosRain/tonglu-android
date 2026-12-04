package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerEnterTimelineTest {
    private val full = Rect(0f, 0f, 1000f, 2000f)
    private val row = Rect(20f, 400f, 980f, 520f)

    private fun enter(time: Float, hasSnapshot: Boolean = true): ContainerFrame =
        containerEnter(row, full, 30f, 0f, containerEnterProgress(time), time,
            reduced = false, hasSnapshot = hasSnapshot)

    @Test fun `overlay timing matches the motion spec`() {
        assertEquals(320, OverlayMotion.CONTAINER_ENTER_MS)
        assertEquals(280, OverlayMotion.CONTAINER_EXIT_MS)
        assertEquals(240, OverlayMotion.ENTER_MS)
        assertEquals(200, OverlayMotion.EXIT_MS)
        assertEquals(120, OverlayMotion.FADE_MS)
        assertEquals(160, OverlayMotion.SETTLE_MS)
    }

    @Test fun `container enters without jumping ahead in the first fifth`() {
        assertTrue(containerEnterProgress(.2f) <= .55f)
    }

    @Test fun `container exits without jumping ahead in the first fifth`() {
        assertTrue(ContainerExitEasing.transform(.2f) <= .55f)
    }

    @Test fun `opening content swaps at 35 percent while the container stays opaque`() {
        val first = enter(0f)
        assertEquals(row, first.bounds)
        assertEquals(1f, first.snapshotAlpha, 0f)
        assertEquals(0f, first.contentAlpha, 0f)
        assertEquals(.5f, enter(.175f).snapshotAlpha, .0001f)
        assertEquals(0f, enter(.35f).snapshotAlpha, 0f)
        assertEquals(0f, enter(.35f).contentAlpha, 0f)
        assertEquals(.5f, enter(.675f).contentAlpha, .0001f)
        for (step in 0..1000) {
            val frame = enter(step / 1000f)
            assertEquals(1f, frame.containerAlpha, 0f)
            assertTrue(frame.snapshotAlpha == 0f || frame.contentAlpha == 0f)
        }
        assertEquals(full, enter(1f).bounds)
        assertEquals(1f, enter(1f).contentAlpha, 0f)
    }

    @Test fun `opening with only a position still shows an opaque container`() {
        val first = enter(0f, hasSnapshot = false)
        assertEquals(row, first.bounds)
        assertEquals(1f, first.containerAlpha, 0f)
        assertEquals(0f, first.snapshotAlpha, 0f)
    }

    @Test fun `closing reverses the content swap at 65 percent`() {
        val start = enter(1f)
        fun exit(time: Float) = containerExit(start, row, 30f, ContainerExitEasing.transform(time),
            time, reduced = false, hasSnapshot = true)
        assertEquals(.5f, exit(.325f).contentAlpha, .0001f)
        assertEquals(0f, exit(.65f).contentAlpha, 0f)
        assertEquals(0f, exit(.65f).snapshotAlpha, 0f)
        assertEquals(.5f, exit(.825f).snapshotAlpha, .0001f)
        for (step in 0 until 1000) {
            val frame = exit(step / 1000f)
            assertEquals(1f, frame.containerAlpha, 0f)
            assertTrue(frame.snapshotAlpha == 0f || frame.contentAlpha == 0f)
        }
        assertEquals(row, exit(1f).bounds)
        assertEquals(0f, exit(1f).containerAlpha, 0f)
    }

    @Test fun `closing during entry starts with the last visible content`() {
        for (time in listOf(.1f, .35f, .7f)) {
            val start = enter(time)
            fun exit(at: Float) = containerExit(start, row, 30f, at, at, reduced = false, hasSnapshot = true)
            assertEquals(start, exit(0f))
            for (step in 0..100) {
                val frame = exit(step / 100f)
                assertTrue(frame.snapshotAlpha == 0f || frame.contentAlpha == 0f)
            }
        }
    }
}
