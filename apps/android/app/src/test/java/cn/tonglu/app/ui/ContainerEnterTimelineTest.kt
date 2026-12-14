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

    @Test fun 展开前三成快照与目标交接且容器不透明() {
        // 场景：容器转场时，展开前三成快照与目标交接且容器不透明（issue #043）
        val first = enter(0f)
        assertEquals(row, first.bounds)
        assertEquals(1f, first.snapshotAlpha, 0f)
        assertEquals(0f, first.contentAlpha, 0f)
        assertEquals(.5f, enter(.15f).snapshotAlpha, .0001f)
        assertEquals(0f, enter(.3f).snapshotAlpha, 0f)
        assertEquals(1f, enter(.3f).contentAlpha, 0f)
        assertEquals(.5f, enter(.15f).contentAlpha, .0001f)
        for (step in 0..1000) {
            val frame = enter(step / 1000f)
            assertEquals(1f, frame.containerAlpha, 0f)
            assertEquals(1f, frame.snapshotAlpha + frame.contentAlpha, .0001f)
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

    @Test fun 返回最后三成交还来源快照() {
        // 场景：容器转场时，返回最后三成交还来源快照（issue #043）
        val start = enter(1f)
        fun exit(time: Float) = containerExit(start, row, 30f, ContainerExitEasing.transform(time),
            time, reduced = false, hasSnapshot = true)
        assertEquals(.5f, exit(.85f).contentAlpha, .0001f)
        assertEquals(1f, exit(.7f).contentAlpha, 0f)
        assertEquals(0f, exit(.7f).snapshotAlpha, 0f)
        assertEquals(.5f, exit(.85f).snapshotAlpha, .0001f)
        for (step in 0 until 1000) {
            val frame = exit(step / 1000f)
            assertEquals(1f, frame.containerAlpha, 0f)
            assertEquals(1f, frame.snapshotAlpha + frame.contentAlpha, .0001f)
        }
        assertEquals(row, exit(1f).bounds)
        assertEquals(0f, exit(1f).containerAlpha, 0f)
    }

    @Test fun 中途返回沿用最后一帧继续交接() {
        // 场景：容器转场时，中途返回沿用最后一帧继续交接（issue #043）
        for (time in listOf(.1f, .35f, .7f)) {
            val start = enter(time)
            fun exit(at: Float) = containerExit(start, row, 30f, at, at, reduced = false, hasSnapshot = true)
            assertEquals(start, exit(0f))
            for (step in 0 until 100) {
                val frame = exit(step / 100f)
                assertEquals(1f, frame.snapshotAlpha + frame.contentAlpha, .0001f)
            }
        }
    }
}
