package cn.tonglu.app.ui

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.startup.StartupDurationMs
import cn.tonglu.app.ui.startup.startupMarkScale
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
    val fill = if (systemHandoff) colorResource(R.color.pinggai_splash_background) else background
    val ink = if (systemHandoff) Color.White else headerForeground(fill)
    val lightIcons = ink == Color.White
    ThemeSystemBars(dark = lightIcons, lightStatusIcons = lightIcons)
    Box(modifier.fillMaxSize().background(fill)) {
        Box(Modifier.align(Alignment.Center).size(170.dp, 100.dp)) {
            Image(
                painterResource(R.drawable.ic_startup_wordmark),
                contentDescription = stringResource(R.string.app_name),
                colorFilter = ColorFilter.tint(ink),
                modifier = Modifier.matchParentSize().graphicsLayer {
                    val fraction = startupWordmarkFraction(elapsedMs())
                    alpha = if (systemHandoff) 1f else fraction
                    scaleX = startupMarkScale(systemHandoff, fraction)
                    scaleY = scaleX
                },
            )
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
    }
}
