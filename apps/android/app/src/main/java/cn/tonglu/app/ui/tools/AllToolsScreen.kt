package cn.tonglu.app.ui.tools

import android.widget.Toast
import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.ToolEntryManagement
import cn.tonglu.app.ui.ToolPreferences
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation

@Composable
internal fun HomeToolShortcuts(shortcuts: List<ToolEntry>, onOpen: (ToolEntry) -> Unit, openingServiceId: String?) {
    val request = ToolCatalog.homeSiteRequest(LocalSchoolNavigation.current?.school, shortcuts)
    Column {
        Row(Modifier.fillMaxWidth()) {
            shortcuts.forEach { entry -> key(entry.id) {
                ToolTile(entry, onOpen, Modifier.weight(1f), openingServiceId == entry.id)
            } }
            repeat(ToolCatalog.maxShortcuts - shortcuts.size) { Spacer(Modifier.weight(1f)) }
            ToolTile(ToolCatalog.allTools, onOpen, Modifier.weight(1f))
        }
        if (request != null) TextButton(onClick = { onOpen(request) }, modifier = Modifier.fillMaxWidth()) {
            Text("校园网站 · 即将支持", color = AppColors.TextSecondary)
        }
    }
}

@Composable
internal fun AllToolsScreen(
    preferences: ToolPreferences,
    onOpen: (ToolEntry) -> Unit,
    onClose: () -> Unit,
    openingServiceId: String?,
    onAiSearch: (String) -> Unit,
    onLaboratory: () -> Unit,
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val searchOrigin = rememberLaunchSource("tools-ai-search", 10.dp, AppColors.ChipIdle)
    val managementOrigin = rememberLaunchSource("manage-entries", 12.dp, AppColors.CanvasOpaque)
    val entries = preferences.search(search)
    val labCardText = preferences.labCardText
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
                BackButton(onClick = onClose)
                Text("全部工具", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(
                    modifier = Modifier.launchOrigin(managementOrigin),
                    onClick = { managementOrigin.launch { managing = true } },
                ) { Text("入口管理") }
            }
            SearchField(
                value = search,
                onValueChange = { search = it },
                onSubmit = {
                    when {
                        search.isBlank() -> Unit
                        entries.isEmpty() -> searchOrigin.launch { onAiSearch(search) }
                        entries.size == 1 -> searchOrigin.launch { onOpen(entries.single()) }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).launchOrigin(searchOrigin),
                hint = "搜索工具或问 AI",
            )
            if (entries.isEmpty()) {
                Text("没找到工具，按回车问 AI", Modifier.padding(16.dp),
                    color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolGroup.entries.forEach { group ->
                    val rows = entries.filter { it.group == group }.chunked(4)
                    if (rows.isNotEmpty()) {
                        item(key = group.name) {
                            Text(group.title, Modifier.padding(top = 8.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        item(key = "tools-${group.name}") {
                            AppSurface(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 8.dp)) {
                                    rows.forEach { row ->
                                        Row(Modifier.fillMaxWidth()) {
                                            row.forEach { entry -> key(entry.id) {
                                                ToolCell(entry, preferences, onOpen, openingServiceId == entry.id)
                                            } }
                                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (labCardText != null && search.isBlank()) item(key = "laboratory") {
                    val origin = rememberLaunchSource("laboratory", 12.dp)
                    AppSurface(Modifier.fillMaxWidth().launchOrigin(origin), onClick = { origin.launch(onLaboratory) }) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ToolIcon(Icons.Outlined.Science, ToolCatalog.laboratoryTint)
                            Column(Modifier.weight(1f)) {
                                Text("实验室", fontWeight = FontWeight.SemiBold)
                                Text(labCardText, color = AppColors.TextSecondary,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Outlined.ChevronRight, null, tint = AppColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
    if (managing) ToolEntryManagement(preferences) { managing = false }
}

@Composable
private fun RowScope.ToolCell(entry: ToolEntry, preferences: ToolPreferences, onOpen: (ToolEntry) -> Unit, opening: Boolean) {
    val label = preferences.labLabel(entry)
    Box(Modifier.weight(1f)) {
        var expanded by remember { mutableStateOf(false) }
        ToolTile(entry, onOpen, Modifier.fillMaxWidth(), opening, label,
            onLongClick = if (label == null) ({ expanded = true }) else null)
        val context = LocalContext.current
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(if (preferences.isShortcut(entry)) "从首页移除" else "固定到首页") },
                onClick = {
                    expanded = false
                    preferences.toggleShortcut(entry)?.let { message ->
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

@Composable
internal fun ToolIcon(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(modifier.size(size).background(toolIconColor(tint, AppTheme.darkState), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * .5f))
    }
}

@Composable
internal fun ToolTile(
    entry: ToolEntry,
    onOpen: (ToolEntry) -> Unit,
    modifier: Modifier,
    opening: Boolean = false,
    labLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    val schools = LocalSchoolNavigation.current
    val status = labLabel ?: entry.destination.schoolFeature?.let { schools?.access(it)?.label }
    val source = rememberLaunchSource(entry.id, 12.dp, toolIconColor(entry.tint, AppTheme.darkState))
    Column(
        modifier.heightIn(min = 48.dp).clip(shape)
            .combinedClickable(enabled = !opening, role = Role.Button, onLongClick = onLongClick,
                onLongClickLabel = "管理首页快捷入口") { source.launch { onOpen(entry) } }
            .then(if (opening) Modifier.semantics { stateDescription = "打开中" } else Modifier)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ToolIcon(entry.icon, entry.tint, Modifier.launchOrigin(source))
        Text(entry.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = AppColors.TextPrimary)
        status?.let { Text(it, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = AppColors.TextSecondary) }
    }
}

@Composable
internal fun CampusWebsitesScreen(preferences: ToolPreferences, onOpen: (ToolEntry) -> Unit, onClose: () -> Unit) {
    val schools = LocalSchoolNavigation.current
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        GlassTopBar(Modifier.padding(horizontal = 16.dp)) {
            BackButton(onClick = onClose)
            Text("校园网站", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(preferences.websites.filter(preferences::isVisible), key = { it.id }) { entry ->
                    val service = (entry.destination as ToolDestination.Service).service
                    val status = entry.destination.schoolFeature?.let { schools?.access(it)?.label }
                    val source = rememberLaunchSource(entry.id, 12.dp)
                    Surface(
                        onClick = { source.launch { onOpen(entry) } },
                        modifier = Modifier.fillMaxWidth().launchOrigin(source),
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Surface,
                    ) {
                        Row(
                            Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(entry.icon, null, tint = if (status == null) AppColors.AccentInk else AppColors.TextSecondary)
                            Column {
                                Text(entry.title, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                                Text(status ?: service.desc, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
