package cn.tonglu.app.ui.startup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import cn.tonglu.app.R
import cn.tonglu.app.data.StartupAppearanceStore
import cn.tonglu.app.ui.StartupScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalStartupSplashHandoff = staticCompositionLocalOf { false }

/** 会话恢复后即可播放，同时继续载入本机数据。 */
@Composable
internal fun LaunchAnimationHost(ready: Boolean, owner: String?, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val motionEnabled = remember { startupMotionEnabled() }
    var started by rememberSaveable { mutableStateOf(!motionEnabled) }
    var durationMs by remember { mutableStateOf(if (started || !motionEnabled) 0 else null) }
    var elapsedMs by remember { mutableIntStateOf(0) }

    LaunchedEffect(owner) {
        if (durationMs != null || owner == null) return@LaunchedEffect
        val enabled = withContext(Dispatchers.IO) {
            StartupAppearanceStore(context, owner).isEnabled()
        }
        if (started) return@LaunchedEffect
        durationMs = startupMotionDurationMs(motionEnabled, enabled)
        started = true
    }
    LaunchedEffect(durationMs) {
        val duration = durationMs ?: return@LaunchedEffect
        if (duration == 0) return@LaunchedEffect
        playStartupMotion(duration) { elapsedMs = it }
        durationMs = 0
    }

    val skip = {
        started = true
        durationMs = 0
    }
    val showStatic = durationMs == 0
    BackHandler(enabled = ready && durationMs == StartupDurationMs, onBack = skip)
    if (ready && showStatic) {
        content()
    } else {
        StartupScreen(
            elapsedMs = { if (showStatic) StartupDurationMs else elapsedMs },
            modifier = if (showStatic) Modifier else Modifier.clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.startup_skip_animation),
                onClick = skip,
            ),
            systemHandoff = LocalStartupSplashHandoff.current,
        )
    }
}
