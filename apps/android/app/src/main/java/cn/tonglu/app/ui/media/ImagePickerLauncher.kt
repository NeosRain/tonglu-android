package cn.tonglu.app.ui.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import cn.tonglu.app.ui.OriginAlertDialog
import github.leavesczy.matisse.CoilImageEngine
import github.leavesczy.matisse.Matisse
import github.leavesczy.matisse.MatisseContract
import github.leavesczy.matisse.MediaType

@Composable
internal fun rememberImagePickerLauncher(
    maxImages: Int,
    excludedImages: Set<Uri> = emptySet(),
    onOverflow: () -> Unit = {},
    onPicked: (List<Uri>) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = remember {
        PickVisualMediaRequest.Builder().setMediaType(PickVisualMedia.ImageOnly).setOrderedSelection(true).build()
    }
    fun deliver(uris: List<Uri>) {
        val picked = limitImageSelection(uris, maxImages, excludedImages)
        // On older providers, ACTION_OPEN_DOCUMENT may ignore the selection limit.
        if (picked.overflow) onOverflow()
        if (picked.images.isNotEmpty()) onPicked(picked.images)
    }

    val galleryContract = remember { MatisseContract() }
    val gallery = rememberLauncherForActivityResult(galleryContract) { result ->
        if (result.isNullOrEmpty() && !hasGalleryPermission(context)) denied = true
        else deliver(result.orEmpty().map { it.uri })
    }
    val single = rememberLauncherForActivityResult(PickVisualMedia()) { deliver(listOfNotNull(it)) }
    val contract = remember(maxImages) { PickMultipleVisualMedia(maxOf(2, maxImages)) }
    val multiple = rememberLauncherForActivityResult(contract, ::deliver)
    if (denied) {
        OriginAlertDialog(
            onDismissRequest = { denied = false },
            title = { Text("无法访问相册") },
            text = { Text("应用内相册需要照片访问权限。也可以通过系统选择器只授权本次选中的照片。") },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        denied = false
                        when {
                            maxImages == 1 -> single.launch(request)
                            maxImages > 1 -> multiple.launch(request)
                        }
                    }
                }) { Text("使用系统选择器") }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text("取消") } },
        )
    }
    return {
        if (maxImages > 0) {
            val options = Matisse(
                maxSelectable = maxImages,
                imageEngine = CoilImageEngine(),
                returnOnTap = false,
                mediaType = MediaType.ImageOnly,
                captureStrategy = null,
            )
            applyMatisseAppearance(context, galleryContract.createIntent(context, options).component)
            gallery.launch(options)
        }
    }
}

internal fun galleryPermissions(sdk: Int): Array<String> = when {
    sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    sdk >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasGalleryPermission(context: Context): Boolean =
    hasGalleryPermission(Build.VERSION.SDK_INT) {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

internal fun hasGalleryPermission(sdk: Int, granted: (String) -> Boolean): Boolean =
    galleryPermissions(sdk).any(granted)

internal data class ImageSelection<T>(val images: List<T>, val overflow: Boolean)

internal fun <T> limitImageSelection(images: List<T>, maxImages: Int, excludedImages: Set<T> = emptySet()): ImageSelection<T> {
    val unique = images.distinct().filterNot(excludedImages::contains)
    return ImageSelection(unique.take(maxImages), unique.size > maxImages)
}
