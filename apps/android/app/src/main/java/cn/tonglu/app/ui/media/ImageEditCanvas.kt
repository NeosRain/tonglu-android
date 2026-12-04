package cn.tonglu.app.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as NativeCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal enum class ImageEditTool { Draw, Text, Mosaic }

internal sealed interface ImageMark {
    data class Stroke(val points: List<Offset>, val width: Float, val color: Int?) : ImageMark
    data class Label(
        val bitmap: Bitmap, val center: Offset, val scale: Float = 1f, val rotation: Float = 0f,
    ) : ImageMark
}

internal data class ImageEditDocument(val bitmap: Bitmap, val marks: List<ImageMark> = emptyList()) {
    val width get() = bitmap.width
    val height get() = bitmap.height

    fun replaceLabel(index: Int, label: ImageMark.Label): ImageEditDocument =
        copy(marks = marks.toMutableList().apply { set(index, label) })
}

@Composable
internal fun ImageEditCanvas(
    document: ImageEditDocument,
    tool: ImageEditTool,
    color: Int,
    enabled: Boolean,
    onEdit: (ImageEditDocument) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(document)
    val commit by rememberUpdatedState(onEdit)
    val painter = remember(document.bitmap) { ImageEditPainter(document.bitmap) }
    var stroke by remember { mutableStateOf<ImageMark.Stroke?>(null) }
    var movingLabel by remember { mutableStateOf<Pair<Int, ImageMark.Label>?>(null) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val scale = minOf(maxWidth.value / document.width, maxHeight.value / document.height)
        Canvas(Modifier.size((document.width * scale).dp, (document.height * scale).dp)
            .pointerInput(tool, color, enabled, document.bitmap) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown()
                val image = current
                val start = down.position.toImagePoint(size, image)
                if (tool == ImageEditTool.Text) {
                    val index = image.marks.indexOfLast { it is ImageMark.Label && it.contains(start) }
                    if (index < 0) return@awaitEachGesture
                    var label = image.marks[index] as ImageMark.Label
                    down.consume()
                    try {
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                            val pan = event.calculatePan().toImagePoint(size, image)
                            label = label.copy(
                                center = Offset(
                                    (label.center.x + pan.x).coerceIn(0f, image.width.toFloat()),
                                    (label.center.y + pan.y).coerceIn(0f, image.height.toFloat()),
                                ),
                                scale = (label.scale * event.calculateZoom()).coerceIn(.3f, 5f),
                                rotation = label.rotation + event.calculateRotation(),
                            )
                            movingLabel = index to label
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                        commit(image.replaceLabel(index, label))
                    } finally {
                        movingLabel = null
                    }
                } else {
                    down.consume()
                    val mosaic = tool == ImageEditTool.Mosaic
                    val brushWidth = minOf(image.width, image.height) * if (mosaic) .08f else .012f
                    var mark = ImageMark.Stroke(listOf(start), brushWidth, color.takeUnless { mosaic })
                    stroke = mark
                    try {
                        do {
                            val event = awaitPointerEvent()
                            val point = event.changes.first { it.id == down.id }
                            if (point.isConsumed) return@awaitEachGesture
                            if (point.position != point.previousPosition) {
                                mark = mark.copy(points = mark.points + point.position.toImagePoint(size, image))
                                stroke = mark
                            }
                            point.consume()
                        } while (point.pressed)
                        commit(image.copy(marks = image.marks + mark))
                    } finally {
                        stroke = null
                    }
                }
            }
        }) {
            val move = movingLabel
            val preview = if (move == null) document else document.replaceLabel(move.first, move.second)
            drawIntoCanvas { composeCanvas ->
                val canvas = composeCanvas.nativeCanvas
                val checkpoint = canvas.save()
                canvas.scale(size.width / document.width, size.height / document.height)
                canvas.clipRect(0f, 0f, document.width.toFloat(), document.height.toFloat())
                painter.draw(canvas, preview.marks, stroke)
                canvas.restoreToCount(checkpoint)
            }
        }
    }
}

private fun Offset.toImagePoint(view: IntSize, image: ImageEditDocument) =
    Offset(x * image.width / view.width, y * image.height / view.height)

private fun ImageMark.Label.contains(point: Offset): Boolean {
    val delta = point - center
    val angle = Math.toRadians(-rotation.toDouble())
    val x = (delta.x * cos(angle) - delta.y * sin(angle)) / scale
    val y = (delta.x * sin(angle) + delta.y * cos(angle)) / scale
    return abs(x) <= bitmap.width / 2.0 && abs(y) <= bitmap.height / 2.0
}

internal fun ImageEditDocument.render(): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
        ImageEditPainter(bitmap).draw(NativeCanvas(it), marks)
    }

private class ImageEditPainter(private val source: Bitmap) {
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val sourceBounds = RectF(0f, 0f, source.width.toFloat(), source.height.toFloat())
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val mosaic by lazy {
        val cell = (minOf(source.width, source.height) / 36).coerceAtLeast(6)
        val pixels = Bitmap.createBitmap((source.width / cell).coerceAtLeast(1),
            (source.height / cell).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        NativeCanvas(pixels).apply {
            drawColor(android.graphics.Color.BLACK)
            scale(pixels.width.toFloat() / source.width, pixels.height.toFloat() / source.height)
            drawBitmap(source, null, sourceBounds, null)
        }
        BitmapShader(pixels, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(source.width.toFloat() / pixels.width, source.height.toFloat() / pixels.height) })
        }
    }

    fun draw(canvas: NativeCanvas, marks: List<ImageMark>, pending: ImageMark.Stroke? = null) {
        canvas.drawColor(android.graphics.Color.BLACK)
        canvas.drawBitmap(source, null, sourceBounds, bitmapPaint)
        marks.forEach { mark ->
            when (mark) {
                is ImageMark.Stroke -> drawStroke(canvas, mark)
                is ImageMark.Label -> drawLabel(canvas, mark)
            }
        }
        pending?.let { drawStroke(canvas, it) }
    }

    private fun drawLabel(canvas: NativeCanvas, label: ImageMark.Label) {
        val checkpoint = canvas.save()
        canvas.translate(label.center.x, label.center.y)
        canvas.rotate(label.rotation)
        canvas.scale(label.scale, label.scale)
        val halfWidth = label.bitmap.width / 2f
        val halfHeight = label.bitmap.height / 2f
        canvas.drawBitmap(label.bitmap, null, RectF(-halfWidth, -halfHeight, halfWidth, halfHeight), bitmapPaint)
        canvas.restoreToCount(checkpoint)
    }

    private fun drawStroke(canvas: NativeCanvas, stroke: ImageMark.Stroke) {
        val first = stroke.points.first()
        brush.shader = if (stroke.color == null) mosaic else null
        brush.color = stroke.color ?: android.graphics.Color.BLACK
        brush.strokeWidth = stroke.width
        if (stroke.points.size == 1) {
            brush.style = Paint.Style.FILL
            canvas.drawCircle(first.x, first.y, stroke.width / 2f, brush)
        } else {
            brush.style = Paint.Style.STROKE
            val path = Path().apply {
                moveTo(first.x, first.y)
                stroke.points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            canvas.drawPath(path, brush)
        }
    }
}
