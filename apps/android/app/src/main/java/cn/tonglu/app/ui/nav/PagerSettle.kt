package cn.tonglu.app.ui.nav

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass.Initial
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// currentPage 已是最近页。速度按页码递增为正，过半后继续同向快滑不能多翻一页。
internal fun settleTarget(
    currentPage: Int, offsetFraction: Float, velocity: Float, minFlingVelocity: Float, pageCount: Int,
): Int = when {
    velocity >= minFlingVelocity && offsetFraction > 0f -> currentPage + 1
    velocity <= -minFlingVelocity && offsetFraction < 0f -> currentPage - 1
    else -> currentPage
}.coerceIn(0, pageCount - 1)

/** 内层横滑可能通过嵌套滚动改变外层偏移。只观察触点，给原生归位留下的偏移收尾。 */
@Composable
internal fun Modifier.settleOnRelease(pager: PagerState): Modifier {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) -1f else 1f
    return pointerInput(pager, direction) {
        coroutineScope {
            var settle: Job? = null
            val tracker = VelocityTracker()
            awaitEachGesture {
                var pointer = awaitFirstDown(requireUnconsumed = false, pass = Initial)
                settle?.cancel()
                tracker.resetTracking()
                tracker.addPointerInputChange(pointer)
                while (true) {
                    val changes = awaitPointerEvent(Initial).changes
                    pointer = changes.first { it.id == pointer.id }
                    tracker.addPointerInputChange(pointer)
                    if (pointer.pressed) continue
                    pointer = changes.firstOrNull { it.pressed } ?: break
                    tracker.resetTracking()
                    tracker.addPointerInputChange(pointer)
                }
                if (!pager.isScrollInProgress && pager.currentPageOffsetFraction == 0f) return@awaitEachGesture
                // 系统取消会发出已消费的抬手，按最近页归位。
                val velocity = if (pointer.isConsumed) 0f else tracker.calculateVelocity().x * direction
                val minimum = viewConfiguration.minimumFlingVelocity
                settle = launch {
                    // 先让 Pager 处理本次抬手，再等它自己的滚动结束（#088）。
                    withFrameNanos { }
                    snapshotFlow { pager.isScrollInProgress }.first { !it }
                    val offset = pager.currentPageOffsetFraction
                    if (offset != 0f) {
                        val target = settleTarget(pager.currentPage, offset, velocity, minimum, pager.pageCount)
                        pager.animateScrollToPage(target)
                    }
                }
            }
        }
    }
}
