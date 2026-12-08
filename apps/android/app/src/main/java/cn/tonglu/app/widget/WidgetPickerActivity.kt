package cn.tonglu.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.MotionEvent
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.ThemeSystemBars
import cn.tonglu.app.ui.recordMainWindowTouch
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Launcher shortcut: choose a real provider, then let the launcher ask for confirmation. */
class WidgetPickerActivity : ComponentActivity() {
    private var rom by mutableStateOf<WidgetRom?>(null)
    private var pinSupported by mutableStateOf(false)
    private var showGuide by mutableStateOf(false)
    private var pinFailed by mutableStateOf(false)
    private var homeAvailable by mutableStateOf(true)
    private var settingsAvailable by mutableStateOf(false)
    private var requesting by mutableStateOf(false)
    private var status by mutableStateOf<String?>(null)
    private var token: String? = null
    private var pendingKind: WidgetKind? = null
    private var requestedAt = 0L
    private var waitJob: Job? = null
    private var beforeIds: IntArray? = null
    private val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    private val settingsIntent by lazy {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    }
    private val resultListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
        if (token != null && prefs.getString(WidgetPinResult.TOKEN, null) == token) checkResult()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) recordMainWindowTouch(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.syncFrom(this)
        setTheme(android.R.style.Theme_Material_NoActionBar)
        super.onCreate(savedInstanceState)
        token = savedInstanceState?.getString("pin-token")
        pendingKind = WidgetKind.entries.firstOrNull { it.name == savedInstanceState?.getString("pin-kind") }
        requestedAt = savedInstanceState?.getLong("pin-at") ?: 0L
        beforeIds = savedInstanceState?.getIntArray("pin-before-ids")
        requesting = savedInstanceState?.getBoolean("pin-waiting") == true
        showGuide = savedInstanceState?.getBoolean("show-guide") == true
        pinFailed = savedInstanceState?.getBoolean("pin-failed") == true
        status = savedInstanceState?.getString("pin-status")
        homeAvailable = savedInstanceState?.getBoolean("home-available", true) ?: true
        window.setBackgroundDrawable(ColorDrawable(AppColors.Canvas.toArgb()))
        enableEdgeToEdge()
        val manager = AppWidgetManager.getInstance(this)
        lifecycleScope.launch {
            val deviceRom = withContext(Dispatchers.IO) { readWidgetRom() }
            pinSupported = deviceRom.allowsPinRequest && Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported
            if (savedInstanceState?.containsKey("show-guide") != true) showGuide = !pinSupported
            if (deviceRom == WidgetRom.HyperOS) {
                settingsAvailable = savedInstanceState?.takeIf { it.containsKey("settings-available") }
                    ?.getBoolean("settings-available")
                    ?: (settingsIntent.resolveActivity(packageManager) != null)
            }
            rom = deviceRom
        }
        setContent {
            val pickerState = rememberSaveableStateHolder()
            val base = if (AppTheme.darkState) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = base.copy(
                primary = AppColors.Accent, onPrimary = AppColors.OnAccent,
                background = AppColors.Canvas, onBackground = AppColors.TextPrimary,
                surface = AppColors.SurfaceOpaque, onSurface = AppColors.TextPrimary,
                onSurfaceVariant = AppColors.TextSecondary, outline = AppColors.Divider,
            )) {
                CompositionLocalProvider(LocalContentColor provides AppColors.TextPrimary) {
                    ThemeSystemBars()
                    val deviceRom = rom ?: return@CompositionLocalProvider
                    if (showGuide) {
                        WidgetManualGuide(deviceRom, pinFailed,
                            onBack = { showGuide = false },
                            onHome = if (homeAvailable) ::openHome else null,
                            onSettings = if (settingsAvailable) ::openSettings else null,
                        )
                    } else {
                        pickerState.SaveableStateProvider("widget-picker") {
                            WidgetPickerScreen(pinSupported, requesting, status, ::finish,
                                onManualAdd = { showGuide = true; pinFailed = false },
                            ) { kind -> pin(manager, kind) }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        WidgetPinResult.store(this).registerOnSharedPreferenceChangeListener(resultListener)
    }

    override fun onStop() {
        WidgetPinResult.store(this).unregisterOnSharedPreferenceChangeListener(resultListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (!checkResult() && requesting) awaitConfirmation()
    }

    override fun onPause() {
        // A launcher confirmation can keep the picker visible but paused.
        waitJob?.cancel()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pin-token", token)
        outState.putString("pin-kind", pendingKind?.name)
        outState.putLong("pin-at", requestedAt)
        beforeIds?.let { outState.putIntArray("pin-before-ids", it) }
        outState.putBoolean("pin-waiting", requesting)
        if (rom != null || showGuide) outState.putBoolean("show-guide", showGuide)
        outState.putBoolean("pin-failed", pinFailed)
        outState.putString("pin-status", status)
        outState.putBoolean("home-available", homeAvailable)
        if (rom == WidgetRom.HyperOS) outState.putBoolean("settings-available", settingsAvailable)
        super.onSaveInstanceState(outState)
    }

    private fun checkResult(): Boolean {
        val kind = pendingKind ?: return false
        val before = beforeIds ?: return false
        return try {
            val manager = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, kind.receiver)
            // Some launchers bind without a callback. Only a new bound ID confirms an addition.
            if (!hasNewWidgetBinding(before, manager.getAppWidgetIds(provider))) return false
            clearPin()
            status = "${kind.title}已添加到桌面"
            if (pinFailed) showGuide = false
            pinFailed = false
            true
        } catch (bad: RuntimeException) {
            Log.w("WidgetPin", "添加结果核对失败：${bad.javaClass.simpleName}")
            false
        }
    }

    private fun awaitConfirmation() {
        waitJob?.cancel()
        waitJob = lifecycleScope.launch {
            val deadline = requestedAt + 8_000L
            while (SystemClock.elapsedRealtime() < deadline) {
                if (checkResult()) return@launch
                delay(400)
            }
            if (!checkResult()) {
                // Keep the baseline so a late confirmation can still be detected on return.
                showPinFallback()
            }
        }
    }

    private fun pin(manager: AppWidgetManager, kind: WidgetKind) {
        if (requesting || Build.VERSION.SDK_INT < 26 || !pinSupported) return
        requesting = true
        pinFailed = false
        status = null
        val requestToken = UUID.randomUUID().toString()
        token = requestToken
        pendingKind = kind
        requestedAt = SystemClock.elapsedRealtime()
        try {
            val provider = ComponentName(this, kind.receiver)
            beforeIds = manager.getAppWidgetIds(provider)
            val preview = if (kind == WidgetKind.Week) RemoteViews(packageName, R.layout.widget_week_preview)
                else RemoteViews(packageName, R.layout.widget_pin_preview).apply {
                    setTextViewText(R.id.widget_pin_title, kind.title)
                    setTextViewText(R.id.widget_pin_description, kind.summary)
                    setImageViewResource(R.id.widget_pin_image, if (kind == WidgetKind.Today)
                        R.drawable.ic_widget_preview else R.drawable.ic_calendar_widget_preview)
                }
            val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
            if (manager.requestPinAppWidget(provider, extras,
                    WidgetPinResult.callback(this, kind, requestToken))) {
                // Keep the visible Activity alive while OEM launchers create their confirmation UI.
                awaitConfirmation()
            } else {
                clearPin()
                showPinFallback()
            }
        } catch (bad: RuntimeException) {
            Log.w("WidgetPicker", "桌面未能添加小组件", bad)
            clearPin()
            showPinFallback()
        }
    }

    private fun clearPin() {
        requesting = false
        token = null
        pendingKind = null
        beforeIds = null
        waitJob?.cancel()
    }

    private fun showPinFallback() {
        requesting = false
        pinFailed = true
        showGuide = true
    }

    private fun openHome() {
        homeAvailable = openGuideDestination(homeIntent)
    }

    private fun openSettings() {
        settingsAvailable = openGuideDestination(settingsIntent)
    }

    private fun openGuideDestination(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (error: RuntimeException) {
        Log.w("WidgetPicker", "引导跳转不可用：${intent.action}", error)
        false
    }
}

private fun readWidgetRom(): WidgetRom {
    // Read the ROM markers off the main thread via getprop, without hidden Android APIs.
    val properties = try {
        widgetRomProperties.associateWith { name ->
            val process = ProcessBuilder("/system/bin/getprop", name).start()
            val value = process.inputStream.bufferedReader().use { it.readText().trim() }
            val exitCode = process.waitFor()
            if (exitCode != 0) Log.w("WidgetPicker", "读取系统属性失败：$name (exit $exitCode)")
            value
        }
    } catch (error: IOException) {
        Log.w("WidgetPicker", "无法读取 ROM 属性，将使用设备厂商", error)
        emptyMap()
    }
    return identifyWidgetRom(Build.MANUFACTURER, properties)
}
