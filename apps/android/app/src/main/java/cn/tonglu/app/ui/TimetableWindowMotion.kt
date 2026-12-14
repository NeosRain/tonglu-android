package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred

internal class TimetableWindowMotion {
    private val firstDraw = CompletableDeferred<Unit>()
    var lastFrame: TimetableFrame? = null

    fun onDrawn() {
        firstDraw.complete(Unit)
    }

    suspend fun enter(animate: suspend (Int) -> Unit) {
        firstDraw.await()
        animate(OverlayMotion.CONTAINER_ENTER_MS)
    }
}

private fun Rect.visibleIn(screen: Size) = !isEmpty && overlaps(Rect(Offset.Zero, screen))

internal data class TimetableFrame(
    val bounds: Rect,
    val corner: Dp,
    val alpha: Float,
    val scrim: Float,
    val screen: Size,
) {
    fun returnTo(target: Rect, progress: Float): TimetableFrame {
        val remaining = 1f - progress
        if (!target.visibleIn(screen)) {
            return copy(alpha = alpha * remaining, scrim = scrim * remaining)
        }
        return copy(
            bounds = interpolateBounds(bounds, target, progress),
            corner = corner * remaining + 24.dp * progress,
            alpha = alpha * targetAlpha(remaining),
            scrim = scrim * remaining,
        )
    }
}

internal fun timetableFrame(
    progress: Float, origin: Rect, screen: Size, back: Float = 0f, fromLeft: Boolean = true,
): TimetableFrame {
    val full = Rect(Offset.Zero, screen)
    val visible = origin.visibleIn(screen)
    val base = if (visible) interpolateBounds(origin, full, progress) else full
    val shrink = 1f - OverlayMotion.MAX_SHRINK * back
    val shift = back * screen.width * OverlayMotion.MAX_SHIFT_RATIO * if (fromLeft) 1f else -1f
    val bounds = Rect(base.topLeft + Offset(shift, 0f), base.size * shrink)
    val corner = if (visible) 24.dp * (1f - progress) else 0.dp
    // 可见来源与全屏课表在前三成交接；没有可见来源时原地淡入淡出。
    val alpha = if (visible) targetAlpha(progress) else progress
    return TimetableFrame(bounds, corner, alpha, progress, screen)
}
