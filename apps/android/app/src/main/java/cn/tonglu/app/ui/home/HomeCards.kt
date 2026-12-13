package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.data.school.TimetableFallback
import cn.tonglu.app.ui.glass.AppSurface
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text

/** 与 HomeScreen 共用的主页配色（提取组件时一并搬出，保持原值）。 */
internal val HomeAccent get() = AppColors.Accent
internal val HomeMuted get() = AppColors.TextMuted

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableFallbackActions(fallback: TimetableFallback, onAdd: () -> Unit, onWakeUp: () -> Unit, onRequest: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = onAdd) { Text(fallback.manualLabel) }
        FilledTonalButton(onClick = onWakeUp) { Text(fallback.wakeUpLabel) }
    }
    TextButton(onClick = onRequest) {
        Text(fallback.requestLabel, color = AppColors.AccentInk, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * 主页的条件卡。从 HomeScreen.kt 原样搬出（执行文档 33 · 阶段 1 · 步骤 3），
 * 只做组件提取：item 顺序、key、尺寸、文案与回调全部不变，不引入注册表（那是阶段 2 的事）。
 *
 * 成绩入口原在这里（一张独立卡），plan/56 §2.4 把它降为周课表标题旁的「成绩 ›」，
 * 实现挪到了 `ScheduleViews.kt` 的 `TimetableCard` 标题行 —— **入口仍在首页，只是不再独占一张卡**。
 */

/** 「是否导入课表和成绩？」提示卡，可关。 */
@Composable
internal fun ImportPromptCard(onImportBoth: () -> Unit, onDismissImportPrompt: () -> Unit) {
    AppSurface {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("顺手把这学期的课表和成绩导进来？", color = AppColors.TextPrimary,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onImportBoth) {
                Text("去导入", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onDismissImportPrompt) {
                Icon(Icons.Outlined.Close, "关闭导入提示", tint = AppColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
