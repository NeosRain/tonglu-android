package cn.tonglu.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

class OriginMotionPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialScene = PreviewScene.entries.firstOrNull { it.argument == intent.getStringExtra("scene") }
        val dark = intent.getStringExtra("theme") == "dark"
        setContent {
            val colors = if (dark) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                    ThemeSystemBars(dark = dark)
                    OriginMotionPreview(initialScene, dark)
                }
            }
        }
    }
}

private enum class PreviewScene(val argument: String, val title: String) {
    Settings("settings", "课表与提醒"),
    Button("button", "记一下"),
    Dialog("dialog", "提醒设置"),
}

@Composable
private fun OriginMotionPreview(initialScene: PreviewScene?, dark: Boolean) {
    var active by remember { mutableStateOf<PreviewScene?>(null) }
    val settings = rememberLaunchSource(PreviewScene.Settings)
    val buttonColors = ButtonDefaults.buttonColors()
    val button = rememberLaunchSource(PreviewScene.Button, 24.dp, surfaceColor = buttonColors.containerColor)
    val dialog = rememberLaunchSource(PreviewScene.Dialog)
    val close = { active = null }
    LaunchedEffect(initialScene) {
        val scene = initialScene ?: return@LaunchedEffect
        // 先让来源完成布局和显示列表记录，再触发打开。
        withFrameNanos { }
        withFrameNanos { }
        val source = when (scene) {
            PreviewScene.Settings -> settings
            PreviewScene.Button -> button
            PreviewScene.Dialog -> dialog
        }
        source.launch { active = scene }
    }
    Box(Modifier.fillMaxSize()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("示例 · 返回动画", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { button.launch { active = PreviewScene.Button } },
                        modifier = Modifier.launchOrigin(button), colors = buttonColors) { Text(PreviewScene.Button.title) }
                }
                Surface(shape = RoundedCornerShape(20.dp)) {
                    Column {
                        PreviewRow("我的课表", "查看本周课程")
                        HorizontalDivider()
                        PreviewRow(PreviewScene.Settings.title, "课表导入、排课和提醒",
                            Modifier.launchOrigin(settings).clickable { settings.launch { active = PreviewScene.Settings } })
                        HorizontalDivider()
                        PreviewRow("外观与启动", "主题、壁纸和开屏动画")
                        HorizontalDivider()
                        PreviewRow(PreviewScene.Dialog.title, "打开提醒弹窗",
                            Modifier.launchOrigin(dialog).clickable { dialog.launch { active = PreviewScene.Dialog } })
                        HorizontalDivider()
                        PreviewRow("关于应用", "版本和反馈")
                    }
                }
            }
        }
        when (active) {
            PreviewScene.Settings -> {
                val motion = rememberOverlayMotionImpl(close, OverlayMotion.enabledState, selfDrag = true)
                Dialog(onDismissRequest = motion::requestClose,
                    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                    Surface(Modifier.fillMaxSize().overlayMotion(motion, fade = false, systemBarsDark = dark),
                        color = MaterialTheme.colorScheme.background) {
                        PreviewDetail(PreviewScene.Settings.title, motion::requestClose) {
                            PreviewRow("课程提醒", "上课前 10 分钟通知")
                            PreviewRow("课表导入", "选择要查看的学期")
                        }
                    }
                }
            }
            PreviewScene.Button -> OverlayLayerHost(onClose = close) { requestClose ->
                ThemeSystemBars(dark = dark)
                PreviewDetail(PreviewScene.Button.title, requestClose) {
                    var text by remember { mutableStateOf("") }
                    val focus = remember { FocusRequester() }
                    val keyboard = LocalSoftwareKeyboardController.current
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus),
                        label = { Text("示例笔记") })
                    LaunchedEffect(focus) {
                        focus.requestFocus()
                        keyboard?.show()
                    }
                }
            }
            PreviewScene.Dialog -> OriginAlertDialog(
                onDismissRequest = close,
                title = { Text(PreviewScene.Dialog.title) },
                text = { Text("上课前 10 分钟通知") },
                confirmButton = { TextButton(onClick = this::dismiss) { Text("关闭") } },
            )
            null -> Unit
        }
    }
}

@Composable
private fun PreviewRow(title: String, summary: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PreviewDetail(title: String, close: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text("返回") }
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        content()
    }
}
