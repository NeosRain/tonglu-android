package cn.tonglu.app.ui.home

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.mimeTypes
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private fun DragAndDropEvent.widgetTransfer(session: Any): HomeWidgetTransfer? =
    (toAndroidDragEvent().localState as? HomeWidgetTransfer)?.takeIf { it.session === session }

private data class WidgetInsertion(val before: String?, val y: Float)

private fun LazyListLayoutInfo.insertionAt(y: Float, keys: List<String>): WidgetInsertion? {
    val candidates = visibleItemsInfo.filter {
        it.key == HomeTimetableKey || it.key == AddHomeWidgetKey || HomeWidgetId.fromKey(it.key) != null
    }
    val localY = y - beforeContentPadding
    val before = candidates.firstOrNull { localY < it.offset + it.size / 2f }
    if (before != null) {
        return WidgetInsertion((before.key as String).takeUnless { it == AddHomeWidgetKey },
            (before.offset + beforeContentPadding).toFloat())
    }
    val last = candidates.lastOrNull() ?: return null
    // The next row can be just beyond the viewport, even when its key is missing from layout info.
    val next = if (last.key == AddHomeWidgetKey) null else keys.getOrNull(keys.indexOf(last.key as String) + 1)
    return WidgetInsertion(
        next, (last.offset + last.size + beforeContentPadding).toFloat(),
    )
}

@Composable
internal fun homeWidgetDropModifier(
    state: LazyListState,
    session: Any,
    keys: List<String>,
    dragged: HomeWidgetId?,
    topInset: Dp,
    bottomInset: Dp,
    motion: Boolean,
    color: Color,
    enabled: Boolean,
    onDrag: (Boolean) -> Unit,
    onInsert: (HomeWidgetId, String?) -> Unit,
): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var hover by remember { mutableStateOf<Offset?>(null) }
    var accepted by remember { mutableStateOf<HomeWidgetId?>(null) }
    val ripple = remember { WidgetRipple() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragChanged by rememberUpdatedState(onDrag)
    val insert by rememberUpdatedState(onInsert)
    val currentKeys by rememberUpdatedState(keys)
    val animations by rememberUpdatedState(motion)
    val density = LocalDensity.current
    val top = with(density) { topInset.toPx() }
    val bottom = with(density) { bottomInset.toPx() }
    val edge = with(density) { 44.dp.toPx() }

    fun localPoint(event: DragAndDropEvent): Offset? {
        val target = coordinates?.takeIf { it.isAttached } ?: return null
        val android = event.toAndroidDragEvent()
        return target.localPositionOf(target.findRootCoordinates(), Offset(android.x, android.y))
    }

    fun insertion(point: Offset): WidgetInsertion? {
        val info = state.layoutInfo
        if (point.y !in top..(info.viewportSize.height - bottom)) return null
        return info.insertionAt(point.y, currentKeys)
    }

    val target = remember(state, session, top, bottom) {
        object : DragAndDropTarget {
            override fun onStarted(event: DragAndDropEvent) {
                accepted = event.widgetTransfer(session)?.id
                if (accepted != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    dragChanged(true)
                }
            }

            override fun onEntered(event: DragAndDropEvent) { hover = localPoint(event) }
            override fun onMoved(event: DragAndDropEvent) { hover = localPoint(event) }
            override fun onExited(event: DragAndDropEvent) { hover = null }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                val id = accepted ?: return false
                val point = localPoint(event) ?: return false
                val slot = insertion(point) ?: return false
                insert(id, slot.before)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (animations) scope.launch { ripple.play(point) }
                return true
            }

            override fun onEnded(event: DragAndDropEvent) {
                hover = null
                accepted = null
                dragChanged(false)
            }
        }
    }
    LaunchedEffect(state, top, bottom, edge) {
        snapshotFlow {
            val y = hover?.y
            val usableHeight = state.layoutInfo.viewportSize.height - bottom
            when {
                y == null || y < top || y > usableHeight -> 0f
                y < top + edge -> -(top + edge - y) / edge
                y > usableHeight - edge -> (y - (usableHeight - edge)) / edge
                else -> 0f
            }
        }.collectLatest { scroll ->
            if (scroll == 0f) return@collectLatest
            val perFrame = with(density) { 14.dp.toPx() } * scroll
            while (true) {
                withFrameNanos {}
                if (state.scrollBy(perFrame) == 0f) break
            }
        }
    }
    return Modifier
        .onGloballyPositioned { coordinates = it }
        .dragAndDropTarget(
            shouldStartDragAndDrop = { enabled && HomeWidgetDragMime in it.mimeTypes() && it.widgetTransfer(session) != null },
            target = target,
        )
        .drawWithContent {
            val info = state.layoutInfo
            val margin = 12.dp.toPx()
            val width = size.width - margin * 2
            val reorderSlot = info.visibleItemsInfo.firstOrNull { it.key == dragged?.key }
            if (reorderSlot != null) {
                widgetOutline(color, Offset(margin, (reorderSlot.offset + info.beforeContentPadding).toFloat()),
                    Size(width, reorderSlot.size.toFloat()))
            }
            drawContent()
            val slot = hover?.let(::insertion)
            if (slot != null) {
                val height = 12.dp.toPx()
                val ySlot = (slot.y - height / 2f).coerceIn(top, maxOf(top, size.height - bottom - height))
                widgetOutline(color, Offset(margin, ySlot), Size(width, height))
            }
            if (motion) ripple.draw(this, color)
        }
}
