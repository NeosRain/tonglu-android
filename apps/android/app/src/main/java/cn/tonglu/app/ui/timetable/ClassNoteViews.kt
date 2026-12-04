package cn.tonglu.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal val classNoteEnter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it.coerceAtMost(96) / 8 }
internal val classNoteExit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it.coerceAtMost(96) / 8 }

private fun noteDate(time: Long, pattern: String = "MM月dd日 HH:mm") =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(time))

@Composable
private fun NotePhoto(file: File, maxSide: Int, modifier: Modifier = Modifier,
                      preview: Boolean = false, enlarged: Boolean = false) {
    var revision by remember(file) { mutableIntStateOf(0) }
    val photo by produceState<Result<android.graphics.Bitmap>?>(null, file, revision) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
                checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })) {
                    "图片无法读取，文件可能已丢失或损坏。"
                }
            }
        }
    }
    val bitmap = photo?.getOrNull()
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), if (enlarged) "查看课堂照片" else "课堂照片",
            modifier.then(when {
                preview -> Modifier.height(112.dp)
                enlarged -> Modifier.fillMaxSize()
                else -> Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height)
            }), contentScale = if (preview) ContentScale.Crop else ContentScale.Fit)
    } else if (!preview || photo != null) {
        Box(modifier.heightIn(min = 72.dp), contentAlignment = Alignment.Center) {
            val failure = photo?.exceptionOrNull()
            if (failure == null) CircularProgressIndicator(Modifier.size(24.dp))
            else Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(failure.localizedMessage ?: "图片无法读取", color = AppColors.TextSecondary)
                if (enlarged) TextButton(onClick = { revision++ }) { Text("重试图片") }
            }
        }
    }
}

@Composable
internal fun ClassNoteGrid(
    notes: List<ClassNote>, empty: Boolean, columns: Int, insets: PaddingValues, hidden: Boolean, enabled: Boolean,
    onNote: (ClassNote) -> Unit, onNew: () -> Unit, onClear: () -> Unit, mediaFile: (String) -> File,
) {
    val state = rememberLazyStaggeredGridState()
    LazyVerticalStaggeredGrid(columns = StaggeredGridCells.Fixed(columns), state = state,
        modifier = Modifier.fillMaxSize().then(if (hidden) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
        contentPadding = insets, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp) {
        if (notes.isEmpty()) item(key = "notes-empty", span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.fillMaxWidth().animateItem().padding(horizontal = 20.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (empty) "还没有笔记" else "没有匹配的笔记", style = MaterialTheme.typography.titleMedium)
                Text(if (empty) "记录课堂上的文字、图片或录音。" else "换个关键词，或清除筛选查看全部笔记。", color = AppColors.TextSecondary)
                if (empty) TextButton(enabled = enabled && !hidden, onClick = onNew) { Text("开始记录") }
                else TextButton(enabled = !hidden, onClick = onClear) { Text("清除筛选") }
            }
        }
        items(notes, key = { it.id }) { note ->
            Surface(shape = RoundedCornerShape(20.dp), color = AppColors.SurfaceOpaque,
                modifier = Modifier.animateItem().clickable(enabled = enabled && !hidden) { onNote(note) },
                contentColor = AppColors.TextPrimary) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(noteDate(note.time), fontSize = 11.sp, color = AppColors.TextSecondary)
                    if (note.title.isNotBlank()) Text(note.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (note.text.isNotEmpty()) Text(note.text, fontSize = 16.sp, lineHeight = 24.sp,
                        maxLines = if (note.images.isNotEmpty()) 3 else 6, overflow = TextOverflow.Ellipsis)
                    note.images.firstOrNull()?.let { NotePhoto(mediaFile(it), 700, Modifier.fillMaxWidth(), preview = true) }
                    if (note.recordings.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.Mic, null, Modifier.size(16.dp), tint = AppColors.TextSecondary)
                        Text("${note.recordings.size} 段录音", fontSize = 12.sp, color = AppColors.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClassNoteEditorPage(
    editing: ClassNoteEditing, saved: ClassNote?, modifier: Modifier, contentPadding: PaddingValues, enabled: Boolean,
    writing: Boolean, selectedImage: String?, activeText: String?, textFocusRequest: Pair<String, Int>?,
    titleFocus: FocusRequester, requestTitleFocus: Boolean, onTitleFocused: () -> Unit, onTextRequestHandled: () -> Unit,
    audioPlayer: NoteAudioController, mediaFile: (String) -> File,
    onTextFocus: (String) -> Unit, onEditText: (String) -> Unit, onEditTitle: () -> Unit,
    onSelectImage: (String) -> Unit, onViewImage: (String) -> Unit, onReplaceImage: (String) -> Unit,
    onAudioActions: (String) -> Unit, onDelete: (String) -> Unit, onMove: (String, String) -> Unit,
    onSplit: (String) -> Unit, onAddText: () -> Unit,
) {
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState, scrollThresholdPadding = contentPadding) { from, to ->
        onMove(from.key as String, to.key as String)
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val blocks = editing.blocks
    LaunchedEffect(textFocusRequest, requestTitleFocus) {
        val index = when {
            requestTitleFocus -> 0
            textFocusRequest != null -> {
                val target = blocks.indexOfFirst { it.id == textFocusRequest.first }
                if (target < 0) return@LaunchedEffect
                target + 1
            }
            else -> return@LaunchedEffect
        }
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) listState.scrollToItem(index)
    }

    LazyColumn(state = listState, modifier = modifier, contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "title") {
            LaunchedEffect(requestTitleFocus, enabled) {
                if (requestTitleFocus && enabled) {
                    withFrameNanos { }
                    titleFocus.requestFocus()
                    keyboard?.show()
                    onTitleFocused()
                }
            }
            Column(Modifier.fillMaxWidth()) {
                saved?.let { Text(noteDate(it.time, "yyyy年MM月dd日 HH:mm"), color = AppColors.TextSecondary, fontSize = 12.sp) }
                Box(Modifier.fillMaxWidth()) {
                    NoteTitleEditor(editing.titleSession, Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        .focusRequester(titleFocus), readOnly = !enabled || !writing)
                    if (enabled && !writing) Box(Modifier.matchParentSize().clickable(onClickLabel = "编辑标题", onClick = onEditTitle))
                }
            }
        }
        items(blocks, key = { it.id }) { block ->
            ReorderableItem(reorder, block.id, enabled = enabled) { dragging ->
                val canMove = enabled && blocks.size > 1
                val handle = Modifier.longPressDraggableHandle(enabled = canMove)
                when (block) {
                    is ClassNoteBlock.Text -> {
                        val focus = remember { FocusRequester() }
                        val request = textFocusRequest?.takeIf { it.first == block.id }
                        LaunchedEffect(request, enabled, writing) {
                            if (request != null && enabled && writing) {
                                withFrameNanos { }
                                focus.requestFocus()
                                keyboard?.show()
                                onTextRequestHandled()
                            }
                        }
                        Column {
                            Box(Modifier.fillMaxWidth()) {
                                NoteTextEditor(editing.textEditor(block.id), Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .focusRequester(focus).onFocusChanged { if (it.isFocused && enabled && writing) onTextFocus(block.id) },
                                    readOnly = !enabled || !writing)
                                if (enabled && !writing) Box(Modifier.matchParentSize().clickable(onClickLabel = "编辑正文") { onEditText(block.id) })
                            }
                            if (enabled && (activeText == block.id || dragging)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (canMove) NoteDragHandle(handle, "拖动文字块")
                                    NoteToolButton(Icons.AutoMirrored.Outlined.CallSplit, "从光标拆分文字块", enabled = writing) { onSplit(block.id) }
                                    NoteToolButton(Icons.Outlined.DeleteOutline, "删除文字块") { onDelete(block.id) }
                                }
                            }
                        }
                    }
                    is ClassNoteBlock.Image -> Column(Modifier.fillMaxWidth()) {
                        NotePhoto(mediaFile(block.file), 1500, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = enabled, onClickLabel = "选择图片") { onSelectImage(block.id) }
                            .longPressDraggableHandle(enabled = canMove))
                        if (selectedImage == block.id && enabled) {
                            val index = blocks.indexOfFirst { it.id == block.id }
                            Surface(shape = RoundedCornerShape(14.dp), color = AppColors.SurfaceOpaque) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                    if (canMove) NoteDragHandle(handle, "拖动图片块")
                                    NoteToolButton(Icons.Outlined.ZoomIn, "查看图片") { onViewImage(block.file) }
                                    NoteToolButton(Icons.Outlined.Image, "替换图片") { onReplaceImage(block.id) }
                                    NoteToolButton(Icons.Outlined.KeyboardArrowUp, "上移图片", enabled = index > 0) {
                                        onMove(block.id, blocks[index - 1].id)
                                    }
                                    NoteToolButton(Icons.Outlined.KeyboardArrowDown, "下移图片", enabled = index < blocks.lastIndex) {
                                        onMove(block.id, blocks[index + 1].id)
                                    }
                                    NoteToolButton(Icons.Outlined.DeleteOutline, "删除图片") { onDelete(block.id) }
                                }
                            }
                        }
                    }
                    is ClassNoteBlock.Audio -> {
                        val number = blocks.filterIsInstance<ClassNoteBlock.Audio>().indexOf(block) + 1
                        NoteAudioCard(mediaFile(block.file), block.label.ifBlank { "录音 $number" }, audioPlayer,
                            onMore = { if (enabled) onAudioActions(block.id) },
                            leading = { if (canMove) NoteDragHandle(handle, "拖动录音块") })
                    }
                }
            }
        }
        item(key = "add-text") {
            TextButton(enabled = enabled, onClick = onAddText) {
                Icon(Icons.Outlined.Add, null); Spacer(Modifier.width(4.dp)); Text("添加文字块")
            }
        }
    }
}

@Composable
private fun NoteDragHandle(modifier: Modifier, label: String) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.DragIndicator, label, tint = AppColors.TextSecondary)
    }
}

@Composable
internal fun ClassNoteTrashPage(entries: List<ClassNoteTrashEntry>, modifier: Modifier, padding: PaddingValues,
                                restore: (String) -> Unit, purge: (String) -> Unit) {
    LazyColumn(modifier, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(if (entries.isEmpty()) "回收站为空" else "删除的内容会保留 30 天。", color = AppColors.TextSecondary)
        }
        items(entries, key = { it.id }) { entry ->
            Surface(shape = RoundedCornerShape(14.dp), color = AppColors.SurfaceOpaque, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    val title = entry.note.title.ifBlank { "课堂笔记" }
                    val label = when (val block = entry.block) {
                        null -> entry.note.title.ifBlank { entry.note.text.take(100).ifBlank { title } }
                        is ClassNoteBlock.Image -> "图片"
                        is ClassNoteBlock.Audio -> block.label.ifBlank { "录音" }
                        is ClassNoteBlock.Text -> block.document.text.ifBlank { "文字块" }
                    }
                    Text(label, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (entry.block == null) noteDate(entry.deletedAt) else "$title · ${noteDate(entry.deletedAt)}",
                        color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row {
                        TextButton(onClick = { restore(entry.id) }) { Text("恢复") }
                        TextButton(onClick = { purge(entry.id) }) { Text("彻底删除", color = AppColors.Danger) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun <T> ClassNotePanel(value: T?, dismiss: () -> Unit, content: @Composable ColumnScope.(T) -> Unit) {
    AnimatedContent(targetState = value, modifier = Modifier.fillMaxSize(),
        transitionSpec = { classNoteEnter togetherWith classNoteExit }, label = "笔记操作面板") { panel ->
        if (panel != null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().background(AppColors.TextPrimary.copy(alpha = .18f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                    onClickLabel = "关闭面板", onClick = dismiss))
            Surface(shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), color = AppColors.SurfaceOpaque,
                contentColor = AppColors.TextPrimary, modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content(panel)
                    TextButton(onClick = dismiss, modifier = Modifier.align(Alignment.End)) { Text("关闭") }
                }
            }
        }
    }
}

@Composable
internal fun ClassNotePhotoPreview(name: String?, mediaFile: (String) -> File, close: () -> Unit) {
    AnimatedContent(name, modifier = Modifier.fillMaxSize(), transitionSpec = { classNoteEnter togetherWith classNoteExit },
        label = "课堂照片预览") { photo ->
        if (photo != null) Column(Modifier.fillMaxSize().background(AppColors.CanvasOpaque)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                NoteToolButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回笔记", onClick = close)
                Text("照片", style = MaterialTheme.typography.titleMedium)
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                NotePhoto(mediaFile(photo), 2200, Modifier.fillMaxWidth(), enlarged = true)
            }
        }
    }
}
