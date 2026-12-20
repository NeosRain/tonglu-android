package cn.tonglu.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.ThemeSystemBars
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 桌面长按「编辑小部件」入口：透明半屏弹层，改动立即保存并刷新该类桌面部件。 */
class WidgetConfigureActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.syncFrom(this)
        setTheme(R.style.Theme_Tonglu_WidgetConfig)
        super.onCreate(savedInstanceState)
        widgetId = savedInstanceState?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val kind = widgetKindForProvider(
            AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className,
        )
        if (kind == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        enableEdgeToEdge()
        setContent {
            val base = if (AppTheme.darkState) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = base.copy(
                primary = AppColors.Accent,
                onPrimary = AppColors.OnAccent,
                background = AppColors.Canvas,
                onBackground = AppColors.TextPrimary,
                surface = AppColors.SurfaceOpaque,
                onSurface = AppColors.TextPrimary,
                onSurfaceVariant = AppColors.TextSecondary,
                outline = AppColors.Divider,
            )) {
                CompositionLocalProvider(LocalContentColor provides AppColors.TextPrimary) {
                    ThemeSystemBars()
                    WidgetConfigureScreen(kind, onDone = ::complete)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        super.onSaveInstanceState(outState)
    }

    private fun complete() {
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

internal fun widgetKindForProvider(className: String?): WidgetKind? = when (className) {
    CalendarWidgetReceiver::class.java.name -> WidgetKind.Calendar
    TodayWidgetReceiver::class.java.name -> WidgetKind.Today
    WeekWidgetReceiver::class.java.name -> WidgetKind.Week
    else -> null
}

@Composable
private fun WidgetConfigureScreen(kind: WidgetKind, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mutex = remember { Mutex() }
    var appearance by remember { mutableStateOf(WidgetAppearanceStore.read(context, kind.name)) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingOps by remember { mutableIntStateOf(0) }
    var requestVersion by remember { mutableIntStateOf(0) }
    var debounceJob by remember { mutableStateOf<Job?>(null) }
    var livePending by remember { mutableStateOf(false) }

    fun commit(next: WidgetAppearance, pickedUri: Uri? = null) {
        val normalized = next.normalized()
        appearance = normalized
        val version = ++requestVersion
        pendingOps++
        scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) {
                    mutex.withLock {
                        val previous = WidgetAppearanceStore.read(context, kind.name)
                        val prepared = prepareWidgetBackground(context, kind, previous, normalized, pickedUri)
                        WidgetAppearanceStore.save(context, kind.name, prepared)
                        updateWidgetKind(context, kind)
                        prepared
                    }
                }
                if (version == requestVersion) appearance = saved
                message = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (version == requestVersion) message = "保存或桌面刷新失败：${error.message ?: "请重试"}"
            } finally {
                pendingOps--
            }
        }
    }

    val pickImage = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            debounceJob?.cancel()
            livePending = false
            commit(appearance.copy(backgroundMode = WidgetBackgroundMode.Image, imagePicked = true), uri)
        }
    }
    BackHandler(enabled = pendingOps > 0 || livePending) {}

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sheetHeight = maxHeight * 0.66f
        Column(
            Modifier.align(Alignment.BottomCenter)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .height(sheetHeight)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(AppColors.SurfaceOpaque)
                .navigationBarsPadding(),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).background(AppColors.Divider, RoundedCornerShape(2.dp)))
            }
            Text(
                "编辑「${kind.title}」",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            ) {
                WidgetAppearanceControls(
                    appearance = appearance,
                    enabled = true,
                    onChange = { next ->
                        debounceJob?.cancel()
                        livePending = false
                        commit(next)
                    },
                    onLiveChange = { next ->
                        val normalized = next.normalized()
                        appearance = normalized
                        livePending = true
                        debounceJob?.cancel()
                        debounceJob = scope.launch {
                            delay(150)
                            livePending = false
                            commit(normalized)
                        }
                    },
                    onPickImage = { pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                )
                message?.let {
                    Text(
                        it,
                        color = AppColors.Danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = onDone,
                enabled = pendingOps == 0 && !livePending,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 52.dp),
            ) {
                Text(if (pendingOps > 0) "保存中…" else "完成", fontSize = 16.sp)
            }
        }
    }
}
