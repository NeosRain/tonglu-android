package cn.tonglu.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.startup.StartupDurationMs
import cn.tonglu.app.ui.startup.StartupWordmarkInitialScale
import cn.tonglu.app.ui.startup.drawStartupCap
import cn.tonglu.app.ui.startup.startupCapFrame
import cn.tonglu.app.ui.startup.startupWordmarkFraction

@Composable
internal fun StartupScreen(
    elapsedMs: () -> Int,
    modifier: Modifier = Modifier,
    systemHandoff: Boolean = false,
    background: Color = AppColors.Accent,
) {
    val ink = headerForeground(background)
    val systemBackground = if (systemHandoff) colorResource(R.color.pinggai_splash_background) else background
    val lightIcons = ink == Color.White
    ThemeSystemBars(dark = lightIcons, lightStatusIcons = lightIcons)
    Box(modifier.fillMaxSize().background(background)) {
        if (systemHandoff && systemBackground != background) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = 1f - startupWordmarkFraction(elapsedMs())
            }.background(systemBackground))
        }
        Box(Modifier.align(Alignment.Center).size(170.dp, 100.dp)) {
            val mark = painterResource(R.drawable.ic_startup_wordmark)
            Box(
                if (systemHandoff) Modifier.matchParentSize().graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                } else Modifier.matchParentSize(),
            ) {
                if (systemHandoff) {
                    Image(
                        mark,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(headerForeground(systemBackground)),
                        modifier = Modifier.matchParentSize().graphicsLayer {
                            alpha = 1f - startupWordmarkFraction(elapsedMs())
                            scaleX = StartupWordmarkInitialScale
                            scaleY = scaleX
                        },
                    )
                }
                Image(
                    mark,
                    contentDescription = stringResource(R.string.app_name),
                    colorFilter = ColorFilter.tint(ink),
                    modifier = Modifier.matchParentSize().graphicsLayer {
                        val fraction = startupWordmarkFraction(elapsedMs())
                        alpha = fraction
                        scaleX = StartupWordmarkInitialScale + (1f - StartupWordmarkInitialScale) * fraction
                        scaleY = scaleX
                        // 两层不透明度互补，交叠处保持实色，退场时避免字标闪暗。
                        if (systemHandoff) blendMode = BlendMode.Plus
                    },
                )
            }
            val yellow = colorResource(R.color.pinggai_splash_dot)
            Canvas(Modifier.matchParentSize()) {
                val time = elapsedMs()
                if (time < StartupDurationMs) {
                    startupCapFrame(time)?.let { drawStartupCap(it, yellow) }
                }
            }
            Image(
                painterResource(R.drawable.ic_startup_dot),
                contentDescription = null,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    alpha = if (elapsedMs() >= StartupDurationMs) 1f else 0f
                },
            )
        }
        Text(
            stringResource(R.string.startup_disclaimer),
            color = ink,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding()
                .padding(24.dp).graphicsLayer {
                    alpha = if (systemHandoff) startupWordmarkFraction(elapsedMs()) else 1f
                },
        )
    }
}
