package cn.tonglu.app.data.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.max

internal enum class BackgroundImageSlot(val directory: String, val key: String) {
    Theme("theme_wallpaper", "theme_wallpaper_file"),
    Timetable("timetable_bg", "timetable_bg_file"),
}

/** 相册图片缩小、校正方向后保存为应用私有 JPEG，偏好设置仅记录文件名。 */
internal class BackgroundImageStore(private val context: Context, slot: BackgroundImageSlot) {
    private val prefs = context.getSharedPreferences("tonglu_settings", Context.MODE_PRIVATE)
    private val files = BackgroundImageFiles(
        File(context.filesDir, slot.directory),
        readName = { prefs.all[slot.key] as? String },
        writeName = { name ->
            val previous = prefs.all[slot.key] as? String
            val saved = prefs.edit().putString(slot.key, name).commit()
            if (!saved) prefs.edit().putString(slot.key, previous).apply()
            saved
        },
    )

    fun read(): File? = files.read()

    fun save(uri: Uri): File {
        val bitmap = decode(uri)
        return try {
            save(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun save(bitmap: Bitmap): File = files.replace(
        writeJpeg = { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) },
        onCleanupFailed = { Log.w("TongluBackground", it) },
    )

    fun remove(): String? = files.remove()

    /** 相册 Uri → 方向已校正、尺寸受限的 Bitmap。 */
    fun decode(uri: Uri): Bitmap {
        val mime = context.contentResolver.getType(uri)
        if (mime == "image/gif") throw IOException("壁纸使用静态图片，请选择照片或 PNG")
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                if (info.size.width.toLong() * info.size.height > 80_000_000L) throw IOException("图片尺寸过大")
                val scale = (1920f / max(info.size.width, info.size.height)).coerceAtMost(1f)
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选图片")
        input.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
            bounds.outWidth.toLong() * bounds.outHeight > 80_000_000L
        ) {
            throw IOException("图片格式或尺寸不支持")
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > 1920) inSampleSize *= 2
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IOException("图片解码失败")
        if (mime != "image/jpeg") return decoded
        try {
            val orientation = context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: throw IOException("无法读取照片方向")
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
                else -> return decoded
            }
            val corrected = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (corrected !== decoded) decoded.recycle()
            return corrected
        } catch (error: Exception) {
            decoded.recycle()
            throw error
        }
    }

}

/** 先完整写入图片，再切换记录，最后清理旧文件。 */
internal class BackgroundImageFiles(
    private val folder: File,
    private val readName: () -> String?,
    private val writeName: (String?) -> Boolean,
) {
    fun read(): File? {
        val name = readName() ?: return null
        val file = if (namePattern.matches(name)) File(folder, name).takeIf { it.isFile } else null
        if (file == null && !writeName(null)) throw IOException("无法清理无效的背景记录")
        return file
    }

    fun replace(writeJpeg: (FileOutputStream) -> Boolean, onCleanupFailed: (String) -> Unit): File {
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("无法创建背景目录")
        val old = read()
        val target = File(folder, "${UUID.randomUUID()}.jpg")
        try {
            FileOutputStream(target).use { output ->
                if (!writeJpeg(output)) throw IOException("图片压缩失败")
                output.fd.sync()
            }
            if (!writeName(target.name)) throw IOException("背景记录未保存")
        } catch (error: Exception) {
            if (target.exists() && !target.delete()) onCleanupFailed("未完成背景图清理失败")
            throw error
        }
        if (old != null && !old.delete()) onCleanupFailed("旧背景图清理失败")
        return target
    }

    fun remove(): String? {
        val old = read()
        if (!writeName(null)) throw IOException("背景设置未移除")
        return if (old != null && old.exists() && !old.delete()) "背景已移除，但旧图片清理失败" else null
    }

    private companion object {
        val namePattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")
    }
}
