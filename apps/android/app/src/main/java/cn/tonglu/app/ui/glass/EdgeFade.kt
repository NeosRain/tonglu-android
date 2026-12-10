package cn.tonglu.app.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** [top] 是状态栏或顶栏下沿在内容层里的位置。下沿之下 [feather] 内渐显。 */
internal fun Modifier.topEdgeFade(top: Dp, feather: Dp = 24.dp): Modifier =
    if (top <= 0.dp) this else drawTopEdgeFade(top, feather)

/** 滚动视口紧接在固定顶栏下方时，下沿在视口内的坐标为零。 */
@Composable
internal fun Modifier.glassViewportTopEdgeFade(feather: Dp = 24.dp): Modifier =
    if (LocalGlassNavigationEnabled.current) drawTopEdgeFade(0.dp, feather) else this

@Composable
internal fun Modifier.glassTopEdgeFade(top: Dp): Modifier =
    if (LocalGlassNavigationEnabled.current) topEdgeFade(top) else this

private fun Modifier.drawTopEdgeFade(top: Dp, feather: Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val start = top.toPx()
            val mask = Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black), startY = start, endY = start + feather.toPx(),
            )
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }
