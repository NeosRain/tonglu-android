package cn.tonglu.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import kotlin.math.roundToInt

/*
 * 「外观与动画」页的各块设置（样图 work/agy-runs/mockup-appearance 方案 A）：
 * 顶上一张「我的」页小预览，下面全是色块，点了立即生效并只存本机。
 * 自定义颜色会自动校正到白字清楚的亮度，编辑器同时显示「所选」和「实际应用」。
 */

/** 缩小的「我的」页：封面、壁纸和主题色都取真实设置，改哪个都实时变。 */
@Composable
internal fun AppearancePreview() {
    val cover = ProfileCoverStyle.resolve(avatarColor = null, accent = AppColors.Accent, dark = AppTheme.darkState)
    val description = if (cover.start == cover.end) {
        "我的页顶部预览：纯色 #${cover.start.toHex()}"
    } else {
        "我的页顶部预览：渐变 #${cover.start.toHex()} 到 #${cover.end.toHex()}"
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Surface(
            Modifier.width(180.dp).testTag("ProfileCoverPreview").semantics { contentDescription = description },
            shape = RoundedCornerShape(20.dp), color = AppColors.CanvasOpaque,
            border = BorderStroke(4.dp, AppColors.SurfaceOpaque), shadowElevation = 2.dp,
        ) {
            Box {
                val wallpaper = ThemeWallpaper.sourceImage
                if (ThemeWallpaper.active && wallpaper != null) {
                    Image(wallpaper, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                }
                Column {
                    Row(
                        Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(cover.start, cover.end)))
                            .padding(start = 14.dp, end = 14.dp, top = 26.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = .28f))
                            .border(2.dp, Color.White, CircleShape))
                        Text("同学", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        repeat(3) { row ->
                            Row(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(8.dp))
                                .background(AppColors.SurfaceOpaque).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(if (row == 1) 72.dp else 52.dp).height(6.dp)
                                    .clip(CircleShape).background(AppColors.ChipIdle))
                                Spacer(Modifier.weight(1f))
                                if (row == 0) Box(Modifier.size(width = 30.dp, height = 16.dp)
                                    .clip(CircleShape).background(AppColors.Accent))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerTitle(title: String, hint: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(hint, color = AppColors.TextMuted, style = MaterialTheme.typography.bodySmall)
    }
}

private val customBrush = Brush.sweepGradient(
    listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
)

@Composable
private fun ColorDot(brush: Brush, label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 60.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(52.dp).border(2.dp, if (selected) AppColors.TextPrimary else Color.Transparent, CircleShape)
                .padding(5.dp).border(1.dp, AppColors.Divider, CircleShape).clip(CircleShape).background(brush),
        )
        Text(label, color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary, fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun ColorDots(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

@Composable
internal fun AccentPicker() {
    val context = LocalContext.current
    PickerTitle("主题色", "按钮和选中项")
    ColorDots {
        AppPalette.entries.forEach { preset ->
            ColorDot(SolidColor(preset.colors(AppTheme.darkState).accent), preset.label,
                !ThemeAccent.isCustom && ThemeAccent.palette == preset, "AccentOption:${preset.name.lowercase()}") {
                ThemeAccent.selectPalette(context, preset)
            }
        }
        ColorDot(customBrush, "自选", ThemeAccent.isCustom, "AccentOption:custom") {
            if (!ThemeAccent.isCustom) ThemeAccent.select(context, ThemeAccent.palette.colors(false).accent)
        }
    }
    if (ThemeAccent.isCustom) CustomAccentEditor(
        initialColor = ThemeAccent.rawArgb?.let { Color(it) } ?: ThemeAccent.palette.colors(false).accent,
        appliedColor = { ThemeAccent.safeAccent(it, dark = false) },
        hint = "自选颜色在浅色下生效，亮度会自动校正以保证按钮白字可读",
        onColorChange = { ThemeAccent.select(context, it) },
    )
}

@Composable
internal fun ProfileCoverPicker() {
    val context = LocalContext.current
    val dark = AppTheme.darkState
    val accent = AppColors.Accent
    val source = ProfileCoverStyle.source
    val solid = ProfileCoverStyle.fill == ProfileCoverFill.Solid
    fun brush(option: ProfileCoverSource, fill: ProfileCoverFill) = ProfileCoverStyle
        .resolve(null, accent, dark, option, fill).let { Brush.linearGradient(listOf(it.start, it.end)) }

    PickerTitle("「我的」页顶部", "默认跟随头像颜色")
    ColorDots {
        ColorDot(brush(ProfileCoverSource.Default, ProfileCoverFill.Gradient), "默认",
            source == ProfileCoverSource.Default, "ProfileCoverOption:default") {
            ProfileCoverStyle.selectSource(context, ProfileCoverSource.Default)
        }
        listOf(ProfileCoverFill.Gradient to "主题渐变", ProfileCoverFill.Solid to "主题纯色").forEach { (fill, label) ->
            ColorDot(brush(ProfileCoverSource.FollowTheme, fill), label,
                source == ProfileCoverSource.FollowTheme && ProfileCoverStyle.fill == fill,
                "ProfileCoverOption:theme-${fill.name.lowercase()}") {
                ProfileCoverStyle.selectSource(context, ProfileCoverSource.FollowTheme)
                ProfileCoverStyle.selectFill(context, fill)
            }
        }
        ColorDot(customBrush, "自选", source == ProfileCoverSource.Custom, "ProfileCoverOption:custom") {
            ProfileCoverStyle.selectCustom(context, ProfileCoverStyle.customArgb?.let { Color(it) } ?: accent)
        }
    }
    if (source == ProfileCoverSource.Custom) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).testTag("ProfileCoverGradient")
            .toggleable(!solid, role = Role.Switch) {
                ProfileCoverStyle.selectFill(context, if (it) ProfileCoverFill.Gradient else ProfileCoverFill.Solid)
            }, verticalAlignment = Alignment.CenterVertically) {
            Text("渐变", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = !solid, onCheckedChange = null)
        }
        CustomAccentEditor(
            initialColor = ProfileCoverStyle.customArgb?.let { Color(it) } ?: accent,
            appliedColor = { ThemeAccent.safeAccent(it, dark) },
            hint = "颜色会自动校正明暗，保证封面上的白字始终清楚",
            onColorChange = { ProfileCoverStyle.selectCustom(context, it) },
        )
    }
}

@Composable
internal fun WallpaperSettings(onPickWallpaper: () -> Unit) {
    val context = LocalContext.current
    var previewOpen by remember { mutableStateOf(false) }
    Text("全 App 显示为模糊背景；大图会先缩小，只存本机、不上传", color = AppColors.TextSecondary,
        style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = !ThemeWallpaper.busy, onClick = onPickWallpaper) {
            Text(if (ThemeWallpaper.active) "更换" else "从相册选", color = AppColors.AccentInk)
        }
        if (ThemeWallpaper.active) {
            TextButton(onClick = { previewOpen = true }) { Text("全屏预览", color = AppColors.AccentInk) }
            TextButton(enabled = !ThemeWallpaper.busy, onClick = { ThemeWallpaper.remove(context) }) {
                Text("移除", color = AppColors.Danger)
            }
        }
    }
    if (ThemeWallpaper.active) WallpaperAdjustmentControls()
    else if (ThemeWallpaper.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    ThemeWallpaper.error?.let {
        Text(it, color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
    }
    if (previewOpen) WallpaperPreviewDialog(onClose = { previewOpen = false })
}

@Composable
private fun CustomAccentEditor(
    initialColor: Color,
    appliedColor: (Color) -> Color,
    hint: String,
    onColorChange: (Color) -> Unit,
) {
    val initial = ThemeAccent.hsvOf(initialColor)
    var hue by remember { mutableFloatStateOf(initial.hue) }
    var saturation by remember { mutableFloatStateOf(initial.saturation) }
    var value by remember { mutableFloatStateOf(initial.value.coerceIn(0.04f, 1f)) }

    // 点预设 / 恢复默认后滑杆要跟上；拖动滑杆自己写的值与这里一致，不会来回跳。
    LaunchedEffect(initialColor) {
        val hsv = ThemeAccent.hsvOf(initialColor)
        hue = hsv.hue
        saturation = hsv.saturation
        value = hsv.value.coerceIn(0.04f, 1f)
    }

    fun apply(newHue: Float = hue, newSaturation: Float = saturation, newValue: Float = value) {
        val safeHue = newHue.coerceIn(0f, 360f)
        val safeSaturation = newSaturation.coerceIn(0f, 1f)
        val color = Color.hsv(safeHue, safeSaturation, newValue.coerceIn(0.04f, 1f))
        onColorChange(color)
    }

    val current = Color.hsv(hue, saturation, value)
    val applied = appliedColor(current)
    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Swatch(color = current, label = "所选")
            Spacer(Modifier.width(10.dp))
            Swatch(color = applied, label = "实际应用")
            Spacer(Modifier.width(10.dp))
            Text(
                "#${applied.toHex()}",
                color = AppColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            hint,
            color = AppColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        HueTrack()
        Text("色相 ${hue.roundToInt()}°", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Slider(
            value = hue,
            onValueChange = { hue = it; apply(newHue = it) },
            valueRange = 0f..360f,
            colors = accentSliderColors(),
        )
        Text("饱和度 ${(saturation * 100).roundToInt()}%", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Slider(
            value = saturation,
            onValueChange = { saturation = it; apply(newSaturation = it) },
            valueRange = 0f..1f,
            colors = accentSliderColors(),
        )
        Text("明度 ${(value * 100).roundToInt()}%", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Slider(
            value = value,
            onValueChange = { value = it; apply(newValue = it) },
            valueRange = 0.04f..1f,
            colors = accentSliderColors(),
        )
    }
}

@Composable
private fun Swatch(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(color).border(1.dp, AppColors.Divider, CircleShape))
        Text(label, color = AppColors.TextMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun HueTrack() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                        Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000),
                    ),
                ),
            ),
    )
}

@Composable
private fun accentSliderColors() = SliderDefaults.colors(
    thumbColor = AppColors.Accent,
    activeTrackColor = AppColors.Accent,
    inactiveTrackColor = AppColors.ChipIdle,
)

private fun Color.toHex(): String =
    "%02X%02X%02X".format((red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt())
