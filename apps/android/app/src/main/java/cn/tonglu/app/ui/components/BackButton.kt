package cn.tonglu.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.LocalGlassBaseBackdrop
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.theme.ThemeAccent
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls

internal object BackArrow {
    val points = listOf(Offset(14.6f, 6.8f), Offset(9.4f, 12f), Offset(14.6f, 17.2f))

    fun inkCenter() = Offset(
        (points.minOf { it.x } + points.maxOf { it.x }) / 2,
        (points.minOf { it.y } + points.maxOf { it.y }) / 2,
    )
}

@Composable
internal fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(R.string.navigate_back),
) {
    val ink = AppColors.TextPrimary.copy(alpha = if (enabled) 1f else .38f)
    val dark = AppTheme.darkState
    val warm = !dark && ThemeAccent.palette == AppPalette.Persimmon
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .9f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "backPress",
    )
    val rim = remember(dark, warm) {
        Brush.linearGradient(when {
            dark -> listOf(Color(0x66FFFFFF), Color(0x5522D3EE))
            warm -> listOf(Color(0xF0FFFFFF), Color(0x88DFD2BE))
            else -> listOf(Color(0xE0FFFFFF), Color(0x66BFD4F2), Color(0xB3FFFFFF))
        })
    }
    val backdrop = LocalGlassBaseBackdrop.current
    val sample = if (backdrop != null && LocalGlassNavigationEnabled.current) {
        Modifier.drawBackdrop(
            backdrop = backdrop, shape = { CircleShape },
            effects = {
                if (!dark && !warm) colorControls(saturation = 1.9f)
                blur(GlassTokens.TopBarBlurDp.dp.toPx())
            },
            highlight = null, shadow = null,
        )
    } else Modifier
    IconButton(onClick = onClick, modifier = modifier.size(48.dp), enabled = enabled, interactionSource = interaction) {
        Box(
            Modifier.size(GlassTokens.TopControlDp.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(if (warm) 3.dp else 4.dp, CircleShape)
                .then(sample)
                .drawWithCache {
                    val stops = when {
                        dark -> arrayOf(0f to Color(0x47FFFFFF), .54f to Color(0xAD1A2030), 1f to Color(0x426941FF))
                        warm -> arrayOf(0f to Color(0xF2FFFFFF), .58f to Color(0xADFAF3E8), 1f to Color(0xD9FFFCF6))
                        else -> arrayOf(0f to Color(0xE0FFFFFF), .55f to Color(0x85ECF4FF), 1f to Color(0xBDFFFFFF))
                    }
                    val origin = Offset(size.width * (if (dark) .26f else .28f),
                        size.height * (if (dark) .16f else if (warm) .20f else .18f))
                    val lens = Brush.radialGradient(*stops, center = origin, radius = size.width)
                    onDrawBehind {
                        drawCircle(lens)
                        if (dark) drawArc(Color.White.copy(alpha = .42f), 220f, 100f, false, style = Stroke(1f))
                    }
                }
                .border(1.dp, rim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(18.dp).semantics { this.contentDescription = contentDescription }) {
                val unit = size.width / 24f
                val path = Path().apply {
                    BackArrow.points.forEachIndexed { i, p ->
                        if (i == 0) moveTo(p.x * unit, p.y * unit) else lineTo(p.x * unit, p.y * unit)
                    }
                }
                val width = if (dark) 1.8.dp else if (warm) 2.dp else 1.9.dp
                drawPath(path, ink, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
