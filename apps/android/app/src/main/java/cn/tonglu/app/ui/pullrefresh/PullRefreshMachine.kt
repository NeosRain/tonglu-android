package cn.tonglu.app.ui.pullrefresh

internal enum class PullSource { Finger, Inertia }

internal class PullRefreshMachine<Quote>(
    private val triggerPx: Float,
    private val heightPx: Float,
    initialQuote: Quote? = null,
) {
    data class State<Quote>(
        val offsetPx: Float,
        val dragging: Boolean,
        val spinning: Boolean,
        val deadlineMillis: Long?,
        val quote: Quote?,
    )

    private enum class Gesture { Idle, Pulling, Pushing, Cancelled }

    private var gesture = Gesture.Idle
    private var offsetPx = 0f
    private var deadlineMillis: Long? = null
    private var quote = initialQuote

    val state: State<Quote>
        get() = State(
            offsetPx, gesture == Gesture.Pulling || gesture == Gesture.Pushing,
            deadlineMillis != null && offsetPx > 0f, deadlineMillis, quote,
        )

    // 正位移是列表滚到顶部后剩下的拖动。负位移先交给下拉区消耗。
    fun drag(deltaPx: Float, source: PullSource): Float {
        if (source != PullSource.Finger || gesture == Gesture.Cancelled || deltaPx == 0f) return 0f
        val previous = offsetPx
        val movement = if (deltaPx > 0f) deltaPx * 0.5f else deltaPx
        offsetPx = (previous + movement).coerceIn(0f, heightPx)
        if (offsetPx != previous) gesture = if (deltaPx > 0f) Gesture.Pulling else Gesture.Pushing
        return offsetPx - previous
    }

    /** 返回 true 时同时发起页面刷新与一言请求。 */
    fun release(nowMillis: Long): Boolean {
        if (gesture == Gesture.Idle || gesture == Gesture.Cancelled) {
            gesture = Gesture.Idle
            return false
        }
        val pulling = gesture == Gesture.Pulling
        gesture = Gesture.Idle
        if (deadlineMillis != null) {
            offsetPx = if (pulling) heightPx else 0f
            return false
        }
        if (offsetPx < triggerPx) {
            offsetPx = 0f
            return false
        }
        offsetPx = heightPx
        deadlineMillis = nowMillis + 10_000L
        return true
    }

    fun cancelGesture() {
        if (state.dragging) offsetPx = 0f
        gesture = Gesture.Cancelled
    }

    fun pageFinished() {
        deadlineMillis = null
        offsetPx = 0f
        if (gesture != Gesture.Idle) gesture = Gesture.Cancelled
    }

    fun timeout(nowMillis: Long): String? {
        val deadline = deadlineMillis ?: return null
        if (nowMillis < deadline) return null
        pageFinished()
        return "网络不太好，稍后再下拉试试"
    }

    fun quoteArrived(quote: Quote?) {
        if (quote != null) this.quote = quote
    }
}
