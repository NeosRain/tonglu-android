package cn.tonglu.app.ui.media

import cn.tonglu.app.ui.glass.GlassTopBar
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.ThemeSystemBars
import cn.tonglu.app.ui.components.BackButton
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.IOException

private val recentPhotos = GalleryAlbum(null, "最近项目")

private data class GalleryPreview(val initialId: String, val selectionOnly: List<SelectedImage>? = null)

private class GalleryPages {
    var photos by mutableStateOf(emptyList<GalleryPhoto>())
    var loading by mutableStateOf(false)
    var hasMore by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
}

@Composable
internal fun GalleryImagePicker(
    maxImages: Int,
    excludedImages: Set<Uri>,
    onClose: () -> Unit,
    onSystemPicker: () -> Unit,
    returnToEditor: Boolean,
    onPicked: suspend (List<PickedImage>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var albums by remember { mutableStateOf(listOf(recentPhotos)) }
    var album by remember { mutableStateOf(recentPhotos) }
    var albumMenu by remember { mutableStateOf(false) }
    var albumError by remember { mutableStateOf<String?>(null) }
    var albumRetry by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(emptyList<Uri>()) }
    var preview by remember { mutableStateOf<GalleryPreview?>(null) }
    var committing by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val pages = remember(album) { GalleryPages() }
    val grid = key(album) { rememberLazyGridState() }
    val partial = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED

    LaunchedEffect(albumRetry) {
        albumError = null
        try {
            albums = listOf(recentPhotos) + context.contentResolver.galleryAlbums()
        } catch (failure: IOException) {
            Log.w("ImagePicker", "读取相册失败（${failure.javaClass.simpleName}）")
            albumError = "无法读取相册列表"
        } catch (failure: SecurityException) {
            Log.w("ImagePicker", "相册读取权限已失效")
            albumError = "无法访问相册，请使用系统选图"
        }
    }

    fun loadMore() {
        if (pages.loading || !pages.hasMore) return
        pages.loading = true
        pages.error = null
        scope.launch {
            try {
                val batch = context.contentResolver.galleryPhotos(album, pages.photos.lastOrNull())
                pages.photos += batch
                pages.hasMore = batch.size == GALLERY_PAGE_SIZE
            } catch (failure: IOException) {
                Log.w("ImagePicker", "读取照片失败（${failure.javaClass.simpleName}）")
                pages.error = "照片加载失败"
            } catch (failure: SecurityException) {
                Log.w("ImagePicker", "照片读取权限已失效")
                pages.error = "无法访问照片，请使用系统选图"
            } finally {
                pages.loading = false
            }
        }
    }

    val lastVisible = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
    LaunchedEffect(pages, pages.photos.size, lastVisible) {
        if (pages.error == null && lastVisible >= pages.photos.size - 12) loadMore()
    }

    fun close() {
        if (committing) return
        OverlayDismissGuard.arm()
        onClose()
    }

    fun toggle(uri: Uri): String? {
        if (uri in excludedImages) return "这张图片已添加"
        val next = toggleImageSelection(selected, uri, maxImages)
        if (next == selected) return "最多可选 ${maxImages} 张图片"
        selected = next
        return null
    }

    fun commit(images: List<Uri>) {
        committing = true
        scope.launch {
            try {
                onPicked(images.map { PickedImage(it) })
                OverlayDismissGuard.arm()
                onClose()
            } finally {
                committing = false
            }
        }
    }

    ImageMediaDialog(onClose = ::close) {
        ThemeSystemBars()
        Surface(Modifier.fillMaxSize(), color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
                    BackButton(onClick = ::close, enabled = !committing)
                    Box(Modifier.weight(1f)) {
                        TextButton(onClick = { albumMenu = true }, enabled = !committing && albums.size > 1) {
                            Text(album.label, Modifier.weight(1f, fill = false), color = AppColors.TextPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (albums.size > 1) Icon(Icons.Outlined.KeyboardArrowDown, "切换相册", modifier = Modifier.size(18.dp), tint = AppColors.TextPrimary)
                        }
                        DropdownMenu(expanded = albumMenu, onDismissRequest = { albumMenu = false },
                            containerColor = AppColors.SurfaceOpaque, modifier = Modifier.heightIn(max = 420.dp)) {
                            albums.forEach { choice ->
                                DropdownMenuItem(text = { Text(choice.label, color = AppColors.TextPrimary) }, onClick = {
                                    album = choice
                                    albumMenu = false
                                    notice = null
                                })
                            }
                        }
                    }
                    if (partial || pages.error != null) TextButton(enabled = !committing, onClick = onSystemPicker) {
                        Text("系统选图", color = AppColors.Accent)
                    }
                }
                LazyVerticalGrid(columns = GridCells.Adaptive(104.dp), state = grid,
                    modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(pages.photos, key = { it.image.id }) { photo ->
                        val image = photo.image
                        val index = selected.indexOf(image.uri)
                        GalleryImageTile(image, index, image.uri in excludedImages, !committing,
                            returnToEditor = returnToEditor,
                            onTap = {
                                if (returnToEditor) {
                                    val images = gallerySelection(selected, image.uri, maxImages)
                                    if (images == null) notice = "最多可选 ${maxImages} 张图片"
                                    else commit(images)
                                } else preview = GalleryPreview(image.id)
                            },
                            onToggle = { notice = toggle(image.uri) })
                    }
                }
                if (pages.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                if (pages.photos.isEmpty() && !pages.loading && !pages.hasMore) {
                    Text("没有可访问的照片", Modifier.padding(horizontal = 16.dp), color = AppColors.TextSecondary)
                }
                pages.error?.let { message ->
                    TextButton(onClick = ::loadMore) { Text("${message}，点此重试", color = AppColors.Danger) }
                }
                albumError?.let { message ->
                    TextButton(onClick = { albumRetry++ }) { Text("${message}，点此重试", color = AppColors.Danger) }
                }
                notice?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = AppColors.TextSecondary) }
                HorizontalDivider(color = AppColors.Divider)
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = selected.isNotEmpty() && !committing, onClick = {
                        val images = selected.map { SelectedImage(it.toString(), it) }
                        preview = GalleryPreview(images.first().id, images)
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("预览") }
                    Button(enabled = selected.isNotEmpty() && !committing, onClick = {
                        commit(selected)
                    }, modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Accent, contentColor = AppColors.OnAccent,
                    )) { Text(if (committing) "处理中…" else "完成(${selected.size})") }
                }
            }
        }
    }

    preview?.let { opened ->
        val images = opened.selectionOnly ?: remember(pages.photos) { pages.photos.map(GalleryPhoto::image) }
        var accepted by remember { mutableStateOf(false) }
        ImagePreviewEditor(images, opened.initialId, selected.map(Uri::toString),
            onClose = {
                preview = null
                if (accepted) onClose()
            },
            onToggle = { toggle(Uri.parse(it)) },
            onPage = { index ->
                if (opened.selectionOnly == null && index >= images.size - 8 && pages.error == null) loadMore()
            },
            onCommit = { rendered, failed ->
                deliverPreviewSelection(context, selected, rendered, failed, onPicked).also { accepted = it.isEmpty() }
            },
        )
    }
}

@Composable
private fun GalleryImageTile(
    image: SelectedImage,
    index: Int,
    attached: Boolean,
    enabled: Boolean,
    returnToEditor: Boolean,
    onTap: () -> Unit,
    onToggle: () -> Unit,
) {
    var failed by remember(image.uri) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(AppColors.ChipIdle)
        .clickable(enabled = enabled && !(returnToEditor && attached),
            onClickLabel = if (returnToEditor) "添加图片" else "预览图片", role = Role.Button, onClick = onTap)) {
        if (failed) Text("无法读取", Modifier.align(Alignment.Center), color = AppColors.TextSecondary)
        else AsyncImage(model = image.uri, contentDescription = "相册图片", contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(), onError = {
                failed = true
                Log.w("ImagePicker", "缩略图读取失败（${it.result.throwable.javaClass.simpleName}）")
            })
        IconButton(onClick = onToggle, enabled = enabled && !attached, modifier = Modifier.align(Alignment.TopEnd)) {
            val background = if (index >= 0) AppColors.Accent else AppColors.SurfaceOpaque
            val ink = if (index >= 0) AppColors.OnAccent else AppColors.TextPrimary
            Surface(Modifier.size(26.dp), shape = CircleShape, color = background, contentColor = ink,
                border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Divider)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(if (index >= 0) "${index + 1}" else if (attached) "✓" else "",
                        modifier = Modifier.semantics {
                            contentDescription = when {
                                attached -> "已添加"
                                index >= 0 -> "取消选择第 ${index + 1} 张"
                                else -> "选择图片"
                            }
                        }, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
