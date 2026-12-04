package cn.tonglu.app.ui.media

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class SelectedImage(val id: String, val uri: Uri)

internal fun <T> moveSelectedImage(images: List<T>, from: Int, to: Int): List<T> =
    if (from == to || from !in images.indices || to !in images.indices) images
    else images.toMutableList().apply { add(to, removeAt(from)) }

@Composable
internal fun SelectedImagePreview(
    images: List<SelectedImage>,
    initialId: String,
    files: DraftImageFiles,
    onClose: () -> Unit,
    onRemove: (String) -> Unit,
    onMove: ((Int, Int) -> Unit)? = null,
    reorderStartIndex: Int = 0,
    onEdited: (String, Uri) -> Unit,
) {
    if (images.isEmpty()) return
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<SelectedImage?>(null) }
    val pager = rememberPagerState(initialPage = images.indexOfFirst { it.id == initialId }.coerceAtLeast(0)) { images.size }
    val page = pager.currentPage.coerceAtMost(images.lastIndex)
    val current = images[page]
    val enabled = editing == null
    fun close() {
        OverlayDismissGuard.arm()
        onClose()
    }

    OverlayLayerHost(onClose = ::close, backEnabled = enabled, dialog = true) { requestClose ->
        EditorSurface {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                IconButton(onClick = requestClose, enabled = enabled, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回选图")
                }
                Text("${page + 1}/${images.size}")
                TextButton(onClick = requestClose, enabled = enabled, modifier = Modifier.align(Alignment.CenterEnd)) {
                    Text("完成", color = editorAccentInk())
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                key = { images[it].id }, userScrollEnabled = enabled) { index ->
                PreviewImage(images[index], index + 1)
            }
            ImagePreviewThumbnails(images, page, enabled, onMove, reorderStartIndex) { index ->
                scope.launch { pager.animateScrollToPage(index) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { editing = current }, enabled = enabled && !pager.isScrollInProgress) {
                    Text("编辑", color = Color.White)
                }
                TextButton(onClick = {
                    if (images.size == 1) close()
                    onRemove(current.id)
                }, enabled = enabled && !pager.isScrollInProgress) { Text("删除", color = Color(0xFFFF9292)) }
            }
        }
    }
    editing?.let { image ->
        InAppImageEditor(image.uri, files, onClose = { editing = null }) { uri -> onEdited(image.id, uri) }
    }
}

private data class ThumbnailDrag(val id: String, val x: Float)

@Composable
private fun ImagePreviewThumbnails(
    images: List<SelectedImage>,
    selected: Int,
    enabled: Boolean,
    onMove: ((Int, Int) -> Unit)?,
    reorderStartIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = selected)
    val currentImages by rememberUpdatedState(images)
    val move by rememberUpdatedState(onMove)
    val reorderEnabled = enabled && onMove != null && images.size - reorderStartIndex > 1
    var drag by remember { mutableStateOf<ThumbnailDrag?>(null) }
    val shape = RoundedCornerShape(6.dp)
    val thumb = 56.dp
    LaunchedEffect(selected, images.size) {
        if (list.layoutInfo.visibleItemsInfo.none { it.index == selected }) list.scrollToItem(selected)
    }
    LaunchedEffect(drag?.id) {
        while (true) {
            val position = drag?.x ?: break
            val end = list.layoutInfo.viewportSize.width
            val edge = list.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: break
            val scroll = when {
                position < edge -> -8f
                position > end - edge -> 8f
                else -> 0f
            }
            if (scroll != 0f) list.scrollBy(scroll)
            withFrameNanos {}
        }
    }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        LazyRow(state = list, userScrollEnabled = drag == null,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().pointerInput(reorderEnabled, reorderStartIndex) {
                if (!reorderEnabled) return@pointerInput
                // LazyRow item offsets start inside its content padding.
                val padding = 12.dp.toPx()
                detectDragGesturesAfterLongPress(
                    onDragStart = { point ->
                        val x = point.x - padding
                        val item = list.layoutInfo.visibleItemsInfo.firstOrNull {
                            it.index >= reorderStartIndex && x >= it.offset && x < it.offset + it.size
                        }
                        val image = item?.let { currentImages.getOrNull(it.index) }
                        if (image != null) drag = ThumbnailDrag(image.id, point.x)
                    },
                    onDrag = { change, amount ->
                        drag?.let {
                            change.consume()
                            drag = it.copy(x = it.x + amount.x)
                        }
                    },
                    onDragEnd = {
                        drag?.let { active ->
                            val from = currentImages.indexOfFirst { it.id == active.id }
                            val to = list.layoutInfo.visibleItemsInfo.asSequence().filter { it.index >= reorderStartIndex }
                                .minByOrNull { abs(it.offset + it.size / 2f + padding - active.x) }?.index
                            if (from >= 0 && to != null && from != to) move?.invoke(from, to)
                        }
                        drag = null
                    },
                    onDragCancel = { drag = null },
                )
            },
        ) {
            itemsIndexed(images, key = { _, image -> image.id }) { index, image ->
                val outline = if (index == selected) Modifier.border(2.dp, editorAccentInk(), shape) else Modifier
                AsyncImage(model = image.uri, contentDescription = "预览第 ${index + 1} 张图片", contentScale = ContentScale.Crop,
                    modifier = Modifier.size(thumb).alpha(if (drag?.id == image.id) .35f else 1f)
                        .clip(shape).then(outline).clickable(enabled = enabled, onClick = { onSelect(index) }))
            }
        }
        val active = drag
        val dragged = images.firstOrNull { it.id == active?.id }
        if (active != null && dragged != null) AsyncImage(model = dragged.uri, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier
                .absoluteOffset { IntOffset((active.x - thumb.toPx() / 2f).roundToInt(), 4.dp.roundToPx()) }
                .size(thumb).clip(shape).border(2.dp, editorAccentInk(), shape))
    }
}

@Composable
private fun PreviewImage(image: SelectedImage, number: Int) {
    var failed by remember(image.uri) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (failed) Text("图片无法读取", color = Color.White)
        else AsyncImage(
            model = image.uri, contentDescription = "第 ${number} 张图片", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            onError = {
                failed = true
                Log.w("ImageEditor", "预览图片读取失败（${it.result.throwable.javaClass.simpleName}）")
            },
        )
    }
}
