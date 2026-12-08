package cn.tonglu.app.widget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors

@Composable
internal fun WidgetManualGuide(
    rom: WidgetRom,
    pinFailed: Boolean,
    onBack: () -> Unit,
    onHome: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    val appName = stringResource(R.string.app_name)
    val desktopSteps = when (rom) {
        WidgetRom.HyperOS ->
            "双指捏合桌面 → 小部件 → 全部应用。拉到列表底部，打开「安卓小部件」，找到「$appName」并拖到桌面。"
        WidgetRom.ColorOS, WidgetRom.ColorOS16 ->
            "长按桌面空白处 → 卡片/插件。若有「安卓小组件」分类，先打开它，再找到「$appName」并添加所需样式。"
        WidgetRom.OriginOS ->
            "长按桌面空白处进入编辑，打开小组件列表。若有「安卓小组件」分类，先打开它，再查找「$appName」并拖到桌面。"
        WidgetRom.MagicOS ->
            "双指捏合桌面，进入卡片列表。在「经典小工具」或「窗口小工具」中查找「$appName」，选好样式后拖到桌面。"
        WidgetRom.Huawei ->
            "双指捏合桌面，打开「窗口小工具」。如果先看到「服务卡片」，在其中找「窗口小工具」，再查找「$appName」并拖到桌面。"
        WidgetRom.Android ->
            "长按桌面空白处 → 小组件，找到「$appName」。长按所需样式并拖到桌面。"
    }
    val minusOneSteps = when (rom) {
        WidgetRom.HyperOS ->
            "先把小组件加到桌面，再长按它，拖到屏幕最左边缘。等负一屏投放区出现后，把小组件拖进去并松手。若桌面首页右滑也进不了负一屏，请先到桌面设置开启负一屏。"
        WidgetRom.ColorOS, WidgetRom.ColorOS16 ->
            "从桌面首页向右滑打开负一屏，进入卡片编辑。如果列表提供「安卓小组件」并能看到「$appName」，可在这里添加。入口是否开放取决于系统版本。"
        WidgetRom.OriginOS ->
            "从桌面首页向右滑打开负一屏，查看组件编辑列表。若该列表只提供原子组件，此处暂未上架「$appName」，可以先用桌面小组件。"
        WidgetRom.MagicOS, WidgetRom.Huawei ->
            "从桌面首页向右滑打开负一屏，查看卡片编辑列表。如果列表提供 Android 小组件并能看到「$appName」，可在这里添加。入口是否开放取决于系统版本。"
        WidgetRom.Android ->
            "若你的桌面有负一屏，请打开该页的卡片编辑。能选择 Android 小组件时，可在列表里查找「$appName」。"
    }

    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize(), color = AppColors.Canvas) {
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                Text("手动添加小组件", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (pinFailed) {
                    Text("尚未确认添加。你可以按下方步骤手动添加。", color = AppColors.TextSecondary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("桌面", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    WidgetGuideDiagram("桌面", Icons.Outlined.Home, "小组件", Icons.Outlined.Widgets)
                    Text(desktopSteps, style = MaterialTheme.typography.bodyMedium)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("负一屏", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (rom == WidgetRom.HyperOS) {
                        WidgetGuideDiagram("左侧投放区", Icons.Outlined.Home, "小组件", Icons.Outlined.Widgets, moveLeft = true)
                    } else {
                        WidgetGuideDiagram("负一屏", Icons.Outlined.Home, "卡片编辑", Icons.Outlined.Widgets)
                    }
                    Text(minusOneSteps, style = MaterialTheme.typography.bodyMedium)
                }
                if (rom == WidgetRom.HyperOS) {
                    Text(
                        "部分小米系统会用「桌面快捷方式」权限控制一键添加的确认卡。" +
                            "如果支持一键添加的桌面未弹出确认卡，可在本应用的「权限管理 → 其他权限」中允许这项权限。" +
                            "手动添加无需开启。",
                        color = AppColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (onSettings != null) {
                    OutlinedButton(onClick = onSettings, modifier = Modifier.heightIn(min = 48.dp)) { Text("应用权限设置") }
                }
                if (onHome != null) {
                    Button(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("去桌面") }
                }
            }
        }
    }
}

@Composable
private fun WidgetGuideDiagram(
    start: String,
    startIcon: ImageVector,
    end: String,
    endIcon: ImageVector,
    moveLeft: Boolean = false,
) {
    Surface(shape = RoundedCornerShape(12.dp), color = AppColors.Surface) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(startIcon, null, tint = AppColors.Accent)
                Text(start, style = MaterialTheme.typography.labelMedium)
            }
            Icon(
                if (moveLeft) Icons.AutoMirrored.Outlined.ArrowBack else Icons.AutoMirrored.Outlined.ArrowForward,
                null, tint = AppColors.TextSecondary,
            )
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(endIcon, null, tint = AppColors.Accent)
                Text(end, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
