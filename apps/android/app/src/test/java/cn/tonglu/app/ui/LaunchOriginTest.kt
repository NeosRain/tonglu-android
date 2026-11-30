package cn.tonglu.app.ui

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.CoroutineContext

class LaunchOriginTest {
    private val screen = Size(1000f, 2000f)
    private val full = Rect(0f, 0f, 1000f, 2000f)
    private val row = Rect(20f, 400f, 980f, 520f)

    /** 层内点 (x, y) 经变换后在屏幕上的位置（transformOrigin = 左上角）。 */
    private fun OriginFrame.map(x: Float, y: Float) = (translationX + x * scale) to (translationY + y * scale)

    @Test fun `detail scales by width even for a narrow tall container`() {
        val from = Rect(600f, 300f, 800f, 700f)
        val f = fitOriginFrame(from, screen, 40f)
        val (l, t) = f.map(f.clip.left, f.clip.top)
        val (r, b) = f.map(f.clip.right, f.clip.bottom)
        assertEquals(600f, l, .5f); assertEquals(300f, t, .5f)
        assertEquals(800f, r, .5f); assertEquals(700f, b, .5f)
        assertEquals(.2f, f.scale, .01f)
        assertEquals(40f, f.radius * f.scale, .01f)
    }

    @Test fun `end frame is the untouched full layer`() {
        val f = fitOriginFrame(full, screen, 0f)
        assertEquals(1f, f.scale, 0f)
        assertEquals(0f, f.translationX, 0f); assertEquals(0f, f.translationY, 0f)
        assertEquals(Rect(0f, 0f, 1000f, 2000f), f.clip)
        assertEquals(0f, f.radius, 0f)
    }

    @Test fun `container interpolates its visible bounds and corner`() {
        val frame = containerEnter(row, full, 30f, 0f, geometry = .5f, time = .5f, reduced = false)
        val transform = fitOriginFrame(frame.bounds, screen, frame.radius)
        val (left, top) = transform.map(transform.clip.left, transform.clip.top)
        val (right, bottom) = transform.map(transform.clip.right, transform.clip.bottom)
        assertEquals(10f, left, .01f)
        assertEquals(200f, top, .01f)
        assertEquals(990f, right, .01f)
        assertEquals(1260f, bottom, .01f)
        assertEquals(15f, transform.radius * transform.scale, .01f)
    }

    @Test fun `close moves every edge and corner toward the source while the scrim fades`() {
        val start = ContainerFrame(full, 0f)
        var previous = start
        for (index in 1..100) {
            val time = index / 100f
            val next = containerExit(start, row, 30f, EmphasizedAccelerate.transform(time), time,
                reduced = false, hasSnapshot = true)
            assertTrue(next.bounds.left >= previous.bounds.left)
            assertTrue(next.bounds.top >= previous.bounds.top)
            assertTrue(next.bounds.right <= previous.bounds.right)
            assertTrue(next.bounds.bottom <= previous.bounds.bottom)
            assertTrue(next.radius >= previous.radius)
            assertTrue(next.scrim <= previous.scrim)
            previous = next
        }
        assertEquals(row, previous.bounds)
        assertEquals(30f, previous.radius, 0f)
        assertEquals(0f, previous.scrim, 0f)
    }

    @Test fun `all four edges share the same eased deviation from a linear return`() {
        val start = Rect(120f, 80f, 920f, 1840f)
        val target = Rect(30f, 640f, 975f, 760f)
        fun Rect.edges() = listOf(left, top, right, bottom)
        val startEdges = start.edges()
        val targetEdges = target.edges()
        val remaining = FloatArray(4) { 1f }
        for (index in 0..100) {
            val time = index / 100f
            val progress = EmphasizedAccelerate.transform(time)
            val linear = interpolateBounds(start, target, time).edges()
            val frame = containerExit(ContainerFrame(start, 0f), target, 0f, progress, time, reduced = false)
            frame.bounds.edges().forEachIndexed { edge, value ->
                val travel = targetEdges[edge] - startEdges[edge]
                val distanceLeft = (targetEdges[edge] - value) / travel
                assertEquals(progress - time, (value - linear[edge]) / travel, .00001f)
                assertTrue(distanceLeft in 0f..remaining[edge])
                remaining[edge] = distanceLeft
            }
        }
    }

    @Test fun `the visible snapshot center stays at the container center when scaled by width`() {
        val button = Rect(760f, 120f, 940f, 168f)
        val clippedRecording = Offset(740f, 110f)
        for (source in listOf(row, button)) {
            val recordingPosition = if (source == row) row.topLeft else clippedRecording
            for (progress in listOf(0f, .25f, .6f, .9f, 1f)) {
                val container = interpolateBounds(full, source, progress)
                val placement = fitOriginSnapshot(source, recordingPosition, container)
                val center = placement.position + (source.center - recordingPosition) * placement.scale
                assertEquals(container.width, source.width * placement.scale, .01f)
                assertEquals(container.center.x, center.x, .01f)
                assertEquals(container.center.y, center.y, .01f)
            }
        }
    }

    @Test fun `container fill stays opaque while taking on the source color in the second half`() {
        val page = Color.White.copy(alpha = .45f)
        val source = Color.Blue.copy(alpha = .6f)
        val start = ContainerFrame(full, 0f)
        fun fill(time: Float): Color {
            val frame = containerExit(start, row, 0f, time, time, reduced = false, hasSnapshot = true)
            return originFillColor(page, source, frame.surfaceBlend)
        }
        assertEquals(Color.White, fill(.5f))
        val middle = fill(.75f)
        val end = fill(1f)
        assertEquals(1f, middle.alpha, 0f)
        assertEquals(source.compositeOver(Color.White), end)
        assertTrue(middle.red in end.red..Color.White.red)
    }

    @Test fun `snapshot replaces the detail then the source takes over at the endpoint`() {
        val start = ContainerFrame(full, 0f)
        val overlapping = containerExit(start, row, 30f, .2f, .34f, reduced = false, hasSnapshot = true)
        assertTrue(overlapping.detailAlpha > 0f && overlapping.snapshotAlpha > 0f)
        val last = containerExit(start, row, 30f, .99f, .999f, reduced = false, hasSnapshot = true)
        assertEquals(0f, last.detailAlpha, 0f)
        assertTrue(last.snapshotAlpha > .99f)
        assertEquals(1f, last.containerAlpha, 0f)
        assertEquals(0f, originSourceOpacity(false, true, true, .999f), 0f)
        val endpoint = containerExit(start, row, 30f, 1f, 1f, reduced = false, hasSnapshot = true)
        assertEquals(row, endpoint.bounds)
        assertEquals(0f, endpoint.containerAlpha, 0f)
        assertEquals(1f, originSourceOpacity(false, true, true, 1f), 0f)
    }

    @Test fun `missing return target fades and shrinks in place`() {
        val middle = containerExit(ContainerFrame(full, 0f), null, 0f, geometry = .5f, time = .5f, reduced = false)
        assertEquals(.5f, middle.containerAlpha, 0f)
        assertEquals(1f, middle.detailAlpha, 0f)
        assertEquals(0f, middle.snapshotAlpha, 0f)
        assertEquals(1f, originSourceOpacity(false, true, false, .5f), 0f)
        val end = containerExit(ContainerFrame(full, 0f), null, 0f, geometry = 1f, time = 1f, reduced = false)
        assertEquals(full.center, end.bounds.center)
        assertEquals(960f, end.bounds.width, .01f)
        assertEquals(0f, end.containerAlpha, .01f)
    }

    @Test fun `reduced motion only changes opacity`() {
        val start = containerEnter(row, full, 30f, 0f, geometry = .6f, time = .25f, reduced = true)
        val end = containerExit(ContainerFrame(full, 0f), row, 30f, geometry = .6f, time = .75f, reduced = true)
        assertEquals(full, start.bounds)
        assertEquals(full, end.bounds)
        assertEquals(0f, start.radius, .01f)
        assertEquals(.25f, start.containerAlpha, .01f)
        assertEquals(.25f, end.containerAlpha, .01f)
        assertEquals(1f, originSourceOpacity(true, true, true, .75f), 0f)
    }

    @Test fun `predictive commit starts at the preview and ends at the current row`() {
        val movedRow = row.translate(0f, 120f)
        val preview = containerBackFrame(ContainerFrame(full, 0f), .75f, fromLeft = false, corner = 48f,
            target = movedRow, targetCorner = 30f)
        assertEquals(preview, containerExit(preview, movedRow, 30f, geometry = 0f, time = 0f, reduced = false))
        val end = containerExit(preview, movedRow, 30f, geometry = 1f, time = 1f, reduced = false)
        assertEquals(movedRow, end.bounds)
        assertEquals(30f, end.radius, .01f)
    }

    @Test fun `released gesture continues at the measured velocity along the source path`() {
        val gesture = EdgeBackState()
        gesture.drag(.4f, BackEventCompat.EDGE_LEFT, 100L)
        gesture.drag(.5f, BackEventCompat.EDGE_LEFT, 120L)
        gesture.markCommitted(120L)
        val start = ContainerFrame(full, 0f)
        val preview = containerBackFrame(start, gesture.raw, true, 48f, row, 30f)
        val remaining = 1f - ORIGIN_PREVIEW_FRACTION * gesture.raw
        val velocity = gesture.releaseVelocity * ORIGIN_PREVIEW_FRACTION / remaining
        val duration = releaseDurationMillis(remaining, velocity)
        val time = 1f / duration
        val next = containerExit(preview, row, 30f, releaseProgress(time, velocity * duration / 1000f),
            time, reduced = false)
        val expectedTopDelta = row.top * ORIGIN_PREVIEW_FRACTION * gesture.releaseVelocity / 1000f
        assertEquals(expectedTopDelta, next.bounds.top - preview.bounds.top, .02f)
    }

    @Test fun `fast release still reaches the endpoint monotonically`() {
        val duration = releaseDurationMillis(.9f, 20f)
        val slope = 20f * duration / 1000f
        assertTrue(duration < OverlayMotion.CONTAINER_EXIT_MS)
        val samples = (0..100).map { releaseProgress(it / 100f, slope) }
        assertEquals(0f, samples.first(), 0f)
        assertEquals(1f, samples.last(), 0f)
        assertTrue(samples.zipWithNext().all { (first, second) -> second >= first })
    }

    @Test fun `nested overlay returns to the original dialog press after another touch and back commit`() {
        val tracker = LaunchOriginTracker { 0L }
        val dialogTopLeft = Offset(175f, 950f)
        val press = dialogTopLeft + Offset(257f, 259f)
        tracker.touch(press, Offset(26f, 48f), inDialog = true)
        val scope = CoroutineScope(object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) = Unit
        })
        try {
            val motion = OverlayMotionState(true, {}, true, scope)
            motion.captureOrigin(tracker, touchSize = 96f, useContainer = false, explicit = null, takePending = true)

            tracker.touch(Offset(755f, 1360f), Offset.Zero, inDialog = true)
            motion.edge.drag(.5f, androidx.activity.BackEventCompat.EDGE_LEFT)
            motion.edge.onCommit = motion::requestClose
            motion.edge.end(commit = true)

            assertTrue(motion.container)
            assertEquals(Rect(384f, 1161f, 480f, 1257f), motion.exitBounds)
        } finally {
            scope.cancel()
        }
    }

    @Test fun `commit keeps the last drawn preview in screen coordinates if the window moves`() {
        val queued = ArrayDeque<Runnable>()
        val scope = CoroutineScope(object : CoroutineDispatcher() {
            override fun dispatch(context: CoroutineContext, block: Runnable) { queued.addLast(block) }
        })
        try {
            val motion = OverlayMotionState(true, {}, true, scope).apply {
                container = true
                containerOrigin = ContainerOrigin(row, 30f, LaunchSource(30f, Color.White))
            }
            val displayed = containerBackFrame(ContainerFrame(full, 0f), .5f, fromLeft = true, corner = 48f)
            val before = Offset(20f, 40f)
            val after = Offset(40f, 80f)
            motion.recordRenderedContainer(displayed, before)
            motion.edge.drag(.85f, androidx.activity.BackEventCompat.EDGE_LEFT)
            motion.requestClose()
            val firstExitFrame = motion.containerFrame(Size(900f, 1600f), after, 0f, 48f)
            assertEquals(displayed.bounds.translate(before - after), firstExitFrame.bounds)
            assertEquals(displayed.radius, firstExitFrame.radius, .01f)
            assertEquals(displayed.detailAlpha, firstExitFrame.detailAlpha, .01f)
        } finally {
            scope.cancel()
        }
    }

    @Test fun `cancel sends the current progress and signed velocity to the spring`() {
        var start = 0f
        var speed = 0f
        val gesture = EdgeBackState { progress, velocity ->
            start = progress
            speed = velocity
        }
        gesture.drag(.5f, BackEventCompat.EDGE_LEFT, 100L)
        gesture.drag(.4f, BackEventCompat.EDGE_LEFT, 120L)
        gesture.cancel(125L)
        assertEquals(.4f, start, 0f)
        assertEquals(-5f, speed, .001f)
    }
}
