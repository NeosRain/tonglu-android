package cn.tonglu.app.ui.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import cn.tonglu.app.data.storage.ImageEditCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** A draft may outlive both the picker grant and the app's cache. */
internal class DraftImageFiles(private val context: Context, draftId: String) {
    private val directory = File(context.filesDir, "community-draft-images/${UUID.fromString(draftId)}")

    suspend fun keep(uri: Uri): Uri {
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return uri
        } catch (failure: SecurityException) {
            Log.d("CommunityDraft", "选图仅提供临时授权，复制到应用私有目录")
        }
        return write(".image") { target -> copyDraftImage(context, uri, target) }
    }

    suspend fun keepEdit(jpeg: File): Uri = write(".jpg") { target ->
        if (jpeg.length() !in 1L..DRAFT_IMAGE_MAX_BYTES.toLong()) throw IOException("编辑结果超出图片大小限制")
        jpeg.copyTo(target)
    }

    suspend fun keepPicked(image: PickedImage): Uri =
        if (image.uri == image.source) keep(image.source) else keepEdit(File(checkNotNull(image.uri.path)))

    fun prune(keep: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (Uri.fromFile(file).toString() !in keep) remove(file)
        }
        if (keep.isEmpty()) directory.delete()
    }

    private suspend fun write(suffix: String, content: suspend (File) -> Unit): Uri {
        val file = File(directory, "${UUID.randomUUID()}$suffix")
        var completed = false
        try {
            withContext(Dispatchers.IO) {
                ensureImageDirectory(directory)
                content(file)
            }
            completed = true
            return Uri.fromFile(file)
        } finally {
            if (!completed) remove(file)
        }
    }
}

internal suspend fun <T> withTemporaryEditFiles(directory: File, write: suspend (() -> File) -> T): T = ImageEditCache.use {
    val files = mutableListOf<File>()
    try {
        withContext(Dispatchers.IO) { ensureImageDirectory(directory) }
        write { File(directory, "${UUID.randomUUID()}.jpg").also(files::add) }
    } finally {
        files.forEach(::remove)
    }
}

private fun ensureImageDirectory(directory: File) {
    if (!directory.mkdirs() && !directory.isDirectory) throw IOException("无法创建图片目录")
}

private fun remove(file: File) {
    if (!file.delete() && file.exists()) Log.w("CommunityDraft", "无法清理图片文件")
}

internal const val DRAFT_IMAGE_MAX_BYTES = 12 * 1024 * 1024

internal suspend fun copyDraftImage(context: Context, uri: Uri, target: File) {
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选图片")
    input.use {
        target.outputStream().use { output ->
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count == -1) break
                total += count
                if (total > DRAFT_IMAGE_MAX_BYTES) throw IOException("原图片超过12MB，请先缩小图片")
                output.write(buffer, 0, count)
            }
            if (total == 0) throw IOException("所选图片为空")
        }
    }
}
