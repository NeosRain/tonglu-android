package cn.tonglu.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors

/**
 * 全 App 统一的圆形返回钮：柔和投影 + 顶部受光的细描边 + 上半部高光，
 * 图标用细 iOS 式箭头，按下时轻微回弹缩放。
 */
@Composable
internal fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(R.string.navigate_back),
    tint: Color = AppColors.TextPrimary,
    fill: Color = AppColors.SurfaceOpaque,
) {
    val ink = if (enabled) tint else tint.copy(alpha = tint.alpha * .38f)
    val light = fill.luminance() > .5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .9f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "backPress",
    )
    val rim = remember(light, ink) {
        Brush.verticalGradient(
            if (light) listOf(Color.White.copy(alpha = .95f), ink.copy(alpha = ink.alpha * .10f))
            else listOf(Color.White.copy(alpha = .22f), Color.White.copy(alpha = .04f)),
        )
    }
    val sheen = remember(light) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (light) .55f else .10f),
            .55f to Color.White.copy(alpha = 0f),
        )
    }
    IconButton(onClick = onClick, modifier = modifier.size(48.dp), enabled = enabled, interactionSource = interaction) {
        Box(
            Modifier.size(40.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(
                    elevation = if (light) 6.dp else 2.dp, shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = .10f), spotColor = Color.Black.copy(alpha = .18f),
                )
                .background(fill, CircleShape)
                .background(sheen, CircleShape)
                .border(.8.dp, rim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // ArrowBackIos 的笔画重心偏右，往右挪 2dp 视觉居中。
            Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, contentDescription,
                Modifier.size(18.dp).offset(x = 2.dp), tint = ink)
        }
    }
}
