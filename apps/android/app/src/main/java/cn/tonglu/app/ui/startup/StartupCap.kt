package cn.tonglu.app.ui.startup

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val CapTeeth = 21
private val capOutline = List(CapTeeth * 4) { index ->
    val angle = 2 * PI * index / (CapTeeth * 4)
    Offset(cos(angle).toFloat(), sin(angle).toFloat())
}

internal fun DrawScope.drawStartupCap(frame: StartupCapFrame, yellow: Color) {
    val dot = frame.dotFraction
    val radius = lerp(StartupCapRadius, StartupDotRadius, dot)
    val rootRadius = lerp(StartupCapRadius * .87f, StartupDotRadius, dot)
    val skirt = Path().apply {
        capOutline.forEachIndexed { index, direction ->
            val edge = if (index % 4 in 1..2) radius else rootRadius
            val x = direction.x * edge
            val y = direction.y * edge
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    val brightness = 1f - frame.backShade
    val cap = yellow.copy(
        red = yellow.red * brightness,
        green = yellow.green * brightness,
        blue = yellow.blue * brightness,
    )
    withTransform({
        scale(size.width / StartupViewportWidth, size.height / StartupViewportHeight, Offset.Zero)
        translate(frame.center.x, frame.center.y)
        scale(frame.scaleX, frame.scaleY, Offset.Zero)
        rotate(frame.rotation, Offset.Zero)
    }) {
        drawPath(skirt, cap)
        val detail = 1f - dot
        drawCircle(lerp(cap, Color.Black, .16f * detail), rootRadius * .91f, Offset.Zero)
        drawCircle(lerp(cap, Color.White, .2f * detail), rootRadius * .82f, Offset.Zero)
    }
}
