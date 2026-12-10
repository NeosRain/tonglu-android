package cn.tonglu.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** 从内容层顶端渐显至顶栏下沿 [top] 以下 24dp。采样用的 layerBackdrop 接在此修饰符之后。 */
internal fun Modifier.topEdgeFade(top: Dp): Modifier =
    if (top <= 0.dp) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val mask = topEdgeFadeBrush(top)
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }

internal fun Density.topEdgeFadeBrush(top: Dp): Brush = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black), startY = 0f, endY = (top + 24.dp).toPx(),
)

@Composable
internal fun Modifier.glassTopEdgeFade(top: Dp): Modifier =
    if (LocalGlassNavigationEnabled.current) topEdgeFade(top) else this

/** 先量固定控件，把其底边交给铺满屏幕的滚动层用于内边距和渐隐。 */
@Composable
internal fun TopEdgeContentLayout(
    underlap: Boolean,
    header: @Composable () -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val controls = subcompose("header", header).single().measure(constraints.copy(minHeight = 0))
        val feedOffset = if (underlap) 0 else controls.height
        val feed = subcompose("feed") {
            Box(Modifier.fillMaxSize()) { content(if (underlap) controls.height.toDp() else 0.dp) }
        }.single().measure(constraints.offset(vertical = -feedOffset))
        layout(feed.width, feed.height + feedOffset) {
            feed.placeRelative(0, feedOffset)
            controls.placeRelative(0, 0)
        }
    }
}
