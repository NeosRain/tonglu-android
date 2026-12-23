package cn.tonglu.app.ui.startup

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.data.StartupAppearanceStore
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.StartupScreen
import cn.tonglu.app.ui.components.SettingsRow
import cn.tonglu.app.ui.components.SettingsSwitchRow
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberOverlayMotion
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「动画与效果」组里的两行。 */
@Composable
internal fun StartupSettingsRows(owner: String) {
    key(owner) { OwnerStartupSettingsRows(owner) }
}

@Composable
private fun OwnerStartupSettingsRows(owner: String) {
    val context = LocalContext.current
    val store = remember(owner) { StartupAppearanceStore(context, owner) }
    val scope = rememberCoroutineScope()
    var checked by remember { mutableStateOf<Boolean?>(null) }
    var saving by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var previewOpen by remember { mutableStateOf(false) }

    LaunchedEffect(store) { checked = withContext(Dispatchers.IO) { store.isEnabled() } }
    SettingsSwitchRow("开屏动画", notice ?: "Android 12 及以上，重新打开 App 时播放",
        checked = checked ?: true, enabled = checked != null && !saving) { enabled ->
        saving = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.setEnabled(enabled) }
                checked = enabled
                notice = null
            } catch (error: IOException) {
                notice = error.message
            } finally {
                saving = false
            }
        }
    }
    SettingsRow("预览开屏动画") { previewOpen = true }
    if (previewOpen) StartupPreview(enabled = checked == true) { previewOpen = false }
}

@Composable
private fun StartupPreview(enabled: Boolean, onClose: () -> Unit) {
    val motion = rememberOverlayMotion(onClose = { OverlayDismissGuard.arm(); onClose() }, predictive = OverlayMotion.enabledState, selfDrag = true)
    val durationMs = remember(enabled) { startupMotionDurationMs(startupMotionEnabled(), enabled) }
    var elapsedMs by remember(durationMs) { mutableIntStateOf(if (durationMs == 0) StartupDurationMs else 0) }
    LaunchedEffect(durationMs) {
        if (durationMs > 0) playStartupMotion(durationMs) { elapsedMs = it }
    }
    Dialog(onDismissRequest = motion::requestClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().overlayMotion(motion, fade = false)) {
            StartupScreen(elapsedMs = { elapsedMs })
            TextButton(onClick = motion::requestClose,
                colors = ButtonDefaults.textButtonColors(containerColor = AppColors.SurfaceOpaque),
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp)) {
                Text("关闭预览", color = AppColors.TextPrimary)
            }
        }
    }
}
