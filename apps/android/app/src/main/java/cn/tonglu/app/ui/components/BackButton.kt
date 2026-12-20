package cn.tonglu.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors

/**
 * 返回箭头：照小米 HyperOS 顶栏的返回键 —— 一根细长的「<」，没有圆底、描边和阴影（issue #036）。
 * 坐标在 24×24 网格里，墨迹居中于 (12, 12)。
 */
internal object BackArrow {
    val points = listOf(Offset(15.75f, 4.5f), Offset(8.25f, 12f), Offset(15.75f, 19.5f))

    fun inkCenter() = Offset(
        (points.minOf { it.x } + points.maxOf { it.x }) / 2,
        (points.minOf { it.y } + points.maxOf { it.y }) / 2,
    )

    fun inkHeight() = points.maxOf { it.y } - points.minOf { it.y }
}

@Composable
internal fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(R.string.navigate_back),
    tint: Color = AppColors.TextPrimary,
) {
    val ink = tint.copy(alpha = if (enabled) 1f else .38f)
    // 48dp 触控区，按下只有系统圆形水波，和小米一样
    IconButton(onClick = onClick, modifier = modifier.size(48.dp), enabled = enabled) {
        Canvas(Modifier.size(24.dp).semantics { this.contentDescription = contentDescription }) {
            val unit = size.width / 24f
            val path = Path().apply {
                BackArrow.points.forEachIndexed { i, p ->
                    if (i == 0) moveTo(p.x * unit, p.y * unit) else lineTo(p.x * unit, p.y * unit)
                }
            }
            drawPath(path, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
