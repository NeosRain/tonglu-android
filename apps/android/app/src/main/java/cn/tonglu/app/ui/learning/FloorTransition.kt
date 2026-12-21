package cn.tonglu.app.ui.learning

internal data class FloorTransition(val paperPx: Float, val floorPx: Float, val floorAlpha: Float)

internal fun floorEnter(pulled: Boolean, releasePx: Float, heightPx: Float, progress: Float): FloorTransition =
    if (pulled) {
        FloorTransition(releasePx + (heightPx - releasePx) * progress, 0f, 1f)
    } else {
        FloorTransition(0f, heightPx * (progress - 1f), 1f)
    }

// shiftPx 已由 FloorExit 按半速换算。松手从这一帧续播，不再扣一次手指距离。
internal fun floorReturn(heightPx: Float, shiftPx: Float, progress: Float): FloorTransition =
    FloorTransition((heightPx - shiftPx).coerceAtLeast(0f) * (1f - progress), 0f, 1f)

// 进场时钟从中途反向回到 0，退场终点是首页原位，不是越线松手点。
internal fun floorReverse(releasePx: Float, heightPx: Float, interruptedAt: Float, progress: Float): FloorTransition {
    val start = floorEnter(true, releasePx, heightPx, interruptedAt)
    return floorReturn(start.paperPx, 0f, 1f - progress / interruptedAt)
}
