package cn.tonglu.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.launchClickable

/*
 * 设置页统一样式（issue #126，方案 A）：标题在顶栏，组名在卡片外，行自动加分隔线。
 * 设置里的新页面都用这里的组件，不要另写卡片和行。
 */

internal val SettingsCardShape = RoundedCornerShape(20.dp)

/** 顶栏标题的唯一样式。 */
@Composable
internal fun SettingsTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, color = AppColors.TextPrimary,
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun SettingsTopBar(
    title: String, onBack: () -> Unit, modifier: Modifier = Modifier, backEnabled: Boolean = true,
    backDescription: String = "返回", actions: @Composable RowScope.() -> Unit = {},
) {
    GlassTopBar(modifier.padding(horizontal = 8.dp)) {
        BackButton(onClick = onBack, enabled = backEnabled, contentDescription = backDescription)
        SettingsTitle(title, Modifier.weight(1f))
        actions()
    }
}

/** 一组设置。content 里的每个直接子项算一行，行与行之间自动画分隔线。 */
@Composable
internal fun SettingsGroup(
    title: String? = null, modifier: Modifier = Modifier, footer: String? = null, content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) Text(title, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).semantics { heading() },
            color = AppColors.TextSecondary, style = MaterialTheme.typography.labelLarge)
        Surface(Modifier.fillMaxWidth(), shape = SettingsCardShape,
            color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
            var dividers by remember { mutableStateOf(emptyList<Int>()) }
            val line = AppColors.Divider
            Layout(content, Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                val inset = 16.dp.toPx()
                dividers.forEach { y ->
                    drawLine(line, Offset(inset, y.toFloat()), Offset(size.width - inset, y.toFloat()), 1.dp.toPx())
                }
            }) { measurables, constraints ->
                val rows = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
                var y = 0
                val tops = rows.map { row -> y.also { y += row.height } }
                dividers = rows.indices.filter { rows[it].height > 0 && tops[it] > 0 }.map { tops[it] }
                layout(constraints.maxWidth, y) { rows.forEachIndexed { i, row -> row.placeRelative(0, tops[i]) } }
            }
        }
        if (footer != null) SettingsNote(footer, Modifier.padding(top = 8.dp))
    }
}

/** 卡片外的说明小字。 */
@Composable
internal fun SettingsNote(text: String, modifier: Modifier = Modifier, color: Color = AppColors.TextSecondary) {
    Text(text, modifier.padding(horizontal = 16.dp), color = color, style = MaterialTheme.typography.bodySmall)
}

/** 组里放不成一行的内容：选择器、输入框、说明。 */
@Composable
internal fun SettingsBlock(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun SettingsRowFrame(
    title: String, summary: String?, modifier: Modifier, enabled: Boolean, titleColor: Color,
    icon: ImageVector?, tint: Color, trailing: @Composable RowScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).alpha(if (enabled) 1f else .45f)
        .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) Surface(Modifier.size(38.dp), shape = RoundedCornerShape(12.dp), color = tint) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = Color.White) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = titleColor, style = MaterialTheme.typography.bodyLarge)
            if (!summary.isNullOrBlank()) Text(summary, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        trailing()
    }
}

@Composable
private fun SettingsChevron(rotation: Float = 0f) {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
        Modifier.size(22.dp).graphicsLayer { rotationZ = rotation }, tint = AppColors.TextMuted)
}

/** 普通行：可点就带「›」。[action] 是删除、清理这类当场执行的动作，写动词、不带箭头。 */
@Composable
internal fun SettingsRow(
    title: String, summary: String? = null, icon: ImageVector? = null, tint: Color = Color.Unspecified,
    value: String? = null, action: String? = null, danger: Boolean = false, enabled: Boolean = true,
    /** 需要「从这一行展开」转场的页面传入来源键。 */
    launchKey: String? = null, onClick: (() -> Unit)? = null,
) {
    val click = when {
        onClick == null -> Modifier
        launchKey != null -> Modifier.launchClickable(launchKey, enabled = enabled, onClick = onClick)
        else -> Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    SettingsRowFrame(title, summary, click, enabled,
        if (danger && action == null) AppColors.Danger else AppColors.TextPrimary, icon, tint) {
        if (value != null) Text(value, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        if (action != null) Text(action, color = if (danger) AppColors.Danger else AppColors.AccentInk,
            style = MaterialTheme.typography.bodyMedium)
        else if (onClick != null) SettingsChevron()
    }
}

/** 单独一行居中的动作，例如退出登录。 */
@Composable
internal fun SettingsActionRow(title: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(title, Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled) 1f else .45f).padding(16.dp), color = if (danger) AppColors.Danger else AppColors.AccentInk,
        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

@Composable
internal fun SettingsSwitchRow(
    title: String, summary: String? = null, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit,
) {
    SettingsRowFrame(title, summary,
        Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        enabled, AppColors.TextPrimary, null, Color.Unspecified) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun SettingsRadioRow(
    title: String, summary: String? = null, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit,
) {
    SettingsRowFrame(title, summary, Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        enabled, AppColors.TextPrimary, null, Color.Unspecified) {
        RadioButton(selected = selected, onClick = null, enabled = enabled,
            colors = RadioButtonDefaults.colors(selectedColor = AppColors.Accent, unselectedColor = AppColors.TextSecondary))
    }
}
