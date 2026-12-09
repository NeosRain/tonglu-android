package cn.tonglu.app.ui.classroom

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassroomBuildingRooms(group: ClassroomBuildingResults, onOpen: (ClassroomRoom) -> Unit) {
    val floors = remember(group.rooms) { classroomFloorGroups(group.rooms.orEmpty()) }
    Column(
        Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(group.name.orEmpty(), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
        floors.entries.forEachIndexed { index, (floor, rooms) ->
            if (index > 0) HorizontalDivider(color = AppColors.Divider)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (floor == null) stringResource(R.string.classroom_unknown_floor) else stringResource(R.string.classroom_floor, floor),
                    modifier = Modifier.width(72.dp).padding(top = 14.dp).semantics { heading() },
                    style = MaterialTheme.typography.labelLarge,
                    color = AppColors.TextSecondary,
                )
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rooms.forEach { room -> ClassroomRoomChip(room) { onOpen(room) } }
                }
            }
        }
    }
}

private enum class RoomState(val label: Int, val suffix: Int? = null) {
    Free(R.string.classroom_free),
    LikelyFree(R.string.classroom_likely_free, R.string.classroom_likely_short),
    NoSchedule(R.string.classroom_no_schedule, R.string.classroom_no_schedule),
    Locked(R.string.classroom_closed, R.string.classroom_closed);

    val color get() = when (this) {
        Free -> noticeForeground(Color(0xFF2F6F4F))
        LikelyFree -> noticeForeground(Color(0xFF8A5A00))
        NoSchedule, Locked -> AppColors.TextSecondary
    }

    val background get() = when (this) {
        Free, LikelyFree -> color.copy(alpha = .08f).compositeOver(AppColors.SurfaceOpaque)
        NoSchedule, Locked -> AppColors.ChipIdle
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassroomRoomLegend() {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RoomState.entries.forEach { state ->
            Text(stringResource(state.label),
                Modifier.background(state.background, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
                color = state.color, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomRoomChip(room: ClassroomRoom, onOpen: () -> Unit) {
    val state = when {
        room.isLocked() -> RoomState.Locked
        room.status == "FREE" -> RoomState.Free
        room.status == "LIKELY_FREE" -> RoomState.LikelyFree
        else -> RoomState.NoSchedule
    }
    val tags = room.tags.orEmpty()
    val label = stringResource(state.label)
    Box(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onOpen).semantics { stateDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        FlowRow(
            Modifier.background(state.background, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(room.room.orEmpty(), fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge, color = AppColors.TextPrimary)
            state.suffix?.let { RoomSuffix(it, state.color) }
            if ("PASSWORD" in tags) RoomSuffix(R.string.classroom_password_short, state.color)
            if ("NOT_RECOMMENDED" in tags) RoomSuffix(R.string.classroom_not_recommended_short, state.color)
        }
    }
}

@Composable
private fun RoomSuffix(label: Int, color: Color) {
    Text(stringResource(label), color = color, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(top = 2.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClassroomRoomDetails(room: ClassroomRoom, periods: List<ClassroomBigPeriod>) {
    val type = room.roomType ?: room.kind
    if (type != null) Text(type, color = AppColors.TextSecondary)
    val until = periods.firstOrNull { it.no == room.freeUntil }
    val time = when {
        room.freeUntil == CLASSROOM_AFTER_CLASS -> stringResource(R.string.classroom_free_until_after_class)
        until?.no != null && until.end != null -> stringResource(R.string.classroom_free_until, until.no, until.end)
        room.status == "LIKELY_FREE" -> stringResource(R.string.classroom_free_unconfirmed)
        else -> null
    }
    if (time != null) Text(time, color = AppColors.TextPrimary)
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
            Spacer(Modifier.width(36.dp))
            (1..7).forEach { day ->
                Box(Modifier.width(cellWidth), contentAlignment = Alignment.Center) {
                    Text(weekdays[day - 1], color = AppColors.TextSecondary)
                }
            }
        }
        (1..5).forEach { period ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.width(36.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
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
