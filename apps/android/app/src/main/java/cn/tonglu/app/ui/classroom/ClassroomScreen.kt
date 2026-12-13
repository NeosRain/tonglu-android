package cn.tonglu.app.ui.classroom

import android.app.DatePickerDialog
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomBuilding
import cn.tonglu.app.data.ClassroomMeta
import cn.tonglu.app.data.ClassroomRoom
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassModalBottomSheet
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.glass.glassTopEdgeFade
import cn.tonglu.app.ui.glass.topBarScrollPx
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassroomScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val api = remember { ApiFactory.createService(ClassroomApi::class.java) }
    val cache = remember(context) { ClassroomCache(context) }
    val (today, tomorrow) = campusDates()
    var date by rememberSaveable { mutableStateOf(today) }
    var anchor by rememberSaveable { mutableStateOf<Int?>(null) }
    var location by remember(cache) { mutableStateOf(cache.location()) }
    fun choose(value: ClassroomLocation) {
        location = value
        cache.saveLocation(value)
    }
    fun pick(value: ClassroomLocation) {
        value.building?.let { cache.recordUse(it) }
        choose(value)
    }
    var includeLabs by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<ClassroomRoom?>(null) }
    val selection = ClassroomPeriodSelection(anchor)
    val highlighted = if (date != today && anchor == null) selection.select(1) else selection
    val query = ClassroomQuery(date, selection, location.building, includeLabs)
    var loaded by remember(query, retry) { mutableStateOf<ClassroomSnapshot?>(null) }
    var lastMeta by remember { mutableStateOf<ClassroomMeta?>(null) }
    var failed by remember(query, retry) { mutableStateOf(false) }

    LaunchedEffect(query, retry) {
        try {
            val results = query.run(api)
            val meta = api.meta()
            check(meta.code == results.termCode) { "学期已切换，请重新查询" }
            val buildings = meta.buildings.orEmpty()
            val selected = buildings.firstOrNull { it.code == query.building }
            if (query.building != null && selected == null) {
                lastMeta = meta
                choose(ClassroomLocation())
                return@LaunchedEffect
            }
            if (selected != null && selected.campus != location.campus) {
                choose(ClassroomLocation(selected.campus, selected.code))
            } else if (location.campus != null && buildings.none { it.campus == location.campus }) {
                choose(ClassroomLocation())
            }
            val snapshot = ClassroomSnapshot(query, meta, results, System.currentTimeMillis())
            cache.save(snapshot)
            lastMeta = meta
            loaded = snapshot
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Log.w("Classroom", "查询空教室失败", error)
            loaded = cache.find(query)
            loaded?.let { lastMeta = it.meta }
            failed = true
        }
    }

    val meta = loaded?.meta ?: lastMeta
    val buildings = meta?.buildings.orEmpty()
    val row = remember(buildings, location) {
        buildingChips(buildings, location, buildings.mapNotNull { it.code }.associateWith(cache::usage))
    }
    val results = loaded?.results?.let { result ->
        if (!row.showCampus || location.campus == null || location.building != null) result else {
            val codes = buildings.inCampus(location.campus).map { it.code }.toSet()
            result.copy(buildings = result.buildings.orEmpty().filter { it.code in codes })
        }
    }
    val emptyState = results?.emptyState()
    val skeletonRows = classroomSkeletonRows(loaded != null, failed)
    fun selectDate(value: String) {
        date = value
        anchor = null
    }

    val backdrop = rememberLayerBackdrop()
    val scroll = rememberLazyListState()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val topInset = safe.calculateTopPadding() + GlassTokens.TopBarInsetDp.dp
    Box(Modifier.fillMaxSize().background(AppColors.CanvasOpaque)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().glassTopEdgeFade(topInset).layerBackdrop(backdrop)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            state = scroll,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = safe.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("filters") {
                Column(Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)) {
                    if (meta?.code != null) BuildingFilter(buildings, row, location, ::pick)
                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        DateFilter(date, today, tomorrow, ::selectDate)
                        if (meta?.code != null) {
                            Row(Modifier.selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                                if (date == today) {
                                    ClassroomChip(stringResource(R.string.classroom_now), highlighted.isSelected(null)) {
                                        anchor = null
                                        retry++
                                    }
                                }
                                meta.bigPeriods.orEmpty().forEach { period ->
                                    val no = period.no ?: return@forEach
                                    val label = when (no) {
                                        CLASSROOM_AFTER_CLASS -> "课后"
                                        5 -> "晚课"
                                        else -> "${no * 2 - 1}-${no * 2}"
                                    }
                                    ClassroomChip(label, highlighted.isSelected(no)) {
                                        anchor = selection.select(no).anchor
                                    }
                                }
                            }
                        }
                    }
                }
            }
            items(skeletonRows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) {
                        Spacer(Modifier.weight(1f).height(44.dp).background(AppColors.ChipIdle, RoundedCornerShape(8.dp)))
                    }
                }
            }
            if (failed) item("connection") {
                Column {
                    val cached = loaded
                    Text(
                        if (cached == null) stringResource(R.string.classroom_query_failed)
                        else stringResource(R.string.classroom_cached, classroomDateFormat("MM-dd HH:mm").format(Date(cached.savedAt))),
                        color = AppColors.TextSecondary,
                    )
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.classroom_retry), color = AppColors.AccentInk) }
                }
            }
            if (emptyState != null) item("empty") {
                val label = when (emptyState) {
                    ClassroomEmptyState.NoTerm -> R.string.classroom_no_term
                    ClassroomEmptyState.OutOfTerm -> R.string.classroom_out_of_term
                    ClassroomEmptyState.DayOver -> R.string.classroom_day_over
                    ClassroomEmptyState.NoRooms -> R.string.classroom_no_rooms
                }
                Column {
                    Text(stringResource(label), color = AppColors.TextPrimary)
                    if (emptyState == ClassroomEmptyState.DayOver) {
                        TextButton(onClick = { selectDate(tomorrow) }) {
                            Text(stringResource(R.string.classroom_query_tomorrow), color = AppColors.AccentInk)
                        }
                    }
                }
            }
            if (results != null && emptyState == null) item("legend") {
                ClassroomRoomLegend(Modifier.fillMaxWidth())
            }
            results?.buildings.orEmpty().forEach { group ->
                item("building-${group.code}") {
                    ClassroomBuildingRooms(group) { detail = it }
                }
            }
            if (results?.termCode != null) item("source") {
                Text(stringResource(if (results.termCode == "2026-2027-1") R.string.classroom_source_first else R.string.classroom_source),
                    modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
            }
        }
        GlassTopBar(backdrop, scrollOffsetPx = { scroll.topBarScrollPx() }) {
            BackButton(onClick = onClose, contentDescription = stringResource(R.string.classroom_back))
            Text(stringResource(R.string.classroom_title), style = MaterialTheme.typography.titleLarge, color = AppColors.TextPrimary)
            val weekday = results?.weekday
            val week = results?.week
            if (week != null && weekday != null && emptyState != ClassroomEmptyState.OutOfTerm) {
                Text(stringResource(R.string.classroom_weekday, week, stringArrayResource(R.array.classroom_weekdays)[weekday - 1]),
                    Modifier.padding(start = 6.dp).weight(1f), color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Spacer(Modifier.weight(1f))
            Row(Modifier.toggleable(includeLabs, role = Role.Switch) { includeLabs = it }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("实验室", style = MaterialTheme.typography.labelSmall, color = AppColors.TextPrimary)
                Switch(checked = includeLabs, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedThumbColor = AppColors.OnAccent,
                        checkedTrackColor = AppColors.Accent))
            }
            IconButton(onClick = { retry++ }, enabled = skeletonRows == 0) {
                Icon(Icons.Outlined.Refresh, stringResource(R.string.classroom_refresh), tint = AppColors.AccentInk)
            }
        }
    }

    val week = results?.week
    val room = detail
    if (room != null && week != null) ClassroomWeekSheet(api, room, week, meta?.bigPeriods.orEmpty()) {
        OverlayDismissGuard.arm()
        detail = null
    }
}

@Composable
private fun ClassroomChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).selectable(selected, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            Modifier.background(if (selected) AppColors.Accent else AppColors.ChipIdle, RoundedCornerShape(20.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private fun showClassroomDatePicker(context: Context, date: String, select: (String) -> Unit) {
    val format = classroomDateFormat("yyyy-MM-dd")
    val initial = Calendar.getInstance(campusZone).apply { time = requireNotNull(format.parse(date)) }
    val theme = if (AppTheme.darkState) android.R.style.Theme_Material_Dialog_Alert
        else android.R.style.Theme_Material_Light_Dialog_Alert
    DatePickerDialog(context, theme, { _, year, month, day ->
        val chosen = Calendar.getInstance(campusZone).apply { clear(); set(year, month, day) }
        select(format.format(chosen.time))
    }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).apply {
        setOnDismissListener { OverlayDismissGuard.arm() }
        show()
    }
}

private class ClassroomCache(context: Context) {
    private val prefs = context.getSharedPreferences("classroom_last_result", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun location() = try {
        restoreLocation(prefs.getString("location", null), gson)
    } catch (error: JsonParseException) {
        Log.w("Classroom", "无法读取楼栋选择", error)
        ClassroomLocation()
    }

    fun saveLocation(location: ClassroomLocation) {
        prefs.edit().putString("location", location.encode(gson)).apply()
    }

    fun usage(code: String) = prefs.getInt("usage:$code", 0)

    fun recordUse(code: String) {
        prefs.edit().putInt("usage:$code", usage(code) + 1).apply()
    }

    fun find(query: ClassroomQuery): ClassroomSnapshot? = try {
        prefs.getString("snapshot", null)?.let { gson.fromJson(it, ClassroomSnapshot::class.java) }
            ?.takeIf { it.query == query }
    } catch (error: JsonParseException) {
        Log.w("Classroom", "无法读取上次查询缓存", error)
        null
    }

    fun save(snapshot: ClassroomSnapshot) {
        prefs.edit().putString("snapshot", gson.toJson(snapshot)).apply()
    }
}

@Composable
private fun DateFilter(date: String, today: String, tomorrow: String, select: (String) -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val todayLabel = stringResource(R.string.classroom_today)
    val tomorrowLabel = stringResource(R.string.classroom_tomorrow)
    val label = when (date) {
        today -> todayLabel
        tomorrow -> tomorrowLabel
        else -> date.takeLast(5)
    }
    Box {
        ClassroomChip("$label ▾", false) { expanded = true }
        DropdownMenu(expanded, { expanded = false }, containerColor = AppColors.SurfaceOpaque) {
            DropdownMenuItem(text = { Text(todayLabel, color = AppColors.TextPrimary) }, onClick = {
                expanded = false
                select(today)
            })
            DropdownMenuItem(text = { Text(tomorrowLabel, color = AppColors.TextPrimary) }, onClick = {
                expanded = false
                select(tomorrow)
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.classroom_choose_date), color = AppColors.TextPrimary) },
                onClick = {
                    expanded = false
                    showClassroomDatePicker(context, date, select)
                })
        }
    }
}

private enum class BuildingPicker { Campus, Search }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildingFilter(
    buildings: List<ClassroomBuilding>,
    row: BuildingChips,
    location: ClassroomLocation,
    choose: (ClassroomLocation) -> Unit,
) {
    var picker by remember { mutableStateOf<BuildingPicker?>(null) }
    val all = buildings.inCampus(null)
    val currentCampus = location.campus.takeIf { row.showCampus }
    val scroll = rememberScrollState()
    LaunchedEffect(location) { scroll.scrollTo(0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (row.showCampus) {
            ClassroomChip("${currentCampus ?: "全部校区"} ▾", false) { picker = BuildingPicker.Campus }
        }
        row.chips.forEach { chip ->
            ClassroomChip(chip.label, chip.selected) {
                val campus = all.firstOrNull { it.code == chip.code }?.campus ?: currentCampus
                choose(ClassroomLocation(campus, chip.code))
            }
        }
        if (row.more) ClassroomChip("更多", false) { picker = BuildingPicker.Search }
    }

    val mode = picker ?: return
    fun close() {
        OverlayDismissGuard.arm()
        picker = null
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    GlassModalBottomSheet(::close, sheet, AppColors.SurfaceOpaque, AppColors.TextPrimary) {
        var campus by remember { mutableStateOf(currentCampus) }
        var keyword by remember { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        val matches = all.inCampus(campus).searchBuildings(keyword)
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Text(if (row.showCampus) "选择校区与楼栋" else "选择楼栋", style = MaterialTheme.typography.titleMedium)
            if (row.showCampus) Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ClassroomChip("全部校区", campus == null) { campus = null }
                all.map { it.campus }.distinct().forEach { label ->
                    ClassroomChip(label, label == campus) { campus = label }
                }
            }
            BasicTextField(keyword, { keyword = it }, Modifier.fillMaxWidth().focusRequester(focus)
                .background(AppColors.ChipIdle, RoundedCornerShape(12.dp)).padding(12.dp),
                singleLine = true, cursorBrush = SolidColor(AppColors.Accent),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextPrimary),
                decorationBox = { input ->
                    Box {
                        if (keyword.isEmpty()) Text("搜索楼栋名称", color = AppColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium)
                        input()
                    }
                })
            if (mode == BuildingPicker.Search) LaunchedEffect(Unit) { focus.requestFocus() }
            val list = rememberLazyListState()
            LaunchedEffect(campus, keyword) { list.scrollToItem(0) }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), state = list,
                contentPadding = PaddingValues(bottom = 20.dp)) {
                if (keyword.isBlank()) item {
                    Text("${campus ?: "全部校区"} · 全部楼栋（${matches.size} 栋）",
                        Modifier.fillMaxWidth().clickable {
                            choose(ClassroomLocation(campus))
                            close()
                        }.padding(vertical = 14.dp), color = AppColors.AccentInk)
                }
                if (matches.isEmpty()) item { Text("没有匹配的楼栋", Modifier.padding(vertical = 16.dp)) }
                matches.groupBy { it.campus }.forEach { (group, entries) ->
                    item { Text(group, Modifier.padding(vertical = 8.dp), color = AppColors.TextSecondary,
                        style = MaterialTheme.typography.labelMedium) }
                    items(entries, key = { requireNotNull(it.code) }) { entry ->
                        val selected = location.building == entry.code
                        Text(entry.name.orEmpty(), Modifier.fillMaxWidth().selectable(selected) {
                            choose(ClassroomLocation(group, entry.code))
                            close()
                        }.padding(vertical = 14.dp), color = if (selected) AppColors.AccentInk else AppColors.TextPrimary)
                    }
                }
            }
        }
    }
}
