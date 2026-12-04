package cn.tonglu.app.ui.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.view.ContextThemeWrapper
import androidx.appcompat.R as AppCompatR
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yalantis.ucrop.model.ExifInfo
import com.yalantis.ucrop.view.OverlayView
import com.yalantis.ucrop.view.UCropView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class CropRatio(val label: String, val aspect: Float) {
    Free("自由", 0f), Square("1:1", 1f), Standard("4:3", 4f / 3), Wide("16:9", 16f / 9),
}

@Composable
internal fun ColumnScope.ImageCropEditor(
    bitmap: Bitmap,
    busy: Boolean,
    onBusy: (Boolean) -> Unit,
    onClose: () -> Unit,
    onCropped: (Bitmap) -> Unit,
) {
    var cropView by remember { mutableStateOf<UCropView?>(null) }
    var ratio by remember { mutableStateOf(CropRatio.Free) }
    var ready by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val view = cropView

    EditorTopBar(onClose, enabled = !busy, canSave = !busy && ready, saving = busy) {
        val frame = checkNotNull(view).cropFrame()
        onBusy(true)
        scope.launch {
            try {
                onCropped(withContext(Dispatchers.Default) { frame.render() })
            } finally {
                onBusy(false)
            }
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxWidth().weight(1f),
        factory = { context ->
            UCropView(ContextThemeWrapper(context, AppCompatR.style.Theme_AppCompat_NoActionBar), null).apply {
                overlayView.setCropFrameColor(Color.White.toArgb())
                cropImageView.setScaleEnabled(true)
                cropImageView.setRotateEnabled(false)
                cropImageView.setBitmapLoadedResult(bitmap, ExifInfo(1, 0, 1), Uri.EMPTY, null)
                cropView = this
                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> ready = cropImageView.currentScale > 0f }
            }
        },
        update = {
            it.cropImageView.setGestureEnabled(!busy)
            it.overlayView.freestyleCropMode = if (!busy && ratio == CropRatio.Free) {
                OverlayView.FREESTYLE_CROP_MODE_ENABLE
            } else OverlayView.FREESTYLE_CROP_MODE_DISABLE
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        CropRatio.entries.forEach { option ->
            EditorAction(option.label, enabled = ready && !busy, selected = ratio == option) {
                ratio = option
                checkNotNull(view).setCropRatio(option)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        EditorAction("旋转 90°", enabled = ready && !busy) {
            checkNotNull(view).cropImageView.apply {
                cancelAllAnimations()
                postRotate(90f)
                setImageToWrapCropBounds()
            }
        }
        EditorAction("水平翻转", enabled = ready && !busy) { checkNotNull(view).flipHorizontally() }
    }
}

private fun UCropView.setCropRatio(ratio: CropRatio) {
    cropImageView.cancelAllAnimations()
    cropImageView.targetAspectRatio = ratio.aspect
    cropImageView.setCropRect(overlayView.cropViewRect)
}

private fun UCropView.flipHorizontally() {
    val image = cropImageView
    val bitmap = checkNotNull(image.viewBitmap)
    image.cancelAllAnimations()
    val mirrorBitmap = Matrix().apply { setScale(-1f, 1f, bitmap.width / 2f, 0f) }
    val flipped = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, mirrorBitmap, true)
    val mirrorFrame = Matrix().apply {
        setScale(-1f, 1f, overlayView.cropViewRect.centerX() - image.paddingLeft, 0f)
    }
    val matrix = Matrix(image.imageMatrix).apply {
        preConcat(mirrorBitmap)
        postConcat(mirrorFrame)
    }
    image.setImageBitmap(flipped)
    image.imageMatrix = matrix
    image.setImageToWrapCropBounds(false)
}

private fun UCropView.cropFrame(): CropFrame {
    val image = cropImageView
    image.cancelAllAnimations()
    image.setImageToWrapCropBounds(false)
    val crop = RectF(overlayView.cropViewRect).apply { offset(-image.paddingLeft.toFloat(), -image.paddingTop.toFloat()) }
    return CropFrame(checkNotNull(image.viewBitmap), Matrix(image.imageMatrix), crop, image.currentScale)
}

private data class CropFrame(val bitmap: Bitmap, val matrix: Matrix, val rect: RectF, val scale: Float) {
    fun render(): Bitmap {
        val width = (rect.width() / scale).roundToInt().coerceAtLeast(1)
        val height = (rect.height() / scale).roundToInt().coerceAtLeast(1)
        val transform = Matrix(matrix).apply {
            postTranslate(-rect.left, -rect.top)
            postScale(width / rect.width(), height / rect.height())
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(bitmap, transform, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
}
