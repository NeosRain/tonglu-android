package cn.tonglu.app.ui.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.ToolEntryManagement
import cn.tonglu.app.ui.ToolPreferences
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

@Composable
internal fun HomeToolShortcuts(shortcuts: List<ToolEntry>, onOpen: (ToolEntry) -> Unit, openingServiceId: String?) {
    Row(Modifier.fillMaxWidth()) {
        shortcuts.forEach { entry -> key(entry.id) {
            ToolTile(entry, onOpen, Modifier.weight(1f), openingServiceId == entry.id)
        } }
        repeat(ToolCatalog.maxShortcuts - shortcuts.size) { Spacer(Modifier.weight(1f)) }
        ToolTile(ToolCatalog.classroom, onOpen, Modifier.weight(1f))
        ToolTile(ToolCatalog.allTools, onOpen, Modifier.weight(1f))
    }
}

@Composable
internal fun AllToolsScreen(
    preferences: ToolPreferences,
    onOpen: (ToolEntry) -> Unit,
    onClose: () -> Unit,
    openingServiceId: String?,
    onAiSearch: (String) -> Unit,
) {
    var managing by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val searchOrigin = rememberLaunchSource("tools-ai-search", 10.dp, AppColors.ChipIdle)
    val managementOrigin = rememberLaunchSource("manage-entries", 12.dp, AppColors.CanvasOpaque)
    val classroomMatch = ToolCatalog.classroomMatch(search)
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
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
                    if (classroomMatch) searchOrigin.launch { onOpen(ToolCatalog.classroom) }
                    else searchOrigin.launch { onAiSearch(search) }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).launchOrigin(searchOrigin),
                hint = "找空教室、搜索学习资料或问 AI",
            )
            val entries = if (classroomMatch) listOf(ToolCatalog.classroom) else preferences.visibleEntries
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
                        items(rows, key = { it.first().id }) { row ->
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { entry -> key(entry.id) {
                                    ToolTile(entry, onOpen, Modifier.weight(1f), openingServiceId == entry.id)
                                } }
                                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (managing) ToolEntryManagement(preferences) { managing = false }
}

@Composable
internal fun ToolTile(entry: ToolEntry, onOpen: (ToolEntry) -> Unit, modifier: Modifier, opening: Boolean = false) {
    val shape = RoundedCornerShape(12.dp)
    val fill = entry.tone.color(AppTheme.darkState)
    val source = rememberLaunchSource(entry.id, 12.dp, fill)
    Column(
        modifier.heightIn(min = 48.dp).clip(shape)
            .clickable(enabled = !opening, role = Role.Button) { source.launch { onOpen(entry) } }
            .then(if (opening) Modifier.semantics { stateDescription = "打开中" } else Modifier)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(44.dp).launchOrigin(source).background(fill, shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(entry.icon, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(22.dp))
        }
        Text(entry.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = AppColors.TextPrimary)
    }
}

@Composable
internal fun CampusWebsitesScreen(preferences: ToolPreferences, onOpen: (ToolEntry) -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
            Text("校园网站", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(ToolCatalog.websiteEntries.filter(preferences::isVisible), key = { it.id }) { entry ->
                val service = (entry.destination as ToolDestination.Service).service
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
                        Icon(entry.icon, null, tint = AppColors.AccentInk)
                        Column {
                            Text(entry.title, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                            Text(service.desc, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
