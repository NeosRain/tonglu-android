package cn.tonglu.app.ui.home.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.GlassModalBottomSheet

private val widgetGroups = listOf(
    "校园" to listOf(HomeWidgetType.SCHEDULE, HomeWidgetType.CLASSROOM, HomeWidgetType.CALENDAR, HomeWidgetType.EXAM, HomeWidgetType.TOOLS),
    "生活" to listOf(HomeWidgetType.DIARY),
    "社区" to listOf(HomeWidgetType.COMMUNITY),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeWidgetLibrary(
    added: Set<HomeWidgetType>,
    onDismiss: () -> Unit,
    onAdd: (HomeWidgetType) -> Unit,
) {
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary,
    ) {
        Text("添加小组件", Modifier.padding(horizontal = 20.dp, vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            widgetGroups.forEach { (group, types) ->
                item(key = group) {
                    Text(group, Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.labelLarge, color = AppColors.TextSecondary)
                }
                types.forEach { type ->
                    item(key = type.key) {
                        val installed = type in added
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !installed, role = Role.Button) { onAdd(type) }
                                .alpha(if (installed) .55f else 1f).padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            WidgetThumbnail(type)
                            Column(Modifier.weight(1f)) {
                                Text(type.title, style = MaterialTheme.typography.titleSmall)
                                WidgetCaption(if (installed) "已添加" else type.sizes.joinToString(" · ") { it.label })
                            }
                            Icon(if (installed) Icons.Outlined.Check else Icons.Outlined.Add, null,
                                tint = if (installed) AppColors.TextSecondary else AppColors.AccentInk)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetThumbnail(type: HomeWidgetType) {
    val size = type.sizes.first()
    val icon = when (type) {
        HomeWidgetType.SCHEDULE -> Icons.Outlined.ViewWeek
        HomeWidgetType.CLASSROOM -> Icons.Outlined.MeetingRoom
        HomeWidgetType.CALENDAR -> Icons.Outlined.DateRange
        HomeWidgetType.EXAM -> Icons.Outlined.Event
        HomeWidgetType.COMMUNITY -> Icons.Outlined.Forum
        HomeWidgetType.TOOLS -> Icons.Outlined.GridView
        HomeWidgetType.DIARY -> Icons.Outlined.Edit
    }
    Box(Modifier.size(width = 80.dp, height = 44.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.size(width = (16 * size.columns).dp, height = (16 * size.rows).dp)
                .background(AppColors.ChipIdle, RoundedCornerShape(6.dp)).padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = AppColors.AccentInk, modifier = Modifier.size(12.dp))
            if (size.columns > 2) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(AppColors.AccentInk, RoundedCornerShape(2.dp)))
                Box(Modifier.fillMaxWidth(.65f).height(2.dp).background(AppColors.TextMuted, RoundedCornerShape(2.dp)))
            }
        }
    }
}
