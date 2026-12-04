package cn.tonglu.app.ui.timetable

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.theme.BackgroundImageStore
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OriginDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

@Composable
internal fun TimetablePhotoCrop(
    uri: Uri,
    aspect: Float,
    store: BackgroundImageStore,
    onClose: () -> Unit,
    onSaved: (File) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var center by remember(uri) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(uri) {
        try {
            val decoded = withContext(Dispatchers.IO) { store.decode(uri) }
            center = Offset(decoded.width / 2f, decoded.height / 2f)
            bitmap = decoded
        } catch (failure: IOException) {
            error = failure.message ?: "无法读取所选图片"
        } catch (failure: SecurityException) {
            Log.w("TongluTimetable", "${failure.javaClass.simpleName}: 选图读取权限失效")
            error = "无法读取所选图片，请重新选择"
        }
    }

    fun cropSize(source: Bitmap): IntSize {
        val height = minOf(source.width / aspect, source.height.toFloat()) / zoom
        return IntSize(
            (height * aspect).roundToInt().coerceIn(1, source.width),
            height.roundToInt().coerceIn(1, source.height),
        )
    }

    fun cropOrigin(source: Bitmap, crop: IntSize): IntOffset = IntOffset(
        (center.x - crop.width / 2f).roundToInt().coerceIn(0, source.width - crop.width),
        (center.y - crop.height / 2f).roundToInt().coerceIn(0, source.height - crop.height),
    )

    OriginDialog(onDismissRequest = onClose, dismissEnabled = !saving) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = AppColors.SurfaceOpaque) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("调整课表背景", style = MaterialTheme.typography.titleLarge)
                Text("拖动调整位置，双指缩放。", style = MaterialTheme.typography.bodySmall)
                val source = bitmap
                if (source != null) {
                    val image = remember(source) { source.asImageBitmap() }
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val width = minOf(maxWidth, 340.dp * aspect)
                        Canvas(Modifier.width(width).aspectRatio(aspect).pointerInput(source, aspect, saving) {
                            if (saving) return@pointerInput
                            detectTransformGestures { centroid, pan, scale, _ ->
                                val previous = cropSize(source).width.toFloat() / size.width
                                zoom = (zoom * scale).coerceIn(1f, 5f)
                                val crop = cropSize(source)
                                val unit = crop.width.toFloat() / size.width
                                val anchor = centroid - Offset(size.width / 2f, size.height / 2f)
                                val target = center + anchor * (previous - unit) - pan * unit
                                val halfWidth = crop.width / 2f
                                val halfHeight = crop.height / 2f
                                center = Offset(
                                    target.x.coerceIn(halfWidth, source.width - halfWidth),
                                    target.y.coerceIn(halfHeight, source.height - halfHeight),
                                )
                            }
                        }) {
                            val crop = cropSize(source)
                            drawImage(image, srcOffset = cropOrigin(source, crop), srcSize = crop,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                        }
                    }
                } else if (error == null) {
                    CircularProgressIndicator()
                }
                error?.let { Text(it, color = AppColors.Danger) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = this@OriginDialog::dismiss, enabled = !saving) { Text("取消") }
                    Button(enabled = source != null && !saving, onClick = {
                        val original = checkNotNull(source)
                        val crop = cropSize(original)
                        val origin = cropOrigin(original, crop)
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    val cropped = Bitmap.createBitmap(original, origin.x, origin.y, crop.width, crop.height)
                                    try {
                                        store.save(cropped)
                                    } finally {
                                        if (cropped !== original) cropped.recycle()
                                    }
                                }
                                onSaved(file)
                                closeWith(onClose)
                            } catch (failure: IOException) {
                                error = failure.message ?: "照片保存失败"
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text(if (saving) "保存中…" else "使用照片") }
                }
            }
        }
    }
}
