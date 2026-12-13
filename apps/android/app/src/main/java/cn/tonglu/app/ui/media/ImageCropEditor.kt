package cn.tonglu.app.ui.media

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.canhub.cropper.CropImageView

internal enum class CropRatio(val label: String, val aspect: Pair<Int, Int>?) {
    Free(ImageText.Free.label, null), Square("1:1", 1 to 1), Standard("4:3", 4 to 3), Wide("16:9", 16 to 9),
}

internal data class CropEditOptions(val ratio: CropRatio = CropRatio.Free, val rotation: Int = 0) {
    fun rotateClockwise() = copy(rotation = (rotation + 90) % 360)
}

@Composable
internal fun ColumnScope.ImageCropEditor(
    bitmap: Bitmap,
    onClose: () -> Unit,
    onCropped: (Bitmap) -> Unit,
    onError: (String) -> Unit,
) {
    var cropView by remember { mutableStateOf<CropImageView?>(null) }
    var options by remember { mutableStateOf(CropEditOptions()) }
    var ready by remember { mutableStateOf(false) }
    AndroidView(
        modifier = Modifier.fillMaxWidth().weight(1f),
        factory = { context ->
            CropImageView(context).apply {
                isAutoZoomEnabled = false
                setMultiTouchEnabled(true)
                setMinCropResultSize(1, 1)
                setImageBitmap(bitmap)
                addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                    ready = right > left && bottom > top
                }
                cropView = this
            }
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        CropRatio.entries.forEach { option ->
            EditorAction(option.label, enabled = ready, selected = options.ratio == option) {
                options = options.copy(ratio = option)
                val view = checkNotNull(cropView)
                val aspect = option.aspect
                if (aspect == null) view.clearAspectRatio() else view.setAspectRatio(aspect.first, aspect.second)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        EditorAction(ImageText.Rotate.label, enabled = ready) {
            options = options.rotateClockwise()
            checkNotNull(cropView).rotatedDegrees = options.rotation
        }
        EditorAction(ImageText.Flip.label, enabled = ready) { checkNotNull(cropView).flipImageHorizontally() }
        EditorAction(ImageText.Cancel.label, enabled = true, onClick = onClose)
        EditorAction(ImageText.Done.label, enabled = ready, selected = true) {
            val cropped = try {
                checkNotNull(checkNotNull(cropView).getCroppedImage())
            } catch (failure: RuntimeException) {
                Log.w("ImageEditor", "裁剪失败（${failure.javaClass.simpleName}）")
                onError(ImageText.CropError.label)
                return@EditorAction
            }
            onCropped(cropped)
        }
    }
}
