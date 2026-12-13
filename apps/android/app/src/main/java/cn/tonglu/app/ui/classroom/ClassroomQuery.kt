package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomBuilding
import cn.tonglu.app.data.ClassroomMeta
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.ClassroomRoom
import com.google.gson.Gson
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal const val CLASSROOM_AFTER_CLASS = 6

internal data class ClassroomPeriodSelection(val anchor: Int? = null, val end: Int? = null) {
    val range: IntRange? get() = anchor?.let { minOf(it, end ?: it)..maxOf(it, end ?: it) }

    fun select(period: Int?) = ClassroomPeriodSelection(period)
    fun isSelected(period: Int?) = anchor == period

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
    val (noSchedule, scheduled) = rooms.sortedBy { it.room?.toIntOrNull() ?: Int.MAX_VALUE }
        .partition { it.status == "NO_SCHEDULE" }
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

internal data class ClassroomLocation(val campus: String? = null, val building: String? = null) {
    fun encode(gson: Gson): String = gson.toJson(this)
}

internal fun restoreLocation(saved: String?, gson: Gson): ClassroomLocation =
    gson.fromJson(saved, ClassroomLocation::class.java) ?: ClassroomLocation()

// meta 只有楼名和编码，未带校区前缀的楼栋不推断归属。
internal val ClassroomBuilding.campus: String
    get() = name?.takeIf { "校区" in it }?.let { it.substringBefore("校区").trim() + "校区" } ?: "未标注校区"

internal fun List<ClassroomBuilding>.inCampus(campus: String?) =
    filter { it.code != null && (campus == null || it.campus == campus) }

internal fun List<ClassroomBuilding>.searchBuildings(keyword: String) =
    filter { it.name.orEmpty().contains(keyword.trim(), ignoreCase = true) }

internal fun shortBuildingName(name: String): String {
    val local = name.substringAfter("校区").trimStart(' ', '·', '-')
    val suffix = local.substringAfterLast("学院").trim()
    return if ("学院" in local && suffix.isNotEmpty()) "${local.take(2)} $suffix" else local
}

internal data class BuildingChip(val code: String?, val label: String, val selected: Boolean)
internal data class BuildingChips(val chips: List<BuildingChip>, val showCampus: Boolean, val more: Boolean)

internal fun buildingChips(
    buildings: List<ClassroomBuilding>,
    location: ClassroomLocation,
    usage: Map<String, Int> = emptyMap(),
): BuildingChips {
    val all = buildings.inCampus(null)
    val showCampus = all.filter { it.name?.contains("校区") == true }.map { it.campus }.distinct().size >= 2
    val local = all.inCampus(location.campus.takeIf { showCampus })
        .sortedWith(compareByDescending<ClassroomBuilding> { it.code == location.building }
            .thenByDescending { usage[it.code] ?: 0 }.thenBy { it.name })
    val labels = local.associateWith { shortBuildingName(it.name ?: requireNotNull(it.code)) }
    val counts = labels.values.groupingBy { it }.eachCount()
    val chips = listOf(BuildingChip(null, "全部", location.building == null)) + local.map {
        val short = labels.getValue(it)
        val label = if (counts.getValue(short) > 1) it.name ?: short else short
        BuildingChip(it.code, label, it.code == location.building)
    }
    return BuildingChips(chips, showCampus, local.size > 8)
}

internal fun classroomSkeletonRows(hasResults: Boolean, failed: Boolean) =
    if (!hasResults && !failed) 3 else 0
