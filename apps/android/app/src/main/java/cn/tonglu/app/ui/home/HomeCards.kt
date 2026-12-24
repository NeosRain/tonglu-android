package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.timetable.LocalTimetableAppearance
import cn.tonglu.app.ui.timetable.LocalTimetableGlass
import cn.tonglu.app.ui.glass.GlassActionPanel
import cn.tonglu.app.ui.glass.GlassTokens
import androidx.compose.foundation.BorderStroke
import cn.tonglu.app.data.school.TimetableEmptyGuide
import cn.tonglu.app.data.school.TimetableStart
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text

/** 与 HomeScreen 共用的主页配色（提取组件时一并搬出，保持原值）。 */
internal val HomeAccent get() = AppColors.Accent
internal val HomeMuted get() = AppColors.TextMuted

/** 首页空课表：浮在壁纸上的一块面板，一个主按钮加两个等宽次按钮。 */
@Composable
internal fun TimetableEmptyPanel(guide: TimetableEmptyGuide, onStart: (TimetableStart) -> Unit) {
    // 有壁纸时把面板压到下面，露出壁纸；没有壁纸就不留白。
    val top = if (LocalTimetableAppearance.current?.photo != null) 120.dp else 0.dp
    val frame = Modifier.fillMaxWidth().padding(start = 6.dp, top = top, end = 6.dp, bottom = 4.dp)
    val glass = LocalTimetableGlass.current
    if (glass != null) {
        GlassActionPanel(glass.backdrop, frame, style = glass.style, shape = RoundedCornerShape(22.dp)) {
            TimetableEmptyContent(guide, true, onStart)
        }
    } else {
        Box(frame.background(AppColors.SurfaceOpaque.copy(alpha = .93f), RoundedCornerShape(20.dp))) {
            TimetableEmptyContent(guide, false, onStart)
        }
    }
}

@Composable
private fun TimetableEmptyContent(guide: TimetableEmptyGuide, glass: Boolean, onStart: (TimetableStart) -> Unit) {
    val secondary = if (glass) {
        (if (GlassTokens.DarkGlass) GlassTokens.ContainerDark else GlassTokens.ContainerLight).copy(alpha = .5f)
    } else AppColors.ChipIdle
    val border = if (glass) BorderStroke(.5.dp, GlassTokens.ContainerLight.copy(alpha = .42f)) else null
    Column(Modifier.padding(18.dp)) {
        Text("还没有课表", color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(guide.hint, color = if (glass) AppColors.TextPrimary else AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onStart(guide.main) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
            Text(guide.main.label, color = AppColors.OnAccent)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            guide.others.forEach { other ->
                FilledTonalButton(onClick = { onStart(other) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    border = border,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = secondary, contentColor = AppColors.TextPrimary)) {
                    Text(other.label, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
