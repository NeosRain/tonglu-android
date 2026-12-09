package cn.tonglu.app.ui.classroom

import android.app.DatePickerDialog
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomMeta
import cn.tonglu.app.data.ClassroomRoom
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.GlassTopBar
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
    var end by rememberSaveable { mutableStateOf<Int?>(null) }
    var building by rememberSaveable { mutableStateOf<String?>(null) }
    var includeLabs by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<ClassroomRoom?>(null) }
    val selection = ClassroomPeriodSelection(anchor, end)
    val query = ClassroomQuery(date, selection, building, includeLabs)
    var loaded by remember(query, retry) { mutableStateOf<ClassroomSnapshot?>(null) }
    var lastMeta by remember { mutableStateOf<ClassroomMeta?>(null) }
    var failed by remember(query, retry) { mutableStateOf(false) }

    LaunchedEffect(query, retry) {
        try {
            val results = query.run(api)
            val meta = api.meta()
            check(meta.code == results.termCode) { "学期已切换，请重新查询" }
            if (query.building != null && meta.buildings.orEmpty().none { it.code == query.building }) {
                lastMeta = meta
                building = null
                return@LaunchedEffect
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
    val results = loaded?.results
    val emptyState = results?.emptyState()
    val loading = loaded == null && !failed
    val selectedRange = selection.range ?: results?.periodRange()
    fun selectDate(value: String) {
        date = value
        anchor = null
        end = null
    }

    val backdrop = rememberLayerBackdrop()
    val scroll = rememberLazyListState()
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val topInset = safe.calculateTopPadding() + GlassTokens.TopBarInsetDp.dp
    Box(Modifier.fillMaxSize().background(AppColors.CanvasOpaque)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            state = scroll,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = safe.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("date") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClassroomChip(stringResource(R.string.classroom_today), date == today) { selectDate(today) }
                        ClassroomChip(stringResource(R.string.classroom_tomorrow), date == tomorrow) { selectDate(tomorrow) }
                        val custom = date != today && date != tomorrow
                        ClassroomChip(if (custom) date else stringResource(R.string.classroom_choose_date), custom) {
                            showClassroomDatePicker(context, date, ::selectDate)
                        }
                    }
                    val week = results?.week
                    val weekday = results?.weekday
                    if (week != null && weekday != null && emptyState != ClassroomEmptyState.OutOfTerm) {
                        Text(stringResource(R.string.classroom_weekday, week, stringArrayResource(R.array.classroom_weekdays)[weekday - 1]),
                            modifier = Modifier.padding(start = 8.dp), color = AppColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (meta?.code != null) {
                item("periods") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClassroomChip(
                            stringResource(if (date == today) R.string.classroom_now else R.string.classroom_first_period),
                            selection.range == null,
                        ) { anchor = null; end = null; retry++ }
                        meta.bigPeriods.orEmpty().forEach { period ->
                            val no = period.no ?: return@forEach
                            val label = if (no == CLASSROOM_AFTER_CLASS) {
                                stringResource(R.string.classroom_after_class_chip, period.start.orEmpty(), period.end.orEmpty())
                            } else {
                                stringResource(R.string.classroom_period_chip, stringArrayResource(R.array.classroom_period_ordinals)[no - 1], period.start.orEmpty())
                            }
                            ClassroomChip(
                                label,
                                selectedRange?.contains(no) == true,
                            ) {
                                val next = selection.toggle(no)
                                anchor = next.anchor
                                end = next.end
                            }
                        }
                    }
                }
                item("buildings") {
                    Column {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ClassroomChip(stringResource(R.string.classroom_all_buildings), building == null) { building = null }
                            meta.buildings.orEmpty().forEach { entry ->
                                val code = entry.code ?: return@forEach
                                ClassroomChip(entry.name.orEmpty(), building == code) { building = code }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val label = stringResource(R.string.classroom_include_labs)
                            Text(label, color = AppColors.TextPrimary)
                            Switch(
                                checked = includeLabs, onCheckedChange = { includeLabs = it },
                                modifier = Modifier.semantics { contentDescription = label },
                                colors = SwitchDefaults.colors(checkedThumbColor = AppColors.OnAccent, checkedTrackColor = AppColors.Accent),
                            )
                        }
                    }
                }
            }
            if (loading) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent) }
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
            if (results != null && emptyState == null) item("legend") { ClassroomRoomLegend() }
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
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.classroom_back), tint = AppColors.TextPrimary)
            }
            Text(stringResource(R.string.classroom_title), style = MaterialTheme.typography.titleLarge, color = AppColors.TextPrimary)
            if (!loading) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { retry++ }) { Text(stringResource(R.string.classroom_refresh), color = AppColors.AccentInk) }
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
                .padding(horizontal = 12.dp, vertical = 6.dp),
            color = if (selected) AppColors.OnAccent else AppColors.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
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
