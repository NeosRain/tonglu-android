package cn.tonglu.app.ui.timetable

import cn.tonglu.app.ui.components.SettingsActionRow
import cn.tonglu.app.ui.components.SettingsBlock
import cn.tonglu.app.ui.components.SettingsGroup
import cn.tonglu.app.ui.components.SettingsSwitchRow
import cn.tonglu.app.ui.components.SettingsTopBar
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.data.theme.TimetableTextColor
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.CompactTimetableFrame
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.TimetableGrid
import cn.tonglu.app.ui.TimetableScoreLabel
import cn.tonglu.app.ui.components.FilledPillSegments
import cn.tonglu.app.ui.courseColor
import cn.tonglu.app.ui.theme.ThemeAccent
import cn.tonglu.app.ui.theme.ThemeWallpaperHost
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt

@Composable
internal fun TimetableAppearanceScreen(
    appearance: TimetableAppearanceState,
    allCourses: List<CourseDto>,
    termStart: String?,
    currentWeek: Int?,
    onClose: () -> Unit,
) {
    val settings = appearance.settings
    val scope = rememberCoroutineScope()
    val shades = timetableShades()
    var cropUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var resetting by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var customOpen by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) cropUri = uri
    }
    val viewport = appearance.compactViewport
        .takeIf { it.width > 0 && it.height > 0 }
    val weekCourses = remember(allCourses, currentWeek) {
        allCourses.filter { currentWeek == null || it.activeInWeek(currentWeek) }
    }

    val close = {
        if (!resetting) {
            OverlayDismissGuard.arm()
            onClose()
        }
    }
    BackHandler(onBack = close)
    Surface(
        modifier = Modifier.fillMaxSize().semantics { paneTitle = "课表外观" },
        color = AppColors.CanvasOpaque,
        contentColor = AppColors.TextPrimary,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val cropAspect = viewport?.let { it.width.toFloat() / it.height }
                ?: (maxWidth / (maxHeight - 144.dp).coerceAtLeast(160.dp))
            val previewMaxHeight = (maxHeight - 144.dp).coerceAtLeast(80.dp)
            Column(Modifier.fillMaxSize()) {
                SettingsTopBar("课表外观", onBack = close, backEnabled = !resetting)
                TimetableAppearancePreview(
                    settings, appearance.photo, weekCourses, currentWeek, termStart,
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp)
                        .heightIn(max = previewMaxHeight),
                )
                AppearanceSettingsList(Modifier.weight(1f)) {
                    SettingsGroup("格子") { SettingsBlock {
                    TimetableStylePicker(settings, !resetting) { style ->
                        if (style != settings.style) {
                            notice = null
                            appearance.update(settings.withStyle(style))
                        }
                    }
                    AppearanceSlider("颜色深浅", settings.depth, settings.style.depthRange.first,
                        settings.style.depthRange.last, "%", !resetting) {
                        appearance.update(settings.copy(depth = it))
                    }
                    AppearanceSlider("格子高度", settings.cellHeight, 48, 88, " dp", !resetting) {
                        appearance.update(settings.copy(cellHeight = it))
                    }
                    AppearanceSlider("圆角", settings.corner, 0, 16, " dp", !resetting) {
                        appearance.update(settings.copy(corner = it))
                    }
                    AppearanceSlider("字号", settings.fontPercent, 85, 130, "%", !resetting) {
                        appearance.update(settings.copy(fontPercent = it))
                    }
                    Text("文字颜色", style = MaterialTheme.typography.bodyLarge)
                    FilledPillSegments(listOf("自动", "浅", "深"), settings.textColor.ordinal, !resetting) {
                        appearance.update(settings.copy(textColor = TimetableTextColor.entries[it]))
                    }
                    }
                    SettingsSwitchRow("显示地点", checked = settings.showLocation, enabled = !resetting) {
                        appearance.update(settings.copy(showLocation = it))
                    }
                    SettingsSwitchRow("显示老师", checked = settings.showTeacher, enabled = !resetting) {
                        appearance.update(settings.copy(showTeacher = it))
                    }
                    SettingsSwitchRow("显示网格线", checked = settings.grid, enabled = !resetting) {
                        appearance.update(settings.copy(grid = it, gridCustomized = true))
                    } }
                    SettingsGroup("背景") { SettingsBlock {
                    FilledPillSegments(listOf("跟随主题", "纯色", "图片"), settings.background.ordinal, !resetting) { index ->
                        notice = null
                        customOpen = false
                        val source = TimetableBackground.entries[index]
                        if (source == TimetableBackground.Photo && appearance.photoFile == null) {
                            pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        } else {
                            appearance.update(settings.copy(background = source))
                        }
                    }
                    if (settings.background == TimetableBackground.Solid) {
                        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
                            shades.forEachIndexed { index, color ->
                                val selected = settings.customArgb == null && settings.shade == index
                                Box(
                                    Modifier.weight(1f).height(48.dp)
                                        .selectable(selected, enabled = !resetting, role = Role.RadioButton) {
                                            customOpen = false
                                            appearance.update(settings.copy(shade = index, customArgb = null))
                                        }.semantics { contentDescription = "浅色 ${index + 1}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(28.dp).background(color, CircleShape)
                                        .border(if (selected) 2.dp else 1.dp,
                                            if (selected) AppColors.Accent else AppColors.Divider, CircleShape))
                                }
                            }
                        }
                        TextButton(enabled = !resetting, onClick = { customOpen = !customOpen }) {
                            Text(if (customOpen) "收起自定义取色" else "自定义取色")
                        }
                        if (customOpen) {
                            TimetableCustomColor(settings.customArgb?.let { Color(it) } ?: shades[settings.shade], !resetting) {
                                appearance.update(appearance.settings.copy(customArgb = it.toArgb()))
                            }
                        }
                    }
                    if (settings.background == TimetableBackground.Photo) {
                        val photoFile = appearance.photoFile
                        TimetablePhotoRow(appearance.photo, photoFile != null, !resetting, onPick = {
                            pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        }, onReframe = photoFile?.let { file -> { cropUri = Uri.fromFile(file) } })
                        if (Build.VERSION.SDK_INT >= 31) {
                            AppearanceSlider("背景模糊", settings.blur, 0, 25, " dp", !resetting) {
                                appearance.update(settings.copy(blur = it))
                            }
                        } else {
                            Text("背景模糊需要 Android 12 或更新版本。", style = MaterialTheme.typography.bodySmall)
                        }
                        val photoNotice = appearance.photoError ?: if (appearance.photoRecordLoaded && appearance.photoFile == null) {
                            "找不到课表背景图，请重新选择。"
                        } else null
                        photoNotice?.let { Text(it, color = AppColors.Danger) }
                    }
                    AppearanceSlider("暗化遮罩", settings.dimPercent(AppTheme.darkState), 0, 70, "%", !resetting) {
                        appearance.update(settings.copy(dim = it))
                    }
                    } }
                    SettingsGroup { SettingsActionRow(if (resetting) "正在恢复…" else "恢复默认", danger = true, enabled = !resetting) {
                        resetting = true
                        scope.launch {
                            try {
                                notice = appearance.restoreDefaults()
                                customOpen = false
                            } catch (failure: IOException) {
                                notice = failure.message ?: "恢复默认失败"
                            } finally {
                                resetting = false
                            }
                        }
                    } }
                    notice?.let { Text(it, color = AppColors.Danger) }
                }
            }
            cropUri?.let { uri ->
                TimetablePhotoCrop(uri, cropAspect, appearance.images, onClose = { cropUri = null }, onSaved = appearance::usePhoto)
            }
        }
    }
}

@Composable
private fun TimetableStylePicker(
    settings: TimetableAppearance,
    enabled: Boolean,
    onSelect: (TimetableCellStyle) -> Unit,
) {
    val original = courseColor("课程")
    val hasPhoto = settings.background == TimetableBackground.Photo
    val background = AppColors.SurfaceOpaque
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimetableCellStyle.entries.forEach { style ->
            val selected = settings.style == style
            val sample = settings.copy(
                style = style,
                depth = if (selected) settings.depth else style.defaultDepth(hasPhoto),
            )
            val paint = TimetablePaint(
                sample, background,
                courseGlass = if (style == TimetableCellStyle.Glass && hasPhoto) AppColors.CourseGlass else null,
                dark = AppTheme.darkState,
            )
            val fill = paint.fill(original)
            val ink = paint.ink(original, fill)
            val shape = RoundedCornerShape(12.dp)
            val outline = if (selected) AppColors.Accent else AppColors.Divider
            Column(
                Modifier.widthIn(min = 66.dp)
                    .clip(shape)
                    .border(if (selected) 2.dp else 1.dp, outline, shape)
                    .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onSelect(style) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.height(38.dp).widthIn(min = 48.dp)
                        .courseTile(original, fill, style, minOf(settings.corner, 10).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("课程", color = ink.color, style = MaterialTheme.typography.labelSmall)
                }
                Text(style.label, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AppearanceSettingsList(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        if (scroll.value > 0) {
            val canvas = AppColors.CanvasOpaque
            Box(Modifier.fillMaxWidth().height(12.dp)
                .background(Brush.verticalGradient(listOf(canvas, canvas.copy(alpha = 0f)))))
        }
    }
}

@Composable
private fun TimetableAppearancePreview(
    settings: TimetableAppearance,
    photo: TimetablePhoto?,
    courses: List<CourseDto>,
    week: Int?,
    termStart: String?,
    modifier: Modifier = Modifier,
) {
    ThemeWallpaperHost(modifier.clip(RoundedCornerShape(22.dp)).layout { measurable, constraints ->
        val card = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val bottom = card[TimetablePreviewBottom]
        val height = if (bottom == AlignmentLine.Unspecified) card.height else bottom
        layout(card.width, constraints.constrainHeight(height)) {
            card.placeRelative(0, 0)
        }
    }) {
        CompactTimetableFrame(
            settings = settings,
            photo = photo,
            weekLabel = week?.let { "第 ${it} 周" } ?: "周课表",
            selectedWeek = week ?: 0,
            currentWeek = week,
            onWeekChange = null,
            actions = {
                Box(Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center) {
                    TimetableScoreLabel()
                }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.MoreHoriz, null, tint = timetableHeadingInk(AppColors.TextMuted).color)
                }
            },
        ) {
            TimetableGrid(
                courses = courses,
                today = week?.let { ScheduleText.todayWeekday() },
                expanded = false,
                nowMinutes = ScheduleText.nowMinutes(),
                weekStartMillis = week?.let { ScheduleText.weekStartOfTerm(termStart, it) },
                modifier = Modifier.padding(horizontal = 2.dp),
                interactive = false,
                preview = true,
            )
            // 预览裁在第 4 节，背景仍按完整卡片（含把手）取景。
            Spacer(Modifier.height(54.dp))
        }
    }
}

internal val TimetablePreviewBottom = HorizontalAlignmentLine(::minOf)

@Composable
private fun TimetablePhotoRow(
    photo: TimetablePhoto?,
    hasFile: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
    onReframe: (() -> Unit)?,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasFile) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.SurfaceOpaque)) {
                photo?.let {
                    Image(it.image, "当前课表背景", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        }
        TextButton(onClick = onPick, enabled = enabled) {
            Text(if (hasFile) "更换照片" else "选择照片")
        }
        if (onReframe != null) {
            TextButton(onClick = onReframe, enabled = enabled) { Text("重新取景") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSlider(
    label: String, value: Int, min: Int, max: Int, suffix: String, enabled: Boolean, onChange: (Int) -> Unit,
) {
    val active = if (enabled) AppColors.Accent else AppColors.TextMuted
    val inactive = if (enabled) AppColors.TextMuted else AppColors.Divider
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("$value$suffix", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        valueRange = min.toFloat()..max.toFloat(),
        thumb = { Box(Modifier.size(18.dp).background(active, CircleShape)) },
        track = {
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                val thick = 4.dp.toPx()
                val left = thick / 2
                val right = size.width - left
                val start = if (layoutDirection == LayoutDirection.Ltr) left else right
                val end = if (layoutDirection == LayoutDirection.Ltr) right else left
                val y = center.y
                drawLine(inactive, Offset(start, y), Offset(end, y), thick, StrokeCap.Round)
                val fraction = (value - min).toFloat() / (max - min)
                if (fraction > 0f) {
                    drawLine(active, Offset(start, y), Offset(start + (end - start) * fraction, y), thick, StrokeCap.Round)
                }
            }
        },
    )
}

@Composable
private fun TimetableCustomColor(color: Color, enabled: Boolean, onChange: (Color) -> Unit) {
    val initial = remember { ThemeAccent.hsvOf(color) }
    var hue by remember { mutableIntStateOf(initial.hue.roundToInt()) }
    var saturation by remember { mutableIntStateOf((initial.saturation * 100).roundToInt()) }
    var value by remember { mutableIntStateOf((initial.value * 100).roundToInt()) }
    fun apply() = onChange(Color.hsv(hue.toFloat(), saturation / 100f, value / 100f))
    AppearanceSlider("色相", hue, 0, 360, "°", enabled) { hue = it; apply() }
    AppearanceSlider("饱和度", saturation, 0, 100, "%", enabled) { saturation = it; apply() }
    AppearanceSlider("明度", value, 0, 100, "%", enabled) { value = it; apply() }
}
