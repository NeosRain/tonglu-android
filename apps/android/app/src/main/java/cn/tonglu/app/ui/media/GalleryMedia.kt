package cn.tonglu.app.ui.media

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore.Images.Media
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class GalleryAlbum(val bucket: String?, val label: String)
internal data class GalleryPhoto(val image: SelectedImage, val dateAdded: Long?, val rowId: Long)

internal const val GALLERY_PAGE_SIZE = 96

internal suspend fun ContentResolver.galleryAlbums(): List<GalleryAlbum> = withContext(Dispatchers.IO) {
    val albums = mutableMapOf<String, String>()
    val projection = arrayOf(Media.BUCKET_ID, Media.BUCKET_DISPLAY_NAME)
    val cursor = query(Media.EXTERNAL_CONTENT_URI, projection, null, null, null)
        ?: throw IOException("无法读取相册")
    cursor.use {
        while (it.moveToNext()) {
            val bucket = it.getString(0) ?: continue
            albums.putIfAbsent(bucket, it.getString(1) ?: "未命名相册")
        }
    }
    albums.entries.sortedBy { it.value }.map { GalleryAlbum(it.key, it.value) }
}

internal suspend fun ContentResolver.galleryPhotos(
    album: GalleryAlbum,
    after: GalleryPhoto?,
): List<GalleryPhoto> = withContext(Dispatchers.IO) {
    val filters = mutableListOf<String>()
    val arguments = mutableListOf<String>()
    album.bucket?.let {
        filters += "${Media.BUCKET_ID} = ?"
        arguments += it
    }
    if (after != null) {
        val date = after.dateAdded
        if (date == null) {
            filters += "${Media.DATE_ADDED} IS NULL AND ${Media._ID} < ?"
        } else {
            filters += "(${Media.DATE_ADDED} < ? OR (${Media.DATE_ADDED} = ? AND ${Media._ID} < ?) OR ${Media.DATE_ADDED} IS NULL)"
            arguments += date.toString()
            arguments += date.toString()
        }
        arguments += after.rowId.toString()
    }
    val projection = arrayOf(Media._ID, Media.DATE_ADDED)
    val selection = filters.joinToString(" AND ").ifEmpty { null }
    val args = arguments.toTypedArray()
    val sort = "${Media.DATE_ADDED} DESC, ${Media._ID} DESC"
    val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sort)
            putInt(ContentResolver.QUERY_ARG_LIMIT, GALLERY_PAGE_SIZE)
        }
        query(Media.EXTERNAL_CONTENT_URI, projection, query, null)
    } else query(Media.EXTERNAL_CONTENT_URI, projection, selection, args, sort)
    cursor?.use {
        buildList {
            while (size < GALLERY_PAGE_SIZE && it.moveToNext()) {
                val id = it.getLong(0)
                val uri = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id)
                add(GalleryPhoto(SelectedImage(uri.toString(), uri), if (it.isNull(1)) null else it.getLong(1), id))
            }
        }
    } ?: throw IOException("无法读取照片")
}
