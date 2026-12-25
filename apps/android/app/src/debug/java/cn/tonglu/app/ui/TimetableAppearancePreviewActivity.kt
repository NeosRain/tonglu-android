package cn.tonglu.app.ui

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect as AndroidRect
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.theme.BackgroundImageSlot
import cn.tonglu.app.data.theme.BackgroundImageStore
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.glass.LocalGlassBaseBackdrop
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.home.ContextCard
import cn.tonglu.app.ui.home.rememberContextPages
import cn.tonglu.app.ui.theme.ThemeWallpaper
import cn.tonglu.app.ui.theme.ThemeWallpaperHost
import cn.tonglu.app.ui.timetable.LocalTimetableAppearance
import cn.tonglu.app.ui.timetable.TimetableAppearanceScreen
import cn.tonglu.app.ui.timetable.TimetableAppearanceState
import cn.tonglu.app.ui.timetable.timetableHeaderScrimAlpha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlin.math.roundToInt

/** 独立设置目录和进程，不读取真实课表或账号。 */
class TimetableAppearancePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparentBars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(transparentBars, transparentBars)
        val previewContext = object : ContextWrapper(this) {
            override fun getFilesDir() = File(super.getFilesDir(), "qa-timetable-appearance")
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("qa_timetable_appearance_$name", mode)
        }
        val dark = intent.getStringExtra("theme") == "dark"
        val wantsGlass = intent.getBooleanExtra("glass", false)
        val glass = canUseNavigationGlass(wantsGlass, Build.VERSION.SDK_INT, wallpaperActive = true) { isRuntimeShaderSupported() }
        val source = when (intent.getStringExtra("source")) {
            "solid" -> TimetableBackground.Solid
            "photo" -> TimetableBackground.Photo
            else -> TimetableBackground.Theme
        }
        val day = intent.getStringExtra("view") == "day"
        val verify = intent.getBooleanExtra("verify", false)
        if (verify) {
            check(Build.VERSION.SDK_INT >= 26 && source == TimetableBackground.Solid && !day) {
                "像素验收需 API 26+、source=solid、周课表视图"
            }
            check(glass == wantsGlass) { "当前设备不支持请求的玻璃模式" }
        }
        AppTheme.setEnabled(previewContext, dark)

        setContent {
            val appearance = remember { TimetableAppearanceState(previewContext) }
            var ready by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                val photo = withContext(Dispatchers.IO) {
                    val themeImages = BackgroundImageStore(previewContext, BackgroundImageSlot.Theme)
                    if (themeImages.read() == null) sampleWallpaper(0xFF7BA5CE.toInt(), 0xFF8379AF.toInt()).saveTo(themeImages)
                    if (source == TimetableBackground.Photo) {
                        appearance.images.read() ?: sampleWallpaper(0xFFDEB171.toInt(), 0xFF114954.toInt()).saveTo(appearance.images)
                    } else null
                }
                ThemeWallpaper.load(previewContext)
                appearance.update(
                    TimetableAppearance(background = source,
                        style = if (source == TimetableBackground.Theme) TimetableCellStyle.Lined else TimetableCellStyle.Glass,
                        depth = if (source == TimetableBackground.Theme) 16 else 60,
                        blur = if (source == TimetableBackground.Photo) 6 else 0, grid = source != TimetableBackground.Theme,
                        gridCustomized = source != TimetableBackground.Theme,
                        customArgb = if (verify) QA_TIMETABLE_SOLID else null, dim = if (verify) 0 else null),
                )
                if (photo != null) appearance.usePhoto(photo)
                ready = true
            }
            val controller = remember(dark) { ThemeController(if (dark) ColorSchemeMode.Dark else ColorSchemeMode.Light) }
            MiuixTheme(colors = controller.currentColors()) {
                MaterialTheme(colorScheme = appMaterialColors()) {
                    if (ready) {
                        appearance.LoadPhoto()
                        CompositionLocalProvider(
                            LocalContext provides previewContext, LocalContentColor provides AppColors.TextPrimary,
                            LocalTimetableAppearance provides appearance, LocalGlassNavigationEnabled provides glass,
                        ) {
                            ThemeWallpaperHost(Modifier.fillMaxSize()) {
                                TimetableAppearanceSample(appearance, glass, day, window.takeIf { verify })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetableAppearanceSample(appearance: TimetableAppearanceState, glass: Boolean, day: Boolean, verifyWindow: Window?) {
    val courses = remember {
        val names = listOf("高等数学", "大学英语", "程序设计", "数据结构", "计算机网络", "操作系统", "离散数学")
        names.flatMapIndexed { index, name ->
            val weekday = index + 1
            listOf(1 + index % 3, 5 + index % 2, 9).map { period ->
                CourseDto("demo-$weekday-$period", "$name（示例）", location = "文萃楼 402", weekday = weekday,
                    startPeriod = period, endPeriod = period + 1, startWeek = 1, endWeek = 16, source = "demo")
            }
        }
    }
    val termStart = remember { LocalDate.now().with(DayOfWeek.MONDAY).toString() }
    var settingsOpen by remember { mutableStateOf(false) }
    var week by remember { mutableIntStateOf(1) }
    var cardBounds by remember { mutableStateOf(Rect.Zero) }
    var expandedFrom by remember { mutableStateOf<Rect?>(null) }
    val snackbar = remember { SnackbarHostState() }
    ThemeSystemBars(lightStatusIcons = if (settingsOpen || glass) AppTheme.darkState else AppColors.OnHeader == androidx.compose.ui.graphics.Color.White)
    if (verifyWindow != null && Build.VERSION.SDK_INT >= 26) {
        val density = LocalDensity.current
        val canvas = AppColors.CanvasOpaque.toArgb()
        val surface = AppColors.SurfaceOpaque
        LaunchedEffect(cardBounds) {
            if (cardBounds.width <= 0f || settingsOpen) return@LaunchedEffect
            repeat(3) { withFrameNanos { } }
            val x = cardBounds.left.roundToInt() + with(density) { 3.dp.roundToPx() }
            val top = cardBounds.top.roundToInt()
            val headingY = top + with(density) { 34.dp.roundToPx() }
            val background = Color(QA_TIMETABLE_SOLID)
            val heading = surface.copy(alpha = timetableHeaderScrimAlpha).compositeOver(background)
            verifyWindow.assertPixel(x, headingY, heading.toArgb(), "标题行", tolerance = 2)
            val weekColor = Color(verifyWindow.readPixel(x, top + with(density) { 86.dp.roundToPx() }, "周次条"))
            val fade = (weekColor.green - background.green) / (heading.green - background.green)
            check(fade > 0f && fade < 1f) { "周次条遮罩应位于渐变中，实际强度 $fade" }
            verifyWindow.assertPixel(x, top + with(density) { 200.dp.roundToPx() }, QA_TIMETABLE_SOLID, "网格")
            settingsOpen = true
            repeat(3) { withFrameNanos { } }
            // 用已确认画着课表背景的同一像素，排除下层恰好与页面底色相同。
            verifyWindow.assertPixel(x, headingY, canvas, "课表外观页底")
            Log.i("TimetableAppearanceQA", "PASS: 课表遮罩从标题淡到周次，网格回到原背景，设置页不透明 dark=${AppTheme.darkState} glass=$glass")
        }
    }
    val title: @Composable RowScope.() -> Unit = {
        Text("课表 · 本地示例", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { settingsOpen = true }) { Text("课表外观") }
    }
    CompositionLocalProvider(LocalCourseColors provides remember(courses) { buildCourseColors(courses) }) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            if (glass) {
                val backdrop = checkNotNull(LocalGlassBaseBackdrop.current) { "预览需通过 ThemeWallpaperHost 提供玻璃背景" }
                GlassTopBar(backdrop = backdrop, content = title)
            } else {
                Surface(color = AppColors.Header, contentColor = AppColors.OnHeader) {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 54.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, content = title)
                }
            }
            if (day) {
                ContextCard(rememberContextPages(courses, termStart, emptyList(), 42), mapAvailable = true) {}
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
                    TimetableCard(
                        courses, "这一周没有课", false, if (week == 0) "全部周次" else "第 $week 周", week, 1,
                        onWeekChange = { week = it }, onSetTermStart = {}, onExpand = { expandedFrom = it },
                        nowMinutes = ScheduleText.nowMinutes(), onImport = {}, onAdd = {},
                        today = ScheduleText.todayWeekday().takeIf { week == 1 },
                        weekStartMillis = ScheduleText.weekStartOfTerm(termStart, week),
                        onEditPeriods = {}, termStart = termStart, onBoundsChanged = { cardBounds = it },
                        onDeleteCourse = null,
                        onOpenScores = {}, scoreDemo = true, onAppearance = { settingsOpen = true }, emptyPanel = {},
                    )
                }
            }
        }
        if (settingsOpen) {
            TimetableAppearanceScreen(appearance, courses, termStart, 1, onClose = { settingsOpen = false })
        }
        expandedFrom?.let { origin ->
            FullscreenTimetableDialog(
                courses, "这一周没有课", week, 1, if (week == 0) "全部周次" else "第 $week 周",
                onWeekChange = { week = it }, nowMinutes = ScheduleText.nowMinutes(), onSetTermStart = {},
                onDismiss = { expandedFrom = null }, today = ScheduleText.todayWeekday().takeIf { week == 1 },
                weekStartMillis = ScheduleText.weekStartOfTerm(termStart, week), onEditPeriods = {},
                onAdd = {}, onImport = {}, onEditCourse = {}, courseEditor = {},
                onDeleteCourse = null, snackbar = snackbar,
                termStart = termStart, originBounds = origin, returnBounds = cardBounds,
            )
        }
    }
}

private val QA_TIMETABLE_SOLID = 0xFFB873F2.toInt()

@androidx.annotation.RequiresApi(26)
private suspend fun Window.assertPixel(x: Int, y: Int, expected: Int, label: String, tolerance: Int = 0) {
    val actual = readPixel(x, y, label)
    check((0..24 step 8).all { shift ->
        abs((actual ushr shift and 0xff) - (expected ushr shift and 0xff)) <= tolerance
    }) { "$label 像素应为 ${expected.toUInt().toString(16)}，实际 ${actual.toUInt().toString(16)}" }
}

@androidx.annotation.RequiresApi(26)
private suspend fun Window.readPixel(x: Int, y: Int, label: String): Int {
    val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    try {
        val result = suspendCoroutine { continuation ->
            PixelCopy.request(this, AndroidRect(x, y, x + 1, y + 1), pixel, { continuation.resume(it) }, Handler(Looper.getMainLooper()))
        }
        check(result == PixelCopy.SUCCESS) { "$label 截图失败，PixelCopy=$result" }
        return pixel.getPixel(0, 0)
    } finally {
        pixel.recycle()
    }
}

private fun sampleWallpaper(light: Int, dark: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(480, 800, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, 480f, 690f, light, dark, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, 480f, 800f, paint)
    paint.shader = null
    paint.color = 0x70FFFFFF
    canvas.drawCircle(355f, 190f, 125f, paint)
    paint.color = 0x66000000
    canvas.drawCircle(74f, 620f, 220f, paint)
    return bitmap
}

private fun Bitmap.saveTo(store: BackgroundImageStore): File =
    try {
        store.save(this)
    } finally {
        recycle()
    }
