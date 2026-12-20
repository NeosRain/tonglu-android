package cn.tonglu.app.ui.pullrefresh

internal enum class PullSource { Finger, Inertia }
internal enum class PullRelease { None, Refresh, Floor }

internal data class FloorSink(val translationPx: Float, val radiusDp: Float, val alpha: Float)

internal fun floorSink(offsetPx: Float, triggerPx: Float, floorPx: Float): FloorSink {
    val extra = (offsetPx - triggerPx).coerceAtLeast(0f)
    val progress = (extra / (floorPx - triggerPx)).coerceAtMost(1f)
    // 状态机已将手指距离减半，二楼线处露出约 312dp，越线后仍跟手。
    return FloorSink(extra * 3f, 24f * progress, progress)
}

internal class PullRefreshMachine<Quote>(
    private val triggerPx: Float,
    private val heightPx: Float,
    initialQuote: Quote? = null,
    private val floorTriggerPx: Float? = null,
    private val enabled: Boolean = true,
) {
    data class State<Quote>(
        val offsetPx: Float,
        val dragging: Boolean,
        val spinning: Boolean,
        val deadlineMillis: Long?,
        val quote: Quote?,
        val reading: Boolean,
    )

    private enum class Gesture { Idle, Pulling, Pushing, Cancelled }

    private var gesture = Gesture.Idle
    private var crossedFloor = false
    private var offsetPx = 0f
        set(value) {
            field = value
            // 手势收回、阅读结束和超时都在下拉区收起后换句。
            if (value == 0f) {
                pendingQuote?.let { quote = it }
                pendingQuote = null
            }
        }
    private var deadlineMillis: Long? = null
    private var quote = initialQuote
    private var pendingQuote: Quote? = null
    private var reading = false

    val state: State<Quote>
        get() = State(
            offsetPx, gesture == Gesture.Pulling || gesture == Gesture.Pushing,
            deadlineMillis != null && offsetPx > 0f, deadlineMillis, quote, reading,
        )

    // 正位移是列表滚到顶部后剩下的拖动。负位移先交给下拉区消耗。
    fun drag(deltaPx: Float, source: PullSource): Float {
        if (!enabled || source != PullSource.Finger || gesture == Gesture.Cancelled || deltaPx == 0f) return 0f
        val previous = offsetPx
        val movement = if (deltaPx > 0f) deltaPx * 0.5f else deltaPx
        val limit = if (floorTriggerPx != null && deadlineMillis == null) floorTriggerPx * 1.3f else heightPx
        offsetPx = (previous + movement).coerceIn(0f, limit)
        if (floorTriggerPx != null && offsetPx >= floorTriggerPx) crossedFloor = true
        if (offsetPx != previous) {
            reading = false
            gesture = if (deltaPx > 0f) Gesture.Pulling else Gesture.Pushing
        }
        return offsetPx - previous
    }

    /** 返回 true 时同时发起页面刷新与一言请求。 */
    fun release(nowMillis: Long): Boolean = releaseAction(nowMillis) == PullRelease.Refresh

    fun releaseAction(nowMillis: Long): PullRelease {
        if (!enabled) return PullRelease.None
        val returnedFromFloor = crossedFloor
        crossedFloor = false
        if (gesture == Gesture.Idle || gesture == Gesture.Cancelled) {
            gesture = Gesture.Idle
            return PullRelease.None
        }
        val pulling = gesture == Gesture.Pulling
        gesture = Gesture.Idle
        if (deadlineMillis != null) {
            offsetPx = if (pulling) heightPx else 0f
            return PullRelease.None
        }
        if (floorTriggerPx != null && offsetPx >= floorTriggerPx) {
            offsetPx = 0f
            return PullRelease.Floor
        }
        if ((!pulling && !returnedFromFloor) || offsetPx < triggerPx) {
            offsetPx = 0f
            return PullRelease.None
        }
        offsetPx = heightPx
        deadlineMillis = nowMillis + 10_000L
        return PullRelease.Refresh
    }

    fun cancelGesture() {
        if (state.dragging) offsetPx = 0f
        crossedFloor = false
        gesture = Gesture.Cancelled
    }

    fun pageFinished() {
        deadlineMillis = null
        reading = offsetPx > 0f && gesture == Gesture.Idle
    }

    fun readingFinished() {
        if (!reading) return
        reading = false
        offsetPx = 0f
    }

    fun timeout(nowMillis: Long): String? {
        val deadline = deadlineMillis ?: return null
        if (nowMillis < deadline) return null
        deadlineMillis = null
        if (!state.dragging) offsetPx = 0f
        return "网络不太好，稍后再下拉试试"
    }

    fun quoteArrived(quote: Quote?) {
        if (quote == null) return
        if (offsetPx > 0f && this.quote != null) pendingQuote = quote
        else this.quote = quote
    }
}

internal fun quoteReadingMillis(text: String): Long = (text.trim().length * 80L).coerceIn(1_500L, 2_500L)
