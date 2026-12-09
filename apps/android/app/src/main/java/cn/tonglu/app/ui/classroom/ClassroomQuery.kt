package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomMeta
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.ClassroomRoom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal const val CLASSROOM_AFTER_CLASS = 6

internal data class ClassroomPeriodSelection(val anchor: Int? = null, val end: Int? = null) {
    val range: IntRange? get() = anchor?.let { minOf(it, end ?: it)..maxOf(it, end ?: it) }

    fun toggle(period: Int) = when {
        anchor == null || end != null -> ClassroomPeriodSelection(period)
        anchor == period -> ClassroomPeriodSelection()
        else -> copy(end = period)
    }
}

internal data class ClassroomQuery(
    val date: String,
    val from: Int?,
    val to: Int?,
    val building: String?,
    val includeLabs: Boolean,
) {
    constructor(date: String, periods: ClassroomPeriodSelection, building: String?, includeLabs: Boolean) : this(
        date, periods.range?.first, periods.range?.last, building, includeLabs,
    )

    suspend fun run(api: ClassroomApi) = api.free(date, from, to, building, includeLabs)
}

internal enum class ClassroomEmptyState { NoTerm, OutOfTerm, DayOver, NoRooms }
internal enum class ClassroomRoomState { Free, LikelyFree, NoSchedule, Locked }

internal fun ClassroomResults.periodRange(): IntRange? = from?.let { it..(to ?: it) }

private fun ClassroomRoom.isLocked() = "LOCKED" in tags.orEmpty() || warn == "LOCKED_NIGHT"

internal fun ClassroomRoom.state(): ClassroomRoomState = when {
    isLocked() -> ClassroomRoomState.Locked
    status == "FREE" -> ClassroomRoomState.Free
    status == "LIKELY_FREE" -> ClassroomRoomState.LikelyFree
    else -> ClassroomRoomState.NoSchedule
}

internal fun classroomFloorGroups(rooms: List<ClassroomRoom>) =
    rooms.groupBy { it.floor }.entries
        .sortedWith(compareBy(nullsLast<Int>()) { it.key })
        .associate { (floor, sameFloor) -> floor to sameFloor.sortedBy { it.isLocked() } }

internal data class ClassroomBuildingLayout(
    val floors: Map<Int?, List<ClassroomRoom>>,
    val noScheduleFloors: Map<Int?, List<ClassroomRoom>>,
    val noScheduleCount: Int,
    val freeCount: Int,
)

internal fun classroomBuildingLayout(rooms: List<ClassroomRoom>): ClassroomBuildingLayout {
    val (noSchedule, scheduled) = rooms.partition { it.status == "NO_SCHEDULE" }
    return ClassroomBuildingLayout(
        floors = classroomFloorGroups(scheduled),
        noScheduleFloors = classroomFloorGroups(noSchedule),
        noScheduleCount = noSchedule.size,
        freeCount = scheduled.count {
            when (it.state()) {
                ClassroomRoomState.Free, ClassroomRoomState.LikelyFree -> true
                ClassroomRoomState.NoSchedule, ClassroomRoomState.Locked -> false
            }
        },
    )
}

internal fun ClassroomResults.emptyState(): ClassroomEmptyState? = when {
    termCode == null -> ClassroomEmptyState.NoTerm
    outOfTerm == true -> ClassroomEmptyState.OutOfTerm
    dayOver == true -> ClassroomEmptyState.DayOver
    buildings.orEmpty().none { it.rooms.orEmpty().isNotEmpty() } -> ClassroomEmptyState.NoRooms
    else -> null
}

internal val campusZone: TimeZone get() = TimeZone.getTimeZone("Asia/Shanghai")

internal fun classroomDateFormat(pattern: String) = SimpleDateFormat(pattern, Locale.CHINA).apply { timeZone = campusZone }

internal fun campusDates(): Pair<String, String> {
    val calendar = Calendar.getInstance(campusZone)
    val format = classroomDateFormat("yyyy-MM-dd")
    val today = format.format(calendar.time)
    calendar.add(Calendar.DATE, 1)
    return today to format.format(calendar.time)
}

internal data class ClassroomSnapshot(
    val query: ClassroomQuery,
    val meta: ClassroomMeta,
    val results: ClassroomResults,
    val savedAt: Long,
)
