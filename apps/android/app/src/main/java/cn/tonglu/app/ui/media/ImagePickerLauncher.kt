package cn.tonglu.app.ui.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import cn.tonglu.app.ui.OriginAlertDialog
import java.io.File

internal data class PickedImage(val source: Uri, val uri: Uri = source)

@Composable
internal fun rememberImagePickerLauncher(
    maxImages: Int,
    excludedImages: Set<Uri> = emptySet(),
    onOverflow: () -> Unit = {},
    systemOnly: Boolean = false,
    onPicked: suspend (List<PickedImage>) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    var galleryOpen by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var systemImages by rememberSaveable { mutableStateOf(emptyList<Uri>()) }
    val request = remember {
        PickVisualMediaRequest.Builder().setMediaType(PickVisualMedia.ImageOnly).setOrderedSelection(true).build()
    }

    fun previewSystemImages(result: List<Uri>) {
        val picked = limitImageSelection(result, maxImages, excludedImages)
        if (picked.overflow) onOverflow()
        systemImages = picked.images
    }

    val single = rememberLauncherForActivityResult(PickVisualMedia()) { previewSystemImages(listOfNotNull(it)) }
    val contract = remember(maxImages) { PickMultipleVisualMedia(maxOf(2, maxImages)) }
    val multiple = rememberLauncherForActivityResult(contract, ::previewSystemImages)
    val galleryPermissionLauncher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        if (hasGalleryPermission(context)) galleryOpen = true else denied = true
    }

    fun launchSystemPicker() {
        when {
            maxImages == 1 -> single.launch(request)
            maxImages > 1 -> multiple.launch(request)
        }
    }

    if (denied) {
        OriginAlertDialog(
            onDismissRequest = { denied = false },
            title = { Text("??????") },
            text = { Text("???????????????????????????????????") },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        denied = false
                        launchSystemPicker()
                    }
                }) { Text("???????") }
            },
            dismissButton = { TextButton(onClick = ::dismiss) { Text("??") } },
        )
    }
    if (galleryOpen) GalleryImagePicker(
        maxImages = maxImages, excludedImages = excludedImages,
        onClose = { galleryOpen = false },
        onSystemPicker = { galleryOpen = false; launchSystemPicker() },
        onPicked = onPicked,
    )
    if (systemImages.isNotEmpty()) {
        val images = remember(systemImages) { systemImages.map { SelectedImage(it.toString(), it) } }
        var selected by remember(images) { mutableStateOf(images.map(SelectedImage::id)) }
        ImagePreviewEditor(images, images.first().id, selected,
            onClose = { systemImages = emptyList() },
            onToggle = { id ->
                selected = toggleImageSelection(selected, id, maxImages)
                null
            },
            onCommit = { rendered, failed ->
                deliverPreviewSelection(context, selected.map(Uri::parse), rendered, failed, onPicked)
            },
        )
    }

    return {
        if (maxImages > 0 && !galleryOpen && systemImages.isEmpty()) {
            when {
                systemOnly -> launchSystemPicker()
                hasGalleryPermission(context) -> galleryOpen = true
                else -> galleryPermissionLauncher.launch(galleryPermissions(Build.VERSION.SDK_INT))
            }
        }
    }
}

internal suspend fun deliverPreviewSelection(
    context: Context,
    selected: List<Uri>,
    rendered: Map<String, File>,
    failed: Set<String>,
    onPicked: suspend (List<PickedImage>) -> Unit,
): Set<String> {
    val result = selected.mapNotNull { source ->
        val id = source.toString()
        if (id in failed) null else PickedImage(source, rendered[id]?.let(Uri::fromFile) ?: source)
    }
    if (result.isEmpty()) return failed
    onPicked(result)
    if (failed.isNotEmpty()) {
        Toast.makeText(context, "? ${failed.size} ???????????????", Toast.LENGTH_LONG).show()
    }
    return emptySet()
}

internal fun <T> toggleImageSelection(selected: List<T>, image: T, maxImages: Int): List<T> = when {
    image in selected -> selected - image
    selected.size < maxImages -> selected + image
    else -> selected
}

internal fun galleryPermissions(sdk: Int): Array<String> = when {
    sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    sdk >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun hasGalleryPermission(context: Context): Boolean =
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
