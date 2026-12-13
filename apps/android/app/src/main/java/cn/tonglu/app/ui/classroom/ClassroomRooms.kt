package cn.tonglu.app.ui.classroom

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomBigPeriod
import cn.tonglu.app.data.ClassroomBuildingResults
import cn.tonglu.app.data.ClassroomRoom
import cn.tonglu.app.data.ClassroomWeekSlot
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.GlassModalBottomSheet
import cn.tonglu.app.ui.noticeForeground
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ClassroomBuildingRooms(group: ClassroomBuildingResults, onOpen: (ClassroomRoom) -> Unit) {
    val layout = remember(group.rooms) { classroomBuildingLayout(group.rooms.orEmpty()) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(group.name.orEmpty(), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
                    color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.classroom_free_count, layout.freeCount),
                    Modifier.background(AppColors.ChipIdle, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = AppColors.AccentInk)
            }
            ClassroomRoomLegend(Modifier.weight(1f, fill = false))
        }
        ClassroomFloorRows(layout.floors, onOpen)
        if (layout.noScheduleCount > 0) {
            val disclosureState = stringResource(if (expanded) R.string.classroom_expanded else R.string.classroom_collapsed)
            Row(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = disclosureState }
                    .minimumInteractiveComponentSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.classroom_no_schedule_count, layout.noScheduleCount),
                    Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null, modifier = Modifier.size(16.dp), tint = AppColors.TextSecondary)
            }
            if (expanded) ClassroomFloorRows(layout.noScheduleFloors, onOpen)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomFloorRows(floors: Map<Int?, List<ClassroomRoom>>, onOpen: (ClassroomRoom) -> Unit) {
    floors.forEach { (floor, rooms) ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.width(24.dp).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    if (floor == null) stringResource(R.string.classroom_unknown_floor) else stringResource(R.string.classroom_floor, floor),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = AppColors.TextSecondary,
                )
            }
            Column(Modifier.weight(1f)) {
                rooms.chunked(4).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        line.forEach { room -> ClassroomRoomChip(room, Modifier.weight(1f)) { onOpen(room) } }
                        repeat(4 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private val ClassroomRoomState.label: Int get() = when (this) {
    ClassroomRoomState.Free -> R.string.classroom_free
    ClassroomRoomState.LikelyFree -> R.string.classroom_likely_free
    ClassroomRoomState.NoSchedule -> R.string.classroom_no_schedule
    ClassroomRoomState.Locked -> R.string.classroom_closed
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomRoomLegend(modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(ClassroomRoomState.Free, ClassroomRoomState.LikelyFree, ClassroomRoomState.Locked).forEach { state ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                RoomMark(state)
                Text(if (state == ClassroomRoomState.LikelyFree) "待核实" else stringResource(state.label),
                    color = AppColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun RoomMark(state: ClassroomRoomState) {
    when (state) {
        ClassroomRoomState.Locked -> Icon(Icons.Filled.Lock, contentDescription = null,
            modifier = Modifier.size(12.dp), tint = AppColors.TextMuted)
        ClassroomRoomState.Free -> Box(Modifier.size(6.dp).background(noticeForeground(Color(0xFF12834F)), CircleShape))
        ClassroomRoomState.LikelyFree -> Box(Modifier.size(6.dp).background(noticeForeground(Color(0xFFBD6200)), CircleShape))
        ClassroomRoomState.NoSchedule -> Unit
    }
}

@Composable
private fun ClassroomRoomChip(room: ClassroomRoom, modifier: Modifier, onOpen: () -> Unit) {
    val state = room.state()
    val color = when (state) {
        ClassroomRoomState.Locked -> AppColors.TextMuted
        ClassroomRoomState.NoSchedule -> AppColors.TextSecondary
        ClassroomRoomState.Free, ClassroomRoomState.LikelyFree -> AppColors.TextPrimary
    }
    val label = stringResource(state.label)
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onOpen)
            .semantics { stateDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 38.dp).background(AppColors.ChipIdle, RoundedCornerShape(8.dp))
                .padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(room.room.orEmpty(), Modifier.weight(1f), color = color, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"))
            RoomMark(state)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomRoomDetails(room: ClassroomRoom, periods: List<ClassroomBigPeriod>) {
    val state = stringResource(room.state().label)
    val freeUntil = room.freeUntil
    val until = periods.firstOrNull { it.no == room.freeUntil }
    val time = when {
        freeUntil == CLASSROOM_AFTER_CLASS -> stringResource(R.string.classroom_free_until_after_class)
        freeUntil != null && until?.end != null -> stringResource(R.string.classroom_free_until, freeUntil, until.end)
        freeUntil != null -> stringResource(R.string.classroom_free_until_period, freeUntil)
        room.status == "LIKELY_FREE" -> stringResource(R.string.classroom_free_unconfirmed)
        else -> null
    }
    Text(if (time == null) state else "$state · $time", color = AppColors.TextPrimary)
    val type = room.roomType ?: room.kind
    if (type != null) Text(type, color = AppColors.TextSecondary)
    val tags = (room.tags.orEmpty() + listOfNotNull(room.warn)).distinct().mapNotNull { tag ->
        when (tag) {
            "LOCKED_NIGHT" -> R.string.classroom_locked_night
            "LOCKED" -> R.string.classroom_locked
            "PASSWORD" -> R.string.classroom_password
            "NOT_RECOMMENDED" -> R.string.classroom_not_recommended
            "OPEN_OK" -> R.string.classroom_open_ok
            "EVENING_STUDY" -> R.string.classroom_evening_study
            "LECTURE_HALL" -> R.string.classroom_lecture_hall
            else -> null
        }
    }
    if (tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            tags.forEach { tag ->
                Text(stringResource(tag),
                    Modifier.background(AppColors.ChipIdle, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                    color = AppColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    room.note?.let { Text(it, color = AppColors.TextSecondary) }
    if (room.status == "NO_SCHEDULE") Text(stringResource(R.string.classroom_unknown_room), color = AppColors.TextSecondary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClassroomWeekSheet(
    api: ClassroomApi,
    room: ClassroomRoom,
    week: Int,
    periods: List<ClassroomBigPeriod>,
    onClose: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var retry by remember { mutableIntStateOf(0) }
    var slots by remember(room.id, week, retry) { mutableStateOf<List<ClassroomWeekSlot>?>(null) }
    var failed by remember(room.id, week, retry) { mutableStateOf(false) }
    LaunchedEffect(room.id, week, retry) {
        try {
            slots = api.roomWeek(requireNotNull(room.id), week).slots.orEmpty()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Log.w("Classroom", "查询教室周课表失败", error)
            failed = true
        }
    }
    GlassModalBottomSheet(onClose, sheet, AppColors.SurfaceOpaque, AppColors.TextPrimary) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.classroom_week_title, room.room.orEmpty(), week),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            ClassroomRoomDetails(room, periods)
            if (failed) {
                Text(stringResource(R.string.classroom_query_failed), color = AppColors.TextSecondary)
                TextButton(onClick = { retry++ }) { Text(stringResource(R.string.classroom_retry), color = AppColors.AccentInk) }
            } else slots?.let { ClassroomWeekGrid(it) } ?: LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
        }
    }
}

@Composable
private fun ClassroomWeekGrid(slots: List<ClassroomWeekSlot>) {
    val days = slots.groupBy { it.weekday }
    val weekdays = stringArrayResource(R.array.classroom_weekdays)
    val ordinals = stringArrayResource(R.array.classroom_period_ordinals)
    val cellWidth = 84.dp
    val hatch = AppColors.TextSecondary.copy(alpha = .22f)
    Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Spacer(Modifier.width(24.dp))
            (1..7).forEach { day ->
                Box(Modifier.width(cellWidth), contentAlignment = Alignment.Center) {
                    Text(weekdays[day - 1], color = AppColors.TextSecondary)
                }
            }
        }
        (1..5).forEach { period ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(ordinals[period - 1], color = AppColors.TextSecondary)
                }
                (1..7).forEach { day ->
                    val cell = days[day].orEmpty().filter { slot ->
                        (slot.startPeriod ?: Int.MAX_VALUE) <= period * 2 && (slot.endPeriod ?: 0) >= period * 2 - 1
                    }
                    val uncertain = cell.any { it.uncertain == true }
                    val shape = RoundedCornerShape(6.dp)
                    Column(
                        Modifier.width(cellWidth).fillMaxHeight().heightIn(min = 44.dp).clip(shape)
                            .background(if (cell.isEmpty()) AppColors.CanvasOpaque else AppColors.ChipIdle)
                            .drawBehind {
                                if (uncertain) clipRect {
                                    val step = 8.dp.toPx()
                                    var x = -size.height
                                    while (x < size.width) {
                                        drawLine(hatch, Offset(x, size.height), Offset(x + size.height, 0f), 1.dp.toPx())
                                        x += step
                                    }
                                }
                            }.padding(5.dp),
                    ) {
                        cell.forEach { slot ->
                            Text(slot.course ?: stringResource(R.string.classroom_unknown_course),
                                style = MaterialTheme.typography.labelSmall, color = AppColors.TextPrimary)
                        }
                        if (uncertain) Text(stringResource(R.string.classroom_unverified),
                            style = MaterialTheme.typography.labelSmall, color = AppColors.TextSecondary)
                    }
                }
            }
        }
    }
}
