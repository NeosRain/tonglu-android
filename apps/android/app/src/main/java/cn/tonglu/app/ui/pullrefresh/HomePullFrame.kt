package cn.tonglu.app.ui.pullrefresh

internal data class HomePullFrame(
    val pullPx: Float,
    val paperPx: Float,
    val contentTopPx: Float,
    val quoteTopPx: Float,
    val quoteAlpha: Float,
    val previewAlpha: Float,
    val radiusDp: Float,
)

internal fun homePullFrame(offsetPx: Float, triggerPx: Float, floorPx: Float, quoteHeightPx: Float): HomePullFrame {
    val sink = floorSink(offsetPx, triggerPx, floorPx)
    // 刷新线以后，新增位移全部交给整张首页。
    val content = offsetPx.coerceIn(0f, triggerPx)
    val alpha = content / triggerPx
    return HomePullFrame(offsetPx, sink.translationPx, content, content - quoteHeightPx, alpha, sink.alpha, sink.radiusDp)
}
