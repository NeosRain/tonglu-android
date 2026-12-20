package cn.tonglu.app.widget

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.ContentScale
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider as DayNightColorProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class WidgetBackgroundMode(val label: String) {
    Theme("跟随主题"),
    Solid("纯色"),
    Image("图片"),
}

internal enum class WidgetBackgroundPreset(val label: String) {
    Blue("蓝"),
    Orange("橙"),
    Green("绿"),
}

internal data class WidgetSolidColor(val light: Int, val dark: Int)

/** 纯色背景跟随日夜主题取浅/深两档，保证桌面文字继续用对应的主题色。 */
internal val WIDGET_SOLID_COLORS = listOf(
    WidgetSolidColor(0xFFE3ECFC.toInt(), 0xFF1E2A44.toInt()),
    WidgetSolidColor(0xFFE1F3E8.toInt(), 0xFF18352A.toInt()),
    WidgetSolidColor(0xFFFDEBD8.toInt(), 0xFF3D2A18.toInt()),
    WidgetSolidColor(0xFFFBE3E4.toInt(), 0xFF3B1F24.toInt()),
    WidgetSolidColor(0xFFF0E6FA.toInt(), 0xFF2C2140.toInt()),
    WidgetSolidColor(0xFFE0F2F2.toInt(), 0xFF163334.toInt()),
)

/** 按组件种类保存：现有桌面实例与添加页共用，默认保持不透明。 */
internal data class WidgetAppearance(
    val opacityPercent: Int = 100,
    val radiusDp: Int = 20,
    val backgroundMode: WidgetBackgroundMode = WidgetBackgroundMode.Theme,
    val solidIndex: Int = 0,
    val preset: WidgetBackgroundPreset = WidgetBackgroundPreset.Blue,
    val darkenPercent: Int = 30,
    val blurPercent: Int = 0,
    val imageFile: String? = null,
    val imagePicked: Boolean = false,
    val imageRevision: Long = 0L,
) {
    fun normalized() = copy(
        opacityPercent = opacityPercent.coerceIn(85, 100),
        radiusDp = radiusDp.coerceIn(12, 28),
        solidIndex = solidIndex.coerceIn(0, WIDGET_SOLID_COLORS.lastIndex),
        darkenPercent = darkenPercent.coerceIn(0, 70),
        blurPercent = blurPercent.coerceIn(0, 100),
        imageFile = imageFile?.takeIf { backgroundMode == WidgetBackgroundMode.Image },
        imagePicked = imagePicked && backgroundMode == WidgetBackgroundMode.Image,
    )
    val alpha: Float get() = normalized().opacityPercent / 100f
}

internal val WidgetAppearanceSaver = listSaver<WidgetAppearance, Any?>(
    save = { listOf(
        it.opacityPercent, it.radiusDp, it.backgroundMode.name, it.solidIndex, it.preset.name,
        it.darkenPercent, it.blurPercent, it.imageFile, it.imagePicked, it.imageRevision,
    ) },
    restore = { values ->
        WidgetAppearance(
            opacityPercent = values[0] as Int,
            radiusDp = values[1] as Int,
            backgroundMode = WidgetBackgroundMode.entries.firstOrNull { it.name == values[2] }
                ?: WidgetBackgroundMode.Theme,
            solidIndex = values[3] as Int,
            preset = WidgetBackgroundPreset.entries.firstOrNull { it.name == values[4] }
                ?: WidgetBackgroundPreset.Blue,
            darkenPercent = values[5] as Int,
            blurPercent = values[6] as Int,
            imageFile = values[7] as String?,
            imagePicked = values[8] as Boolean,
            imageRevision = values[9] as Long,
        )
    },
)

internal object WidgetAppearanceStore {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("widget_appearance", Context.MODE_PRIVATE)
    fun read(context: Context, kind: String): WidgetAppearance {
        val prefs = prefs(context)
        val mode = WidgetBackgroundMode.entries.firstOrNull { it.name == prefs.getString("mode.$kind", null) }
            ?: WidgetBackgroundMode.Theme
        val preset = WidgetBackgroundPreset.entries.firstOrNull { it.name == prefs.getString("preset.$kind", null) }
            ?: WidgetBackgroundPreset.Blue
        return WidgetAppearance(
            opacityPercent = prefs.getInt("opacity.$kind", 100),
            radiusDp = prefs.getInt("radius.$kind", 20),
            backgroundMode = mode,
            solidIndex = prefs.getInt("solid.$kind", 0),
            preset = preset,
            darkenPercent = prefs.getInt("darken.$kind", 30),
            blurPercent = prefs.getInt("blur.$kind", 0),
            imageFile = prefs.getString("image.$kind", null),
            imagePicked = prefs.getBoolean("picked.$kind", false),
            imageRevision = prefs.getLong("imageRevision.$kind", 0L),
        ).normalized()
    }
    fun save(context: Context, kind: String, style: WidgetAppearance) {
        require(kind in setOf("Calendar", "Today", "Week"))
        val safe = style.normalized()
        val editor = prefs(context).edit()
            .putInt("opacity.$kind", safe.opacityPercent)
            .putInt("radius.$kind", safe.radiusDp)
            .putString("mode.$kind", safe.backgroundMode.name)
            .putInt("solid.$kind", safe.solidIndex)
            .putString("preset.$kind", safe.preset.name)
            .putInt("darken.$kind", safe.darkenPercent)
            .putInt("blur.$kind", safe.blurPercent)
            .putBoolean("picked.$kind", safe.imagePicked)
            .putLong("imageRevision.$kind", safe.imageRevision)
        if (safe.imageFile != null) editor.putString("image.$kind", safe.imageFile) else editor.remove("image.$kind")
        check(editor.commit()) { "外观保存失败，请重试" }
        when {
            safe.backgroundMode != WidgetBackgroundMode.Image -> WidgetBackgroundFiles.delete(context, kind)
            !safe.imagePicked -> WidgetBackgroundFiles.deleteSource(context, kind)
        }
    }
    @Composable fun observe(context: Context, kind: String): WidgetAppearance {
        var value by remember(context, kind) { mutableStateOf(read(context, kind)) }
        DisposableEffect(context, kind) {
            val preferences = prefs(context)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key.endsWith(".$kind")) value = read(context, kind)
            }
            preferences.registerOnSharedPreferenceChangeListener(listener)
            value = read(context, kind)
            onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return value
    }
}

@Composable
internal fun rememberWidgetBackground(context: Context, kind: String, style: WidgetAppearance): Bitmap? {
    var bitmap by remember(kind) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(
        kind, style.backgroundMode, style.imageFile, style.imagePicked, style.preset,
        style.darkenPercent, style.blurPercent, style.imageRevision,
    ) {
        val loaded = if (style.backgroundMode != WidgetBackgroundMode.Image) null else withContext(Dispatchers.IO) {
            try {
                WidgetBackgroundRenderer.loadBaked(context.applicationContext, kind, style)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("WidgetBackground", "背景图读取失败：${error.javaClass.simpleName}")
                null
            }
        }
        bitmap = loaded
    }
    return bitmap
}

@Composable
internal fun GlanceModifier.widgetAppearance(
    context: Context,
    kind: String,
    style: WidgetAppearance = WidgetAppearanceStore.observe(context, kind),
    background: Bitmap? = rememberWidgetBackground(context, kind, style),
): GlanceModifier {
    val radius = style.radiusDp.dp
    return when (style.backgroundMode) {
        WidgetBackgroundMode.Theme -> {
            val surface = GlanceTheme.colors.surface
            fun color(night: Int) = surface.getColor(context.createConfigurationContext(Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            })).copy(alpha = style.alpha)
            // 保留 RemoteViews 自带的浅深配色，不能把当前主题解析成一个固定色后交给桌面。
            val provider = if (style.opacityPercent == 100) surface else DayNightColorProvider(
                color(Configuration.UI_MODE_NIGHT_NO), color(Configuration.UI_MODE_NIGHT_YES),
            )
            background(provider).widgetRounded(radius)
        }
        WidgetBackgroundMode.Solid -> {
            val solid = WIDGET_SOLID_COLORS[style.normalized().solidIndex]
            background(DayNightColorProvider(Color(solid.light), Color(solid.dark))).widgetRounded(radius)
        }
        WidgetBackgroundMode.Image -> {
            if (background != null) {
                background(ImageProvider(background), ContentScale.Crop).widgetRounded(radius)
            } else {
                background(ColorProvider(Color(0xFF20242B))).widgetRounded(radius)
            }
        }
    }
}

internal suspend fun updateWidgetKind(context: Context, kind: WidgetKind) {
    when (kind) {
        WidgetKind.Calendar -> CalendarWidget().updateAll(context)
        WidgetKind.Today -> TodayWidget().updateAll(context)
        WidgetKind.Week -> WeekWidget().updateAll(context)
    }
}
