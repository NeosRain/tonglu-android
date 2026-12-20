package cn.tonglu.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

internal data class WidgetBackgroundSize(val width: Int, val height: Int)

/** 按部件格数取宽高比，并把长边限制在屏幕宽度内。 */
internal fun widgetBackgroundSize(columns: Int, rows: Int, screenWidthPx: Int): WidgetBackgroundSize {
    val cols = columns.coerceAtLeast(1)
    val rws = rows.coerceAtLeast(1)
    val maxSide = screenWidthPx.coerceAtLeast(1)
    val aspect = cols.toDouble() / rws.toDouble()
    return if (aspect >= 1.0) {
        WidgetBackgroundSize(maxSide, maxOf(1, (maxSide / aspect).roundToInt()))
    } else {
        WidgetBackgroundSize(maxOf(1, (maxSide * aspect).roundToInt()), maxSide)
    }
}

internal fun WidgetBackgroundPreset.gradientColors(): List<Int> = when (this) {
    WidgetBackgroundPreset.Blue -> listOf(0xFF1D4ED8.toInt(), 0xFF3B82F6.toInt(), 0xFF60A5FA.toInt())
    WidgetBackgroundPreset.Orange -> listOf(0xFFC2410C.toInt(), 0xFFF97316.toInt(), 0xFFFBBF24.toInt())
    WidgetBackgroundPreset.Green -> listOf(0xFF15803D.toInt(), 0xFF22C55E.toInt(), 0xFF4ADE80.toInt())
}

internal object WidgetBackgroundFiles {
    private const val FOLDER = "widget-bg"

    private fun folder(context: Context) = File(context.filesDir, FOLDER)
    fun targetFile(context: Context, kind: String) = File(folder(context), "$kind.webp")
    fun sourceFile(context: Context, kind: String) = File(folder(context), "$kind-source.webp")

    fun deleteSource(context: Context, kind: String) {
        val file = sourceFile(context, kind)
        if (file.exists() && !file.delete()) throw IOException("背景源图清理失败")
    }

    fun delete(context: Context, kind: String) {
        for (file in listOf(targetFile(context, kind), sourceFile(context, kind))) {
            if (file.exists() && !file.delete()) throw IOException("背景图片清理失败")
        }
    }

    fun writeWebp(file: File, bitmap: Bitmap) {
        val parent = file.parentFile ?: throw IOException("背景目录不可用")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("无法创建背景目录")
        val temporary = File(parent, "${file.name}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                if (!bitmap.compress(webpFormat(), 90, output)) throw IOException("背景图片压缩失败")
                output.fd.sync()
            }
            if (file.exists() && !file.delete()) throw IOException("旧背景图片清理失败")
            if (!temporary.renameTo(file)) throw IOException("背景图片写入失败")
        } catch (error: Exception) {
            if (temporary.exists() && !temporary.delete()) Log.w("WidgetBackground", "临时背景图清理失败")
            throw error
        }
    }

    @Suppress("DEPRECATION")
    private fun webpFormat() = if (Build.VERSION.SDK_INT >= 30) {
        Bitmap.CompressFormat.WEBP_LOSSY
    } else {
        Bitmap.CompressFormat.WEBP
    }
}

internal object WidgetBackgroundRenderer {
    fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                if (info.size.width.toLong() * info.size.height > 80_000_000L) throw IOException("图片尺寸过大")
                val scale = (1920f / max(info.size.width, info.size.height)).coerceAtMost(1f)
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).roundToInt()),
                    max(1, (info.size.height * scale).roundToInt()),
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IOException("无法读取所选图片")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
            bounds.outWidth.toLong() * bounds.outHeight > 80_000_000L
        ) throw IOException("图片格式或尺寸不支持")
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > 1920) inSampleSize *= 2
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IOException("图片解码失败")
    }

    fun decodeFile(file: File): Bitmap {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        return BitmapFactory.decodeFile(file.absolutePath, options) ?: throw IOException("背景图文件无法解码")
    }

    fun loadBaked(context: Context, kind: String, style: WidgetAppearance): Bitmap {
        val file = style.imageFile?.let(::File)?.takeIf { it.isFile }
            ?: WidgetBackgroundFiles.targetFile(context, kind)
        if (!file.isFile) throw IOException("找不到小组件背景图")
        return decodeFile(file)
    }

    fun presetSource(preset: WidgetBackgroundPreset, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                preset.gradientColors().toIntArray(), null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        return bitmap
    }

    fun bake(
        source: Bitmap,
        width: Int,
        height: Int,
        darkenPercent: Int,
        blurPercent: Int,
        density: Float,
    ): Bitmap {
        val cropped = centerCrop(source, width, height)
        val blurred = if (Build.VERSION.SDK_INT >= 31 && blurPercent > 0) {
            blur(cropped, blurRadius(blurPercent, width, density))
        } else {
            cropped
        }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(blurred, 0f, 0f, null)
        val darken = darkenPercent.coerceIn(0, 70) / 100f
        if (darken > 0f) canvas.drawColor(Color.argb((darken * 255f).roundToInt(), 0, 0, 0))
        if (cropped !== source) cropped.recycle()
        if (blurred !== cropped) blurred.recycle()
        return result
    }

    fun preview(context: Context, kind: WidgetKind, appearance: WidgetAppearance, pendingImage: Uri?): Bitmap? {
        if (appearance.backgroundMode != WidgetBackgroundMode.Image) return null
        val metrics = context.resources.displayMetrics
        val size = widgetBackgroundSize(kind.columns, kind.rows, metrics.widthPixels.coerceAtMost(720))
        var decoded: Bitmap? = null
        var generated: Bitmap? = null
        try {
            val raw = when {
                pendingImage != null -> decode(context, pendingImage).also { decoded = it }
                appearance.imagePicked -> {
                    val source = WidgetBackgroundFiles.sourceFile(context, kind.name)
                    val file = when {
                        source.isFile -> source
                        appearance.imageFile?.let(::File)?.isFile == true -> File(appearance.imageFile)
                        else -> WidgetBackgroundFiles.targetFile(context, kind.name).takeIf { it.isFile }
                    }
                    if (file != null) {
                        decodeFile(file).also { decoded = it }
                    } else {
                        Log.w("WidgetBackground", "找不到已选背景图，预览改用预设")
                        presetSource(appearance.preset, size.width, size.height).also { generated = it }
                    }
                }
                else -> presetSource(appearance.preset, size.width, size.height).also { generated = it }
            }
            return bake(raw, size.width, size.height, appearance.darkenPercent, appearance.blurPercent, metrics.density)
        } finally {
            decoded?.recycle()
            generated?.recycle()
        }
    }

    private fun centerCrop(source: Bitmap, width: Int, height: Int): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val sourceAspect = source.width.toFloat() / source.height
        val targetAspect = width.toFloat() / height
        val src = if (sourceAspect > targetAspect) {
            val cropWidth = source.height * targetAspect
            val left = ((source.width - cropWidth) / 2f).roundToInt()
            Rect(left, 0, left + cropWidth.roundToInt(), source.height)
        } else {
            val cropHeight = source.width / targetAspect
            val top = ((source.height - cropHeight) / 2f).roundToInt()
            Rect(0, top, source.width, top + cropHeight.roundToInt())
        }
        canvas.drawBitmap(
            source,
            src,
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        return output
    }

    private fun blurRadius(percent: Int, width: Int, density: Float): Float =
        (percent.coerceIn(0, 100) / 100f) * max(1f, width * 0.04f * density.coerceAtLeast(1f))

    @RequiresApi(Build.VERSION_CODES.S)
    private fun blur(source: Bitmap, radius: Float): Bitmap {
        val width = source.width
        val height = source.height
        val node = RenderNode("widget-background-blur")
        val renderer = HardwareRenderer()
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1)
        try {
            renderer.setContentRoot(node)
            node.setPosition(0, 0, width, height)
            val recording = node.beginRecording(width, height)
            recording.drawBitmap(source, 0f, 0f, null)
            node.endRecording()
            node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
            renderer.setSurface(reader.surface)
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireLatestImage() ?: throw IOException("背景模糊失败")
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                val row = ByteArray(width * pixelStride)
                val pixels = IntArray(width)
                val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                for (y in 0 until height) {
                    buffer.position(y * rowStride)
                    buffer.get(row, 0, row.size)
                    for (x in 0 until width) {
                        val offset = x * pixelStride
                        val r = row[offset].toInt() and 0xFF
                        val g = row[offset + 1].toInt() and 0xFF
                        val b = row[offset + 2].toInt() and 0xFF
                        val a = row[offset + 3].toInt() and 0xFF
                        pixels[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    result.setPixels(pixels, 0, width, 0, y, width, 1)
                }
                return result
            } finally {
                image.close()
            }
        } finally {
            renderer.destroy()
            node.discardDisplayList()
            reader.close()
        }
    }
}

/** 落盘、烘焙后再交给调用方保存外观；只改了圆角等不影响图片的参数时直接复用现有文件。 */
internal fun prepareWidgetBackground(
    context: Context,
    kind: WidgetKind,
    previous: WidgetAppearance,
    next: WidgetAppearance,
    pickedUri: Uri? = null,
): WidgetAppearance {
    val safe = next.normalized()
    if (safe.backgroundMode != WidgetBackgroundMode.Image) return safe
    val target = WidgetBackgroundFiles.targetFile(context, kind.name)
    val source = WidgetBackgroundFiles.sourceFile(context, kind.name)
    val unchanged = pickedUri == null &&
        previous.backgroundMode == WidgetBackgroundMode.Image &&
        previous.imagePicked == safe.imagePicked &&
        previous.preset == safe.preset &&
        previous.darkenPercent == safe.darkenPercent &&
        previous.blurPercent == safe.blurPercent &&
        previous.imageFile == safe.imageFile &&
        target.isFile &&
        (!safe.imagePicked || source.isFile)
    if (unchanged) return safe
    val metrics = context.resources.displayMetrics
    val size = widgetBackgroundSize(kind.columns, kind.rows, metrics.widthPixels)
    var decoded: Bitmap? = null
    var generated: Bitmap? = null
    try {
        val raw = when {
            pickedUri != null -> WidgetBackgroundRenderer.decode(context, pickedUri).also { decoded = it }
            safe.imagePicked -> {
                if (!source.isFile) throw IOException("找不到背景原图，请重新选择")
                WidgetBackgroundRenderer.decodeFile(source).also { decoded = it }
            }
            else -> WidgetBackgroundRenderer.presetSource(safe.preset, size.width, size.height).also { generated = it }
        }
        if (pickedUri != null) WidgetBackgroundFiles.writeWebp(source, raw)
        val baked = WidgetBackgroundRenderer.bake(
            raw, size.width, size.height, safe.darkenPercent, safe.blurPercent, metrics.density,
        )
        try {
            WidgetBackgroundFiles.writeWebp(target, baked)
        } finally {
            baked.recycle()
        }
        if (!safe.imagePicked) WidgetBackgroundFiles.deleteSource(context, kind.name)
    } finally {
        decoded?.recycle()
        generated?.recycle()
    }
    return safe.copy(imageFile = target.absolutePath, imageRevision = previous.imageRevision + 1)
}
