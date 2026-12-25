package cn.tonglu.app.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

private const val SIZE = 132
private const val STROKE = 14f

/** 岛左侧的小圆环：从 12 点方向顺时针走，中间是场景图标。 */
internal fun islandRing(context: Context, @DrawableRes icon: Int, percent: Int, color: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val inset = STROKE / 2 + 1
    val bounds = RectF(inset, inset, SIZE - inset, SIZE - inset)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = STROKE
        strokeCap = Paint.Cap.ROUND
        this.color = (color and 0xFFFFFF) or 0x4D000000
    }
    canvas.drawOval(bounds, paint)
    paint.color = color
    if (percent > 0) canvas.drawArc(bounds, -90f, percent.coerceAtMost(100) * 3.6f, false, paint)
    ContextCompat.getDrawable(context, icon)?.run {
        setBounds(SIZE * 27 / 100, SIZE * 27 / 100, SIZE * 73 / 100, SIZE * 73 / 100)
        draw(canvas)
    }
    return bitmap
}
