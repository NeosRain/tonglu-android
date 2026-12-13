package cn.tonglu.app.ui.media

internal data class ImageSelection<T>(val images: List<T>, val overflow: Boolean)

internal fun <T> limitImageSelection(images: List<T>, maxImages: Int, excludedImages: Set<T> = emptySet()): ImageSelection<T> {
    val unique = images.distinct().filterNot(excludedImages::contains)
    return ImageSelection(unique.take(maxImages), unique.size > maxImages)
}

internal fun <T> toggleImageSelection(selected: List<T>, image: T, maxImages: Int): List<T> = when {
    image in selected -> selected - image
    selected.size < maxImages -> selected + image
    else -> selected
}

/** 点照片直接交付，右上角勾选仍可继续多选。满额时留在相册调整。 */
internal fun <T> gallerySelection(selected: List<T>, image: T, maxImages: Int): List<T>? =
    limitImageSelection(selected + image, maxImages).takeUnless { it.overflow }?.images

internal fun previewPage(ids: List<String>, initialId: String): Int =
    ids.indexOf(initialId).coerceAtLeast(0)
