package cn.tonglu.app.ui.community

import androidx.annotation.Keep
import kotlin.math.floor

@Keep
internal enum class CommunityPostLayout(val wireName: String, val hasCover: Boolean = false) {
    Grid("grid"),
    Cover("cover", hasCover = true),
    Article("article"),
    ArticleCover("article-cover", hasCover = true),
}

internal const val WALL_CATEGORY = "WALL"

internal class ComposerState(
    body: String,
    photoCount: Int,
    boardId: String? = null,
    category: String = WALL_CATEGORY,
    legacy: Boolean = false,
) {
    val boardId = boardId.takeUnless { legacy }
    val category = if (legacy || boardId != null) category else WALL_CATEGORY
    val canPublish = body.isNotBlank() || photoCount > 0
    val layout = dynamicPostLayout(photoCount)
}

internal fun dynamicPostLayout(photoCount: Int) =
    if (photoCount == 1) CommunityPostLayout.Cover else CommunityPostLayout.Grid

internal fun composerPhotoIndex(x: Float, y: Float, pitch: Float, count: Int): Int {
    val column = floor(x / pitch).toInt()
    val row = floor(y / pitch).toInt()
    val index = row * 3 + column
    return if (column in 0..2 && index in 0 until count) index else -1
}
