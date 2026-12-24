package cn.tonglu.app.ui

import cn.tonglu.app.ui.glass.GlassTopBar
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.featureAvailability
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.tools.ToolCatalog
import cn.tonglu.app.ui.tools.ToolDestination
import cn.tonglu.app.ui.tools.ToolEntry
import cn.tonglu.app.ui.tools.ToolGroup
import cn.tonglu.app.ui.tools.ToolLab

@Composable
internal fun rememberToolPreferences(): ToolPreferences {
    val context = LocalContext.current
    val school = LocalSchoolNavigation.current?.school
    return remember(context, school) {
        ToolPreferences(context.getSharedPreferences("campus_entries", Context.MODE_PRIVATE), school)
    }
}

internal class ToolPreferences(private val prefs: SharedPreferences, school: SchoolInfo? = null) {
    private val schoolEntries = ToolCatalog.entriesFor(school).filter { entry ->
        entry.destination.schoolFeature?.let { school.featureAvailability(it).canOpen } ?: true
    }
    val websites = ToolCatalog.websitesFor(school)
    private var visibility by mutableStateOf(
        CampusServices.all.associate { it.id to prefs.getBoolean(it.id, it.defaultVisible) },
    )
    private var savedShortcuts by mutableStateOf(prefs.getStringSet(SHORTCUTS_KEY, null)?.toSet())
    var labEnabled by mutableStateOf(prefs.getStringSet(LAB_KEY, null).orEmpty().toSet())
        private set
    val labCardText: String? get() = ToolLab.labItems(labEnabled).size.takeIf { it > 0 }
        ?.let { "$it 个还在打磨的功能，抢先试" }
    val entries: List<ToolEntry> get() = ToolLab.visibleTools(schoolEntries, labEnabled)

    fun setLabEnabled(id: String, enabled: Boolean) {
        val updated = if (enabled) labEnabled + id else labEnabled - id
        prefs.edit().putStringSet(LAB_KEY, updated).apply()
        labEnabled = updated
    }

    fun labLabel(entry: ToolEntry): String? = "实验室".takeIf { ToolLab.isClosed(entry.id, labEnabled) }

    fun isVisible(entry: ToolEntry): Boolean = visibility[entry.id] != false
    fun canHide(entry: ToolEntry): Boolean = entry.id in visibility

    val visibleEntries: List<ToolEntry> get() = entries.filter(::isVisible)

    fun search(query: String): List<ToolEntry> {
        val keyword = query.trim()
        if (keyword.isEmpty()) return visibleEntries
        return schoolEntries.filter {
            isVisible(it) && (it.title.contains(keyword, ignoreCase = true) ||
                (it == ToolCatalog.classroom && ToolCatalog.classroomMatch(keyword)))
        }
    }

    // 存储沿用共享选择。切校只过滤展示，编辑时不能把当前学校看不见的固定项删掉。
    private val shortcutIds: Set<String> get() {
        val saved = savedShortcuts ?: return visibleEntries.take(ToolCatalog.maxShortcuts).mapTo(linkedSetOf()) { it.id }
        val websites = ToolCatalog.websiteEntries.mapTo(hashSetOf()) { it.id }
        val visibleIds = ToolCatalog.entries.filter(::isVisible).mapTo(hashSetOf()) { it.id }
        return saved.asSequence().filter { visibility[it] != false }.map { id ->
            when (id) {
                ToolDestination.Page.PersonalLibrary.id, ToolDestination.Page.ResumeReading.id ->
                    ToolDestination.Page.Library.id
                in websites -> ToolDestination.Page.CampusWebsites.id
                else -> id
            }
        }.filter { it in visibleIds }.toCollection(linkedSetOf())
    }
    val shortcuts: List<ToolEntry> get() {
        // 仅在展示时过滤，修改别的快捷入口仍保留关闭项。
        val selected = ToolLab.shortcuts(shortcutIds, labEnabled)
        return schoolEntries.filter { it.id in selected }.take(ToolCatalog.maxShortcuts)
    }

    fun isShortcut(entry: ToolEntry): Boolean = entry in shortcuts
    fun canPin(entry: ToolEntry): Boolean {
        if (entry !in entries) return false
        val selected = shortcuts
        return entry in selected || (isVisible(entry) && selected.size < ToolCatalog.maxShortcuts)
    }

    fun setVisible(entry: ToolEntry, visible: Boolean) {
        val selected = shortcutIds
        val updated = when {
            !visible && entry.id in selected -> selected - entry.id
            savedShortcuts != null -> selected
            else -> null
        }
        val editor = prefs.edit().putBoolean(entry.id, visible)
        if (updated != null) editor.putStringSet(SHORTCUTS_KEY, updated)
        editor.apply()
        visibility = visibility + (entry.id to visible)
        savedShortcuts = updated
    }

    fun toggleShortcut(entry: ToolEntry): String? = setShortcut(entry, !isShortcut(entry))

    fun setShortcut(entry: ToolEntry, pinned: Boolean): String? {
        if (pinned && !canPin(entry)) return "首页常用已满，先移除一个"
        val updated = if (pinned) shortcutIds + entry.id else shortcutIds - entry.id
        prefs.edit().putStringSet(SHORTCUTS_KEY, updated).apply()
        savedShortcuts = updated
        return null
    }

    private companion object {
        const val SHORTCUTS_KEY = "home_shortcuts"
        const val LAB_KEY = "lab_enabled"
    }
}

@Composable
@Suppress("DEPRECATION")
internal fun ToolEntryManagement(preferences: ToolPreferences, onDismiss: () -> Unit) {
    OverlayLayerHost(onClose = onDismiss, dialog = true) { close ->
        val view = LocalView.current
        DisposableEffect(view) {
            val window = checkNotNull(view.dialogWindow())
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) {
                window.isStatusBarContrastEnforced = false
                window.isNavigationBarContrastEnforced = false
            }
            onDispose { }
        }
        Box(
            Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                GlassTopBar(Modifier.padding(horizontal = 16.dp)) {
                    BackButton(onClick = close)
                    Text("入口管理", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = close) { Text("完成") }
                }
                Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                    Text("首页最多显示 4 个快捷入口。", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) { Text("首页") }
                        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) { Text("显示") }
                    }
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        ToolGroup.entries.forEach { group ->
                            item(key = group) {
                                Text(group.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(top = 8.dp))
                            }
                            val entries = preferences.entries.filter { it.group == group }
                            val websiteControls = if (group == ToolGroup.Campus) preferences.websites.filter(preferences::canHide) else emptyList()
                            items(entries + websiteControls, key = { it.id }) { entry ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
                                        if (entry !in websiteControls) Checkbox(
                                            checked = preferences.isShortcut(entry),
                                            onCheckedChange = { preferences.setShortcut(entry, it) },
                                            enabled = preferences.canPin(entry),
                                            modifier = Modifier.semantics { contentDescription = "固定${entry.title}到首页" },
                                        )
                                    }
                                    Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
                                        if (preferences.canHide(entry)) {
                                            Switch(
                                                checked = preferences.isVisible(entry),
                                                onCheckedChange = { preferences.setVisible(entry, it) },
                                                modifier = Modifier.semantics { contentDescription = "显示${entry.title}" },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
