package cn.tonglu.app.ui.media

import cn.tonglu.app.data.storage.ImageEditCache

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.OverlayDismissGuard
import androidx.compose.ui.platform.LocalContext
import cn.tonglu.app.data.decodeAvatar
import cn.tonglu.app.ui.components.BackButton
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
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
    ImagePreviewEditor(
        images = images, initialId = initialId, selectedIds = images.map(SelectedImage::id),
        onClose = onClose,
        onToggle = { id ->
            if (images.size == 1) {
                OverlayDismissGuard.arm()
                onClose()
            }
            onRemove(id)
            null
        },
        onMove = onMove, reorderStartIndex = reorderStartIndex, showThumbnails = true,
        onCommit = { rendered, failed ->
            buildSet {
                addAll(failed)
                rendered.forEach { (id, file) ->
                    try {
                        onEdited(id, files.keepEdit(file))
                    } catch (failure: IOException) {
                        Log.w("ImageEditor", "已编辑图片保存失败（${failure.javaClass.simpleName}）")
                        add(id)
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImagePreviewEditor(
    images: List<SelectedImage>,
    initialId: String,
    selectedIds: List<String>,
    onClose: () -> Unit,
    onToggle: (String) -> String?,
    onMove: ((Int, Int) -> Unit)? = null,
    reorderStartIndex: Int = 0,
    showThumbnails: Boolean = false,
    onPage: (Int) -> Unit = {},
    onCommit: suspend (Map<String, File>, Set<String>) -> Set<String>,
) {
    if (images.isEmpty()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val edits = remember { ImagePreviewEdits<ImageEditDocument>() }
    val initialPage = remember(initialId) { previewPage(images.map(SelectedImage::id), initialId) }
    val pager = rememberPagerState(initialPage = initialPage) { images.size }
    val page = pager.currentPage.coerceAtMost(images.lastIndex)
    val current = images[page]
    val history = edits[current.id]
    val document = history?.current
    var mode by remember(current.id) { mutableStateOf(ImageEditMode()) }
    var loaded by remember(current) { mutableStateOf<ImageEditDocument?>(null) }
    var animated by remember(current) { mutableStateOf(false) }
    var loading by remember(current) { mutableStateOf(false) }
    var cropInput by remember(current) { mutableStateOf<Bitmap?>(null) }
    var drawInk by remember { mutableStateOf(EditInk.Red) }
    var textInk by remember { mutableStateOf(EditInk.White) }
    var textInput by remember(current.id) { mutableStateOf("") }
    var textBackground by remember { mutableStateOf(false) }
    var error by remember(current.id) { mutableStateOf<String?>(null) }
    var committing by remember { mutableStateOf(false) }
    val activeDocument = document ?: loaded
    val ready = !loading && !committing && !pager.isScrollInProgress
    val toolsEnabled = ready && !mode.enteringText && mode.tool != ImageEditTool.Crop

    LaunchedEffect(page) { onPage(page) }

    fun close() {
        OverlayDismissGuard.arm()
        onClose()
    }

    fun cancelCrop() {
        cropInput = null
        mode = ImageEditMode()
        error = null
    }

    fun back() {
        if (committing) return
        when {
            mode.enteringText -> mode = mode.closeText()
            mode.tool == ImageEditTool.Crop -> cancelCrop()
            else -> close()
        }
    }

    LaunchedEffect(current, mode.tool) {
        val tool = mode.tool
        if (tool == ImageEditTool.Preview) return@LaunchedEffect
        loading = true
        try {
            val source = document ?: loaded ?: ImageEditDocument(decodeAvatar(context, current.uri)).also { loaded = it }
            animated = isGif(context, current.uri)
            if (tool == ImageEditTool.Crop) cropInput = withContext(Dispatchers.Default) { source.render() }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            Log.w("ImageEditor", "图片读取失败（${failure.javaClass.simpleName}）")
            mode = ImageEditMode()
            error = if (failure is SecurityException) ImageText.AccessError.label else failure.message ?: ImageText.ReadError.label
        } finally {
            loading = false
        }
    }

    fun finish() {
        val changes = edits.changes(selectedIds)
        committing = true
        error = null
        scope.launch {
            try {
                val failed = if (changes.isEmpty()) onCommit(emptyMap(), emptySet())
                    else withTemporaryEditFiles(ImageEditCache.directory(context.cacheDir)) { newFile ->
                        val renderFailed = mutableSetOf<String>()
                        val outputs = buildMap {
                            changes.forEach { (id, change) ->
                                val file = newFile()
                                try {
                                    change.writeJpeg(file)
                                    put(id, file)
                                } catch (failure: IOException) {
                                    Log.w("ImageEditor", "图片渲染失败（${failure.javaClass.simpleName}）")
                                    renderFailed.add(id)
                                }
                            }
                        }
                        onCommit(outputs, renderFailed)
                    }
                (changes.keys - failed).forEach(edits::discard)
                if (failed.isEmpty()) close()
                else error = ImageText.SaveCount.label.format(failed.size)
            } catch (failure: IOException) {
                Log.w("ImageEditor", "图片保存失败（${failure.javaClass.simpleName}）")
                error = ImageText.SaveError.label
            } finally {
                committing = false
            }
        }
    }

    ImageMediaDialog(onClose = ::back) {
        EditorSurface {
            val swipeEnabled = toolsEnabled && images.size > 1
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 48.dp)
                .pointerInput(swipeEnabled, page, images.size) {
                    if (!swipeEnabled) return@pointerInput
                    var drag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onHorizontalDrag = { _, amount -> drag += amount },
                        onDragEnd = {
                            if (abs(drag) >= 24.dp.toPx()) {
                                val target = (page + if (drag < 0) 1 else -1).coerceIn(images.indices)
                                scope.launch { pager.scrollToPage(target) }
                            }
                        },
                    )
                }, contentAlignment = Alignment.Center) {
                BackButton(onClick = ::back, enabled = !committing, modifier = Modifier.align(Alignment.CenterStart))
                Text("${page + 1}/${images.size}")
                Checkbox(checked = current.id in selectedIds, onCheckedChange = {
                    error = onToggle(current.id)
                    if (showThumbnails) edits.discard(current.id)
                }, enabled = toolsEnabled, modifier = Modifier.align(Alignment.CenterEnd)
                    .semantics { contentDescription = "选中当前图片" })
            }

            val crop = cropInput
            if (mode.tool == ImageEditTool.Crop && crop != null) {
                ImageCropEditor(crop, onClose = ::cancelCrop, onCropped = { result ->
                    edits.record(current.id, checkNotNull(activeDocument), ImageEditDocument(result))
                    cancelCrop()
                }, onError = { error = it })
                error?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = Color.White) }
            } else {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                    key = { images[it].id }, userScrollEnabled = toolsEnabled) { index ->
                    val image = images[index]
                    val shown = edits[image.id]?.current ?: activeDocument.takeIf {
                        index == page && mode.tool != ImageEditTool.Preview
                    }
                    if (shown == null) PreviewImage(image, index + 1)
                    else ImageEditCanvas(shown, mode.tool, drawInk.color.toArgb(),
                        enabled = index == page && toolsEnabled && mode.tool != ImageEditTool.Preview,
                        onEdit = { edited -> edits.record(image.id, shown, edited) }, modifier = Modifier.fillMaxSize())
                    if (index == page && loading) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = editorAccentInk())
                        }
                    }
                }
                if (showThumbnails) ImagePreviewThumbnails(images, page, toolsEnabled, onMove, reorderStartIndex) { index ->
                    scope.launch { pager.scrollToPage(index) }
                }
                error?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = Color.White) }
                if (animated && mode.tool != ImageEditTool.Preview) Text(ImageText.Animated.label,
                    Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)

                if (mode.enteringText && activeDocument != null && !loading) {
                    EditorTextInput(textInput, { textInput = it }, textInk, { textInk = it }, textBackground,
                        onToggleBackground = { textBackground = !textBackground },
                        onCancel = { mode = mode.closeText() },
                        onConfirm = {
                            val label = makeLabelBitmap(context, textInput.trim(), textInk.color, textBackground, activeDocument)
                            val mark = ImageMark.Label(label, Offset(activeDocument.width / 2f, activeDocument.height / 2f))
                            edits.record(current.id, activeDocument, activeDocument.copy(marks = activeDocument.marks + mark))
                            mode = mode.closeText()
                        })
                } else {
                    if (mode.tool == ImageEditTool.Draw) EditorInkOptions(drawInk, toolsEnabled) { drawInk = it }
                    if (mode.tool == ImageEditTool.Text && !mode.enteringText) Text(ImageText.TextHint.label,
                        Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        EditorAction(ImageText.Draw.label, toolsEnabled, selected = mode.tool == ImageEditTool.Draw) {
                            error = null
                            mode = mode.select(ImageEditTool.Draw)
                        }
                        EditorAction(ImageText.Text.label, toolsEnabled, selected = mode.tool == ImageEditTool.Text) {
                            error = null
                            textInput = ""
                            mode = mode.select(ImageEditTool.Text)
                        }
                        EditorAction(ImageText.Mosaic.label, toolsEnabled, selected = mode.tool == ImageEditTool.Mosaic) {
                            error = null
                            mode = mode.select(ImageEditTool.Mosaic)
                        }
                        EditorAction(ImageText.Crop.label, toolsEnabled) {
                            error = null
                            mode = mode.select(ImageEditTool.Crop)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                        EditorAction(ImageText.Undo.label, toolsEnabled && history?.changed == true) { history?.undo() }
                        EditorAction(ImageText.Redo.label, toolsEnabled && history?.canRedo == true) { history?.redo() }
                        Spacer(Modifier.weight(1f))
                        EditorAction(if (committing) ImageText.Processing.label else ImageText.Done.label, toolsEnabled && selectedIds.isNotEmpty(),
                            selected = true, onClick = ::finish)
                    }
                }
            }
        }
    }
}

private suspend fun ImageEditDocument.writeJpeg(file: File) = withContext(Dispatchers.IO) {
    val bitmap = render()
    try {
        file.outputStream().use {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException(ImageText.EncodeError.label)
        }
    } finally {
        bitmap.recycle()
    }
}

private data class ThumbnailDrag(val id: String, val x: Float)

@Composable
internal fun ImagePreviewThumbnails(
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
internal fun PreviewImage(image: SelectedImage, number: Int) {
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
