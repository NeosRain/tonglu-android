package cn.tonglu.app.ui.community

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.MarkdownBody
import coil3.compose.AsyncImage
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
internal fun DynamicPostImages(
    draft: CommunityDraft, enabled: Boolean, onPick: () -> Unit, onRemove: (DraftImage) -> Unit,
    onPreview: (DraftImage) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val hasCover = draft.layout == CommunityPostLayout.Cover && draft.photos.isNotEmpty()
    val grid = if (hasCover) draft.photos.drop(1) else draft.photos
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasCover) DraftPhoto(draft.photos.first(), "首图封面", Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            if (enabled) onRemove else null, if (enabled) onPreview else null)
        if (draft.layout == CommunityPostLayout.Cover && !hasCover) {
            AddPhoto("添加图片", Modifier.fillMaxWidth().heightIn(min = 92.dp), enabled, onPick)
        } else PhotoGrid(grid, showAdd = draft.photos.size < COMPOSER_PHOTO_LIMIT, enabled, onPick, onRemove, onPreview) { from, to ->
            val start = if (hasCover) 1 else 0
            onMove(from + start, to + start)
        }
        if (!hasCover && draft.photos.size > 1) Text("长按图片可拖动排序", color = AppColors.TextSecondary, fontSize = 12.sp)
        if (enabled && draft.photos.isNotEmpty()) TextButton(onClick = { onPreview(draft.photos.first()) }) { Text("预览") }
    }
}

@Composable
internal fun ArticleCover(
    image: DraftImage?, enabled: Boolean, onPick: () -> Unit, onRemove: (DraftImage) -> Unit, onPreview: (DraftImage) -> Unit,
    showPreview: Boolean,
) {
    if (image == null) AddPhoto("添加题图", Modifier.fillMaxWidth().heightIn(min = 96.dp), enabled, onPick)
    else Column {
        DraftPhoto(image, "题图", Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            if (enabled) onRemove else null, if (enabled) onPreview else null)
        if (enabled) Row {
            if (showPreview) TextButton(onClick = { onPreview(image) }) { Text("预览") }
            TextButton(onClick = onPick) { Text("更换题图") }
        }
    }
}

@Composable
internal fun InlinePhotoThumbnails(
    photos: List<DraftImage>, enabled: Boolean, onRemove: (DraftImage) -> Unit, onPreview: (DraftImage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.distinctBy(DraftImage::id).chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { image ->
                    DraftPhoto(image, "正文插图 ${photos.indexOf(image) + 1}",
                        Modifier.weight(1f).aspectRatio(1f), if (enabled) onRemove else null, if (enabled) onPreview else null)
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (enabled && photos.isNotEmpty()) TextButton(onClick = { onPreview(photos.first()) }) { Text("预览") }
    }
}

@Composable
internal fun ArticleBodyPreview(draft: CommunityDraft) {
    val photos = draft.photos.associateBy(DraftImage::id)
    var offset = 0
    draftImageTokens.findAll(draft.body).forEach { match ->
        val text = draft.body.substring(offset, match.range.first).trim()
        if (text.isNotEmpty()) MarkdownBody(text)
        photos[match.groupValues[1]]?.let {
            DraftPhoto(it, "正文插图", Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        offset = match.range.last + 1
    }
    val tail = draft.body.substring(offset).trim()
    if (tail.isNotEmpty()) MarkdownBody(tail)
}

@Composable
private fun PhotoGrid(
    photos: List<DraftImage>, showAdd: Boolean, enabled: Boolean, onPick: () -> Unit, onRemove: (DraftImage) -> Unit,
    onPreview: (DraftImage) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val currentPhotos by rememberUpdatedState(photos)
    val move by rememberUpdatedState(onMove)
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragStart by remember { mutableStateOf(Offset.Zero) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        val cell = (maxWidth - gap * 2) / 3
        Column(Modifier.fillMaxWidth().pointerInput(cell, enabled) {
            if (!enabled) return@pointerInput
            val pitch = (cell + gap).toPx()
            fun indexAt(point: Offset): Int {
                val column = floor(point.x / pitch).toInt()
                val row = floor(point.y / pitch).toInt()
                return if (column in 0..2 && row >= 0) row * 3 + column else -1
            }
            var from = -1
            fun finish() { dragId = null; dragOffset = Offset.Zero }
            detectDragGesturesAfterLongPress(
                onDragStart = { point ->
                    from = indexAt(point)
                    dragId = currentPhotos.getOrNull(from)?.id
                    dragStart = point
                },
                onDragEnd = {
                    if (dragId != null) move(from, indexAt(dragStart + dragOffset))
                    finish()
                },
                onDragCancel = ::finish,
                onDrag = { change, delta ->
                    if (dragId != null) {
                        change.consume()
                        dragOffset += delta
                    }
                },
            )
        }, verticalArrangement = Arrangement.spacedBy(gap)) {
            val count = photos.size + if (showAdd) 1 else 0
            repeat((count + 2) / 3) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(minOf(3, count - row * 3)) { column ->
                        val index = row * 3 + column
                        val image = photos.getOrNull(index)
                        if (image == null) AddPhoto("添加图片", Modifier.size(cell), enabled, onPick, compact = true)
                        else key(image.id) {
                            val dragged = dragId == image.id
                            DraftPhoto(image, "图片 ${index + 1}", Modifier.size(cell).graphicsLayer { alpha = if (dragged) 0.24f else 1f },
                                if (enabled) onRemove else null, if (enabled) onPreview else null)
                        }
                    }
                }
            }
        }
        val draggedIndex = photos.indexOfFirst { it.id == dragId }
        if (draggedIndex >= 0) {
            DraftPhoto(photos[draggedIndex], null, Modifier.size(cell).absoluteOffset {
                val pitch = (cell + gap).toPx()
                IntOffset((draggedIndex % 3 * pitch + dragOffset.x).roundToInt(),
                    (draggedIndex / 3 * pitch + dragOffset.y).roundToInt())
            })
        }
    }
}

@Composable
private fun AddPhoto(label: String, modifier: Modifier, enabled: Boolean, onPick: () -> Unit, compact: Boolean = false) {
    Surface(modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onPick),
        color = AppColors.ChipIdle) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            Icon(Icons.Outlined.AddPhotoAlternate, if (compact) label else null, tint = AppColors.Accent)
            if (!compact) Text(label, color = AppColors.TextPrimary)
        }
    }
}

@Composable
private fun DraftPhoto(
    image: DraftImage, label: String?, modifier: Modifier,
    onRemove: ((DraftImage) -> Unit)? = null, onPreview: ((DraftImage) -> Unit)? = null,
) {
    var failed by remember(image.uri) { mutableStateOf(false) }
    val action = if (onPreview == null) Modifier
        else Modifier.clickable(role = Role.Button, onClickLabel = "预览$label") { onPreview(image) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(AppColors.ChipIdle).then(action), contentAlignment = Alignment.Center) {
        if (failed) Text("图片无法读取", fontSize = 12.sp, color = AppColors.TextSecondary)
        else AsyncImage(model = Uri.parse(image.uri), contentDescription = label, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(), onError = {
                failed = true
                Log.w("CommunityDraft", "草稿图片读取失败（${it.result.throwable.javaClass.simpleName}）")
            })
        if (onRemove != null) IconButton(onClick = { onRemove(image) }, modifier = Modifier.align(Alignment.TopEnd)) {
            Surface(shape = RoundedCornerShape(50), color = AppColors.SurfaceOpaque) {
                Icon(Icons.Outlined.Close, "移除$label", tint = AppColors.TextPrimary, modifier = Modifier.size(26.dp).padding(4.dp))
            }
        }
    }
}

internal fun editAroundDraftImages(previous: TextFieldValue, next: TextFieldValue): TextFieldValue {
    val before = previous.text
    val after = next.text
    if (before == after || !before.contains("taimi-draft:")) return next
    val start = before.commonPrefixWith(after).length
    val suffix = before.substring(start).commonSuffixWith(after.substring(start)).length
    val end = before.length - suffix
    val touched = draftImageTokens.findAll(before).map { it.range }
        .filter { start <= it.last && end > it.first && (start > it.first || end <= it.last) }.toList()
    if (touched.isEmpty()) return next
    val replaceStart = minOf(start, touched.first().first)
    val replaceEnd = maxOf(end, touched.last().last + 1)
    val insert = after.substring(start, after.length - suffix)
    return TextFieldValue(before.replaceRange(replaceStart, replaceEnd, insert), TextRange(replaceStart + insert.length))
}

/** 正文中显示短标签，选区和光标仍能准确定位到完整的本机图片标记。 */
internal object DraftImageTransformation : VisualTransformation {
    private const val label = "［图片］"

    override fun filter(text: AnnotatedString): TransformedText {
        val ranges = draftImageTokens.findAll(text.text).map { it.range }.toList()
        if (ranges.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        return TransformedText(
            AnnotatedString(draftImageTokens.replace(text.text, label)),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int {
                    var removed = 0
                    for (range in ranges) {
                        if (offset <= range.first) break
                        if (offset <= range.last) return range.first - removed + label.length
                        removed += range.last + 1 - range.first - label.length
                    }
                    return offset - removed
                }

                override fun transformedToOriginal(offset: Int): Int {
                    var removed = 0
                    for (range in ranges) {
                        val start = range.first - removed
                        if (offset <= start) break
                        if (offset <= start + label.length) return range.last + 1
                        removed += range.last + 1 - range.first - label.length
                    }
                    return offset + removed
                }
            },
        )
    }
}
