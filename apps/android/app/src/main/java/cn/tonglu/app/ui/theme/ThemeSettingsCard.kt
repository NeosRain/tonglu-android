package cn.tonglu.app.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.paletteSwatch
import kotlin.math.roundToInt

/**
 * 个人页「外观」卡里的主题设置。
 *
 * 设计口径（用户 2026-10-18：「像酷安/B站那样可选主题色」「颜色可调」「模糊壁纸可调」）：
 * - 预设色是**一排圆形色块 + 选中勾**，点一下全局立即生效并持久化；
 * - 自定义色用 HSV 三根滑杆，实际应用色会自动夹到白字 ≥4.5:1 的亮度区间，
 *   预览里同时显示「所选」和「实际应用」，用户能看出安全校正做了什么；
 * - 壁纸有缩略图、模糊/压暗滑杆、更换/移除，全部只存本机；
 * - 顶部预览面板把当前主题色 + 当前壁纸（含模糊/压暗）合成一张小卡，改哪个都实时变。
 */
@Composable
internal fun ThemeSettingsCard(onPickWallpaper: () -> Unit, onOpenTimetableAppearance: () -> Unit) {
    val context = LocalContext.current
    var customOpen by remember { mutableStateOf(false) }
    var previewOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text("主题设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "每套配色都支持浅色和深色，仅保存在本机",
            color = AppColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )

        WallpaperPreviewCard(onExpand = { previewOpen = true })

        // ---------------------------------------------------------------- 主题色
        Text(
            "配色",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 14.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppPalette.entries.forEach { preset ->
                val selected = !ThemeAccent.isCustom && ThemeAccent.palette == preset
                val sample = paletteSwatch(preset, AppTheme.darkState, selected, AppColors.palette)
                Column(
                    Modifier.widthIn(min = 64.dp).heightIn(min = 48.dp)
                        .selectable(selected, role = Role.RadioButton) {
                            ThemeAccent.selectPalette(context, preset)
                            notice = "已应用「${preset.label}」"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(sample.fill)
                            .border(
                                width = sample.width,
                                color = sample.outline,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Text("✓", color = sample.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        preset.label,
                        color = if (selected) AppColors.TextPrimary else AppColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { customOpen = !customOpen }) {
                Text(if (customOpen) "收起自定义颜色" else "自定义颜色", color = AppColors.Accent)
            }
        }

        if (customOpen) CustomAccentEditor(
            initialColor = ThemeAccent.rawArgb?.let { Color(it) } ?: ThemeAccent.palette.colors(false).accent,
            appliedColor = { ThemeAccent.safeAccent(it, dark = false) },
            hint = "自定义颜色在浅色下生效，亮度会自动校正以保证按钮白字可读",
            onColorChange = { ThemeAccent.select(context, it) },
        )

        // ---------------------------------------------------------------- 我的页顶部颜色
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = AppColors.Divider)
        Spacer(Modifier.height(12.dp))
        ProfileCoverSettings()

        // ---------------------------------------------------------------- 壁纸
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = AppColors.Divider)
        Spacer(Modifier.height(12.dp))
        Text("背景壁纸", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "从相册选图，全 App 显示为模糊背景；大图会先缩小，图片只存本机、不上传",
            color = AppColors.TextMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 96.dp, height = 64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.ChipIdle),
                contentAlignment = Alignment.Center,
            ) {
                val thumb = ThemeWallpaper.sourceImage
                if (ThemeWallpaper.active && thumb != null) {
                    Image(thumb, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Text("未设置", color = AppColors.TextMuted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row {
                    TextButton(enabled = !ThemeWallpaper.busy, onClick = {
                        notice = null
                        onPickWallpaper()
                    }) {
                        Text(if (ThemeWallpaper.active) "更换壁纸" else "选择壁纸", color = AppColors.Accent)
                    }
                    if (ThemeWallpaper.active) {
                        TextButton(enabled = !ThemeWallpaper.busy, onClick = {
                            notice = null
                            ThemeWallpaper.remove(context)
                        }) {
                            Text("移除", color = AppColors.Danger)
                        }
                    }
                }
                Text(
                    if (ThemeWallpaper.active) {
                        "模糊 ${(ThemeWallpaper.blur * 100).roundToInt()}% · 压暗 ${(ThemeWallpaper.dim * 100).roundToInt()}% · 透光 ${(ThemeWallpaper.glass * 100).roundToInt()}%"
                    } else "支持 JPG / PNG / WebP",
                    color = AppColors.TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (ThemeWallpaper.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (ThemeWallpaper.active) {
            WallpaperAdjustmentControls(Modifier.padding(top = 12.dp))
            Text(
                "往左更实、往右更透；可在全屏预览里边看边调，返回后保留设置。",
                color = AppColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        (ThemeWallpaper.error ?: notice)?.let { message ->
            Text(
                message,
                color = if (ThemeWallpaper.error != null) AppColors.Danger else AppColors.TextMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        TextButton(onClick = onOpenTimetableAppearance, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("课表外观", color = AppColors.Accent)
        }
    }
    if (previewOpen) WallpaperPreviewDialog(onClose = { previewOpen = false })

}

@Composable
private fun ProfileCoverSettings() {
    val context = LocalContext.current
    val dark = AppTheme.darkState
    val preview = ProfileCoverStyle.resolve(avatarColor = null, accent = AppColors.Accent, dark = dark)
    val previewDescription = if (preview.start == preview.end) {
        "我的页顶部预览：纯色 #${preview.start.toHex()}"
    } else {
        "我的页顶部预览：渐变 #${preview.start.toHex()} 到 #${preview.end.toHex()}"
    }

    Text("我的页顶部颜色", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Text(
        "只改变「我的」页顶部封面；默认保留原来的渐变并跟随头像颜色",
        color = AppColors.TextMuted,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 4.dp),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(preview.start, preview.end)))
            .testTag("ProfileCoverPreview")
            .semantics { contentDescription = previewDescription }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(34.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = .28f))
                    .border(2.dp, Color.White, CircleShape),
            )
            Text("同学", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ProfileCoverSource.Default to "默认",
            ProfileCoverSource.FollowTheme to "跟随主题色",
            ProfileCoverSource.Custom to "自定义颜色",
        ).forEach { (option, label) ->
            val selected = ProfileCoverStyle.source == option
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) AppColors.Accent else AppColors.ChipIdle)
                    .selectable(selected, role = Role.RadioButton) {
                        if (option == ProfileCoverSource.Custom && ProfileCoverStyle.customArgb == null) {
                            ProfileCoverStyle.selectCustom(context, AppColors.Accent)
                        } else {
                            ProfileCoverStyle.selectSource(context, option)
                        }
                    }
                    .testTag("ProfileCoverOption:${option.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
    val fillEnabled = ProfileCoverStyle.source != ProfileCoverSource.Default
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ProfileCoverFill.Gradient to "渐变",
            ProfileCoverFill.Solid to "纯色",
        ).forEach { (fill, label) ->
            val selected = ProfileCoverStyle.fill == fill && fillEnabled
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) AppColors.Accent else AppColors.ChipIdle)
                    .selectable(selected, enabled = fillEnabled, role = Role.RadioButton) {
                        ProfileCoverStyle.selectFill(context, fill)
                    }
                    .testTag("ProfileCoverFill:${fill.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = when {
                        !fillEnabled -> AppColors.TextMuted
                        selected -> AppColors.OnAccent
                        else -> AppColors.TextPrimary
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
    }
    if (ProfileCoverStyle.source == ProfileCoverSource.Custom) {
        CustomAccentEditor(
            initialColor = ProfileCoverStyle.customArgb?.let { Color(it) } ?: AppColors.Accent,
            appliedColor = { ThemeAccent.safeAccent(it, dark) },
            hint = "顶部颜色会自动校正明暗，保证封面上的白字始终清楚",
            onColorChange = { ProfileCoverStyle.selectCustom(context, it) },
        )
    }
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
