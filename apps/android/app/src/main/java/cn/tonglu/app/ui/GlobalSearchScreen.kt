package cn.tonglu.app.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.*
import cn.tonglu.app.ui.classroom.*
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.tools.ToolCatalog
import cn.tonglu.app.ui.tools.ToolEntry
import kotlinx.coroutines.delay

@Composable
internal fun GlobalSearchEntry(modifier: Modifier, enabled: Boolean, open: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).launchClickable("global-search", 20.dp, enabled, open),
        contentAlignment = Alignment.Center) {
        SearchField("", {}, enabled = false, hint = "搜课程、教室、老师、工具、书、帖", appGlass = true)
    }
}

private fun searchFailure(label: String): (Exception) -> Unit = { error ->
    Log.w("GlobalSearch", "$label 加载失败（${error.javaClass.simpleName}）")
}

@Composable
internal fun GlobalSearchScreen(
    owner: String, courses: List<CourseDto>, week: Int?, preferences: ToolPreferences, classroomsEnabled: Boolean,
    remote: (suspend (String) -> GlobalSearchResponse)?,
    onClose: () -> Unit, onTool: (ToolEntry) -> Unit, onCourse: (String) -> Unit,
    onBook: (String) -> Unit, onPost: (String) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("global_search", Context.MODE_PRIVATE) }
    var recent by remember(owner) { mutableStateOf(prefs.getString(owner, null)?.lines().orEmpty()) }
    fun save(items: List<String>) {
        recent = items
        prefs.edit().putString(owner, items.takeIf { it.isNotEmpty() }?.joinToString("\n")).apply()
    }
    val api = remember { ApiFactory.createService(ClassroomApi::class.java) }
    var rooms by remember(classroomsEnabled) { mutableStateOf<ClassroomResults?>(null) }
    var selectedRoom by remember(classroomsEnabled) { mutableStateOf<ClassroomRoom?>(null) }
    LaunchedEffect(classroomsEnabled) {
        if (classroomsEnabled) rooms = loadSearchGroup(searchFailure("空教室")) {
            ClassroomQuery(campusDates().first, ClassroomPeriodSelection(), null, false).run(api)
        }?.takeIf { it.emptyState() == null && it.week != null }
    }
    val free = remember(rooms) {
        rooms?.buildings.orEmpty().flatMap { building ->
            building.rooms.orEmpty().mapNotNull { room ->
                val id = room.id ?: return@mapNotNull null
                val status = when (room.state()) {
                    ClassroomRoomState.Free -> "当前空闲"
                    ClassroomRoomState.LikelyFree -> "大概率空闲"
                    else -> return@mapNotNull null
                }
                SearchItem(SearchGroup.Room, id, "${building.name.orEmpty()} ${room.room.orEmpty()}", status) to room
            }
        }
    }
    selectedRoom?.let { room ->
        ClassroomWeekSheet(api, room, requireNotNull(rooms?.week), emptyList()) { selectedRoom = null }
    }

    var input by remember { mutableStateOf("") }
    val q = input.trim()
    var ready by remember(q) { mutableStateOf(false) }
    var hits by remember(q, remote != null) { mutableStateOf<List<SearchItem>?>(null) }
    var loading by remember(q, remote != null) { mutableStateOf(remote != null) }
    var filter by remember(q, remote != null) { mutableStateOf<SearchGroup?>(null) }
    LaunchedEffect(q, remote != null) {
        if (q.isEmpty()) return@LaunchedEffect
        delay(300)
        ready = true
        if (recent.firstOrNull() != q) save(addRecent(recent, q))
        if (remote != null) {
            hits = loadSearchGroup(searchFailure("二手书和帖子")) {
                val response = remote(q)
                response.books.map { SearchItem(SearchGroup.Book, it.id, it.title, it.subtitle) } +
                    response.posts.map { SearchItem(SearchGroup.Post, it.id, it.title, it.subtitle) }
            }
            loading = false
        }
    }
    val tools = if (ready) preferences.search(q) else emptyList()
    val local = remember(ready, q, courses, free, tools, preferences.labEnabled) {
        if (!ready) emptyList() else {
            val lessons = courses.map { SearchItem(SearchGroup.Course, it.id, it.name, it.teacher.orEmpty(), it.location.orEmpty()) }
            searchCourses(q, lessons) +
                free.map { it.first }.filter { it.title.contains(q, true) } +
                tools.map { SearchItem(SearchGroup.Tool, it.id, it.title, preferences.labLabel(it).orEmpty()) }
        }
    }
    val results = remember(local, hits) { SearchResults(local, hits) }
    fun open(item: SearchItem) {
        when (item.group) {
            SearchGroup.Course, SearchGroup.Teacher -> onCourse(item.id)
            SearchGroup.Tool -> onTool(tools.first { it.id == item.id })
            SearchGroup.Room -> selectedRoom = free.first { it.first.id == item.id }.second
            SearchGroup.Book -> onBook(item.id)
            SearchGroup.Post -> onPost(item.id)
        }
    }

    Column(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding().imePadding()
        .padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(input, { input = it.replace('\n', ' ') }, Modifier.weight(1f),
                hint = "搜课程、教室、老师、工具、书、帖", focusOnOpen = true)
            TextButton(onClick = onClose) { Text("取消", color = AppColors.AccentInk) }
        }
        if (q.isEmpty()) {
            val next = remember(courses, week) {
                ScheduleBoard.nextInDays(courses, ScheduleText.todayWeekday(), week, ScheduleText.nowMinutes())
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (recent.isNotEmpty()) item {
                    AppSurface(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("最近搜索", Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { save(emptyList()) }) { Text("清空", color = AppColors.TextSecondary) }
                        }
                        FlowRow(Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            recent.forEach { SearchChip(it, false, outlined = true) { input = it } }
                        }
                    }
                }
                if (next != null) item {
                    AppSurface(Modifier.fillMaxWidth(), onClick = { onCourse(next.first.id) }) {
                        SearchRow(SearchItem(SearchGroup.Course, next.first.id, next.first.name,
                            "下节课 · ${ScheduleBoard.gapText(next.second)}", next.first.location.orEmpty()))
                    }
                }
                if (rooms != null) item {
                    AppSurface(Modifier.fillMaxWidth(), onClick = { onTool(ToolCatalog.classroom) }) {
                        SearchRow(SearchItem(SearchGroup.Room, "", "现在的空教室", "${free.size} 间可选"))
                    }
                }
            }
        } else if (ready) key(q) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SearchChip("全部 ${results.count(null)}", filter == null) { filter = null }
                SearchGroup.entries.forEach { group ->
                    if (hits != null || group != SearchGroup.Book && group != SearchGroup.Post) {
                        SearchChip("${group.label} ${results.count(group)}", filter == group) { filter = group }
                    }
                }
            }
            key(filter) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                    if (results.count(filter) == 0) item {
                        Text(if (loading && filter == null) "搜索中…" else "没有找到相关结果",
                            Modifier.padding(vertical = 24.dp), color = AppColors.TextSecondary)
                    }
                    results.groups(filter).forEach { (group, items) ->
                        item(key = group) {
                            var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                            AppSurface(Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(start = 14.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val title = when (group) {
                                        SearchGroup.Room -> "空教室"
                                        SearchGroup.Book -> "二手书"
                                        SearchGroup.Post -> "帖子"
                                        else -> group.label
                                    }
                                    Text("$title · ${items.size}", Modifier.weight(1f), color = AppColors.AccentInk,
                                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    if (items.size > 3) TextButton(onClick = { expanded = !expanded }) {
                                        Text(if (expanded) "收起" else "更多", color = AppColors.TextSecondary)
                                    }
                                }
                                (if (expanded) items else items.take(3)).forEach { hit ->
                                    SearchRow(hit, Modifier.clickable { open(hit) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchChip(label: String, selected: Boolean, outlined: Boolean = false, click: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(onClick = click), contentAlignment = Alignment.Center) {
        val shape = if (outlined) Modifier.border(1.dp, AppColors.TextSecondary.copy(alpha = 0.3f), CircleShape)
            else Modifier.background(if (selected) AppColors.Accent else AppColors.ChipIdle, CircleShape)
        Text(label, shape.padding(horizontal = 12.dp, vertical = 7.dp), color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchRow(item: SearchItem, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(item.title, color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val detail = listOf(item.subtitle, item.location).filter { it.isNotBlank() }.joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, color = AppColors.TextSecondary, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(item.group.action, color = AppColors.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
