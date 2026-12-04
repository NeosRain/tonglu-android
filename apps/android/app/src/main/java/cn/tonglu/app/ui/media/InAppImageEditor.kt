package cn.tonglu.app.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.decodeAvatar
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.ThemeSystemBars
import ja.burhanrashid52.photoeditor.TextStyleBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

private enum class EditInk(val label: String, val color: Color) {
    White("白色", Color.White), Black("黑色", Color.Black), Red("红色", Color(0xFFF64D54)),
    Yellow("黄色", Color(0xFFFFD24C)), Green("绿色", Color(0xFF43D17D)), Blue("蓝色", Color(0xFF4D90FE)),
}

@Composable
internal fun InAppImageEditor(uri: Uri, files: DraftImageFiles, onClose: () -> Unit, onSaved: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf<ImageEditHistory<ImageEditDocument>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var animated by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var cropBusy by remember { mutableStateOf(false) }
    var cropInput by remember { mutableStateOf<Bitmap?>(null) }
    var tool by remember { mutableStateOf(ImageEditTool.Draw) }
    var drawInk by remember { mutableStateOf(EditInk.Red) }
    var textInk by remember { mutableStateOf(EditInk.White) }
    var textInput by remember { mutableStateOf<String?>(null) }
    var textBackground by remember { mutableStateOf(false) }
    LaunchedEffect(uri) {
        try {
            animated = isGif(context, uri)
            history = ImageEditHistory(ImageEditDocument(decodeAvatar(context, uri)))
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            Log.w("ImageEditor", "图片读取失败（${failure.javaClass.simpleName}）")
            error = if (failure is SecurityException) "无法访问图片，请重新选择" else failure.message ?: "无法读取图片"
        }
    }

    val edits = history
    val rendering = busy || cropInput != null
    OverlayLayerHost(onClose = {
        OverlayDismissGuard.arm()
        onClose()
    }, backEnabled = !rendering, dialog = true) { requestClose ->
        EditorSurface {
            EditorTopBar(requestClose, enabled = !rendering, canSave = edits != null && !rendering && textInput == null,
                saving = busy) {
                val session = checkNotNull(edits)
                if (!session.changed) {
                    requestClose()
                } else {
                    val document = session.current
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val saved = withTemporaryEditFile(File(context.cacheDir, "image-edits")) { output ->
                                withContext(Dispatchers.IO) {
                                    val bitmap = document.render()
                                    try {
                                        output.outputStream().use {
                                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException("图片保存失败")
                                        }
                                    } finally {
                                        bitmap.recycle()
                                    }
                                }
                                files.keepEdit(output)
                            }
                            onSaved(saved)
                            requestClose()
                        } catch (failure: IOException) {
                            Log.w("ImageEditor", "图片保存失败（${failure.javaClass.simpleName}）")
                            error = "图片保存失败，请重试"
                            busy = false
                        }
                    }
                }
            }
            if (edits == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    if (error == null) CircularProgressIndicator(color = editorAccentInk())
                    else Text(checkNotNull(error), color = Color.White)
                }
            } else {
                ImageEditCanvas(edits.current, tool, drawInk.color.toArgb(), !rendering && textInput == null,
                    edits::record, Modifier.fillMaxWidth().weight(1f))
                error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = Color.White) }
                if (animated) Text("动图编辑后将保存为静态图片", Modifier.padding(horizontal = 16.dp),
                    color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodySmall)

                val input = textInput
                if (input != null) {
                    EditorTextInput(input, { textInput = it }, textInk, { textInk = it }, textBackground,
                        onToggleBackground = { textBackground = !textBackground },
                        onCancel = { textInput = null },
                        onConfirm = {
                            val document = edits.current
                            val bitmap = makeLabelBitmap(context, input.trim(), textInk.color, textBackground, document)
                            val label = ImageMark.Label(bitmap, Offset(document.width / 2f, document.height / 2f))
                            edits.record(document.copy(marks = document.marks + label))
                            textInput = null
                        })
                } else {
                    if (tool == ImageEditTool.Draw) EditorInkOptions(drawInk, enabled = !rendering) { drawInk = it }
                    if (tool == ImageEditTool.Text) Text("拖动文字，双指缩放或旋转", Modifier.padding(horizontal = 16.dp),
                        color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                        EditorAction("撤销", !rendering && edits.changed, onClick = edits::undo)
                        EditorAction("重做", !rendering && edits.canRedo, onClick = edits::redo)
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        EditorAction("涂鸦", !rendering, selected = tool == ImageEditTool.Draw) { tool = ImageEditTool.Draw }
                        EditorAction("文字", !rendering, selected = tool == ImageEditTool.Text) {
                            tool = ImageEditTool.Text
                            textInput = ""
                        }
                        EditorAction("马赛克", !rendering, selected = tool == ImageEditTool.Mosaic) { tool = ImageEditTool.Mosaic }
                        EditorAction("裁剪旋转", !rendering) {
                            busy = true
                            scope.launch {
                                try {
                                    cropInput = withContext(Dispatchers.Default) { edits.current.render() }
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    cropInput?.let { bitmap ->
        OverlayLayerHost(onClose = {
            OverlayDismissGuard.arm()
            cropInput = null
        }, backEnabled = !cropBusy, dialog = true) { requestClose ->
            EditorSurface {
                ImageCropEditor(bitmap, cropBusy, { cropBusy = it }, requestClose) { cropped ->
                    checkNotNull(edits).record(ImageEditDocument(cropped))
                    requestClose()
                }
            }
        }
    }
}

@Composable
internal fun EditorSurface(content: @Composable ColumnScope.() -> Unit) {
    ThemeSystemBars(dark = true)
    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), content = content)
    }
}

@Composable
internal fun EditorTopBar(onClose: () -> Unit, enabled: Boolean, canSave: Boolean, saving: Boolean, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        EditorAction("取消", enabled, onClick = onClose)
        Spacer(Modifier.weight(1f))
        EditorAction(if (saving) "处理中…" else "完成", canSave, selected = true, onClick = onSave)
    }
}

internal fun editorAccentInk(): Color = lerp(AppColors.Accent, Color.White, .5f)

@Composable
internal fun EditorAction(label: String, enabled: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = if (selected) editorAccentInk() else Color.White,
            disabledContentColor = Color.White.copy(alpha = .38f))) { Text(label) }
}

@Composable
private fun EditorInkOptions(selected: EditInk, enabled: Boolean = true, onSelect: (EditInk) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        EditInk.entries.forEach { ink ->
            IconButton(onClick = { onSelect(ink) }, enabled = enabled,
                modifier = Modifier.semantics { contentDescription = ink.label }) {
                Surface(Modifier.size(24.dp), shape = CircleShape, color = ink.color,
                    border = BorderStroke(if (selected == ink) 3.dp else 1.dp, if (selected == ink) editorAccentInk() else Color.Gray)) {}
            }
        }
    }
}

@Composable
private fun EditorTextInput(
    input: String,
    onInput: (String) -> Unit,
    ink: EditInk,
    onInk: (EditInk) -> Unit,
    background: Boolean,
    onToggleBackground: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TextField(input, onInput, Modifier.fillMaxWidth().focusRequester(focus), maxLines = 3,
            placeholder = { Text("输入图片文字") },
            colors = TextFieldDefaults.colors(focusedContainerColor = AppColors.SurfaceOpaque,
                unfocusedContainerColor = AppColors.SurfaceOpaque, focusedTextColor = AppColors.TextPrimary,
                unfocusedTextColor = AppColors.TextPrimary, focusedPlaceholderColor = AppColors.TextSecondary,
                unfocusedPlaceholderColor = AppColors.TextSecondary))
        EditorInkOptions(ink, onSelect = onInk)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EditorAction(if (background) "背景开" else "背景关", true, background, onToggleBackground)
            Spacer(Modifier.weight(1f))
            EditorAction("取消", true, onClick = onCancel)
            EditorAction("添加文字", input.isNotBlank(), selected = true, onClick = onConfirm)
        }
    }
}

private fun makeLabelBitmap(
    context: Context, text: String, ink: Color, hasBackground: Boolean, document: ImageEditDocument,
): Bitmap {
    val textSize = (minOf(document.width, document.height) * .075f).coerceAtLeast(1f)
    val padding = (textSize * .25f).roundToInt().coerceAtLeast(1)
    val label = TextView(context).apply {
        this.text = text
        TextStyleBuilder().apply {
            withTextColor(ink.toArgb())
            withTextFont(Typeface.DEFAULT_BOLD)
            if (hasBackground) withBackgroundColor(if (ink.luminance() < .18f) {
                Color.White.copy(alpha = .9f).toArgb()
            } else Color.Black.copy(alpha = .8f).toArgb())
        }.applyStyle(this)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize)
        setPadding(padding, padding, padding, padding)
        measure(View.MeasureSpec.makeMeasureSpec(document.width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(document.height, View.MeasureSpec.AT_MOST))
        layout(0, 0, measuredWidth, measuredHeight)
    }
    return Bitmap.createBitmap(label.width, label.height, Bitmap.Config.ARGB_8888).also { label.draw(Canvas(it)) }
}

private suspend fun isGif(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.buffered()?.use {
        it.read() == 'G'.code && it.read() == 'I'.code && it.read() == 'F'.code
    } == true
}
