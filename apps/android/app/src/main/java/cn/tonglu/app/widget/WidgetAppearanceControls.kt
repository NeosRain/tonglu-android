package cn.tonglu.app.widget

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.components.FilledPillSegments
import kotlin.math.roundToInt

@Composable
internal fun WidgetAppearanceControls(
    appearance: WidgetAppearance,
    enabled: Boolean,
    onChange: (WidgetAppearance) -> Unit,
    onLiveChange: (WidgetAppearance) -> Unit = onChange,
    onPickImage: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("背景", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FilledPillSegments(WidgetBackgroundMode.entries.map { it.label }, appearance.backgroundMode.ordinal, enabled) { index ->
            onChange(appearance.copy(backgroundMode = WidgetBackgroundMode.entries[index]))
        }
        when (appearance.backgroundMode) {
            WidgetBackgroundMode.Theme -> {
                Text("不透明度 ${appearance.opacityPercent}%", style = MaterialTheme.typography.bodyMedium)
                WidgetValueSlider(
                    label = "不透明度",
                    value = appearance.opacityPercent,
                    min = 85,
                    max = 100,
                    suffix = "%",
                    enabled = enabled,
                    onLiveChange = { onLiveChange(appearance.copy(opacityPercent = it)) },
                    onCommit = { onChange(appearance.copy(opacityPercent = it)) },
                )
                Text(
                    "不透明度越低越能看到桌面壁纸。",
                    color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            WidgetBackgroundMode.Solid -> {
                Text("选择底色", style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    WIDGET_SOLID_COLORS.forEachIndexed { index, color ->
                        val selected = appearance.solidIndex == index
                        Box(
                            Modifier.weight(1f).height(48.dp)
                                .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                                    onChange(appearance.copy(solidIndex = index))
                                }
                                .semantics { contentDescription = "纯色 ${index + 1}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            val swatch = if (AppTheme.darkState) Color(color.dark) else Color(color.light)
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).background(swatch)
                                    .border(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) AppColors.Accent else AppColors.Divider,
                                        CircleShape,
                                    ),
                            )
                        }
                    }
                }
            }
            WidgetBackgroundMode.Image -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WidgetBackgroundPreset.entries.forEach { preset ->
                        val selected = !appearance.imagePicked && appearance.preset == preset
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(12.dp))
                                .background(Brush.linearGradient(preset.gradientColors().map { Color(it) }))
                                .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                                    onChange(appearance.copy(
                                        backgroundMode = WidgetBackgroundMode.Image,
                                        imagePicked = false,
                                        preset = preset,
                                    ))
                                }
                                .border(
                                    if (selected) 2.5.dp else 1.dp,
                                    if (selected) AppColors.Accent else AppColors.Divider,
                                    RoundedCornerShape(12.dp),
                                ),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (selected) {
                                Box(
                                    Modifier.padding(bottom = 6.dp).background(AppColors.Accent, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(preset.label, color = AppColors.OnAccent, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                Text("预设渐变", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (appearance.imagePicked) "已从相册选择图片" else "或使用自己的图片",
                        color = AppColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = onPickImage, enabled = enabled) {
                        Text(if (appearance.imagePicked) "更换相册图片" else "从相册选")
                    }
                }
                Text("暗化 ${appearance.darkenPercent}%", style = MaterialTheme.typography.bodyMedium)
                WidgetValueSlider(
                    label = "暗化",
                    value = appearance.darkenPercent,
                    min = 0,
                    max = 70,
                    suffix = "%",
                    enabled = enabled,
                    onLiveChange = { onLiveChange(appearance.copy(darkenPercent = it)) },
                    onCommit = { onChange(appearance.copy(darkenPercent = it)) },
                )
                if (Build.VERSION.SDK_INT >= 31) {
                    Text("模糊 ${appearance.blurPercent}%", style = MaterialTheme.typography.bodyMedium)
                    WidgetValueSlider(
                        label = "模糊",
                        value = appearance.blurPercent,
                        min = 0,
                        max = 100,
                        suffix = "%",
                        enabled = enabled,
                        onLiveChange = { onLiveChange(appearance.copy(blurPercent = it)) },
                        onCommit = { onChange(appearance.copy(blurPercent = it)) },
                    )
                }
            }
        }
        Text("圆角 ${appearance.radiusDp} dp", style = MaterialTheme.typography.bodyMedium)
        WidgetValueSlider(
            label = "圆角",
            value = appearance.radiusDp,
            min = 12,
            max = 28,
            suffix = " dp",
            enabled = enabled,
            onLiveChange = { onLiveChange(appearance.copy(radiusDp = it)) },
            onCommit = { onChange(appearance.copy(radiusDp = it)) },
        )
        Text(
            "圆角需 Android 12 及以上；桌面可能按系统规范调整。",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetValueSlider(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    suffix: String,
    enabled: Boolean,
    onLiveChange: (Int) -> Unit,
    onCommit: (Int) -> Unit,
) {
    var current by remember(value) { mutableIntStateOf(value) }
    val active = if (enabled) AppColors.Accent else AppColors.TextMuted
    val inactive = if (enabled) AppColors.TextMuted else AppColors.Divider
    Slider(
        value = current.toFloat(),
        onValueChange = {
            current = it.roundToInt()
            onLiveChange(current)
        },
        onValueChangeFinished = { onCommit(current) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label$suffix" },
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
                val fraction = (current - min).toFloat() / (max - min)
                if (fraction > 0f) {
                    drawLine(active, Offset(start, y), Offset(start + (end - start) * fraction, y), thick, StrokeCap.Round)
                }
            }
        },
    )
}
