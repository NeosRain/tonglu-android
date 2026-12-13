package cn.tonglu.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import cn.tonglu.app.ui.startup.StartupDurationMs

/** Debug 逐帧取证入口。t 是整数毫秒，theme=dark 可预览深色，handoff=true 可预览系统退场。 */
class StartupPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = android.graphics.Color.TRANSPARENT
        val bars = SystemBarStyle.dark(clear)
        enableEdgeToEdge(bars, bars)
        val time = intent.getIntExtra("t", StartupDurationMs).coerceIn(0, StartupDurationMs)
        val dark = intent.getStringExtra("theme") == "dark"
        val handoff = intent.getBooleanExtra("handoff", false)
        val background = AppPalette.Porcelain.colors(dark).accent
        setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                StartupScreen(elapsedMs = { time }, systemHandoff = handoff, background = background)
            }
        }
    }
}
