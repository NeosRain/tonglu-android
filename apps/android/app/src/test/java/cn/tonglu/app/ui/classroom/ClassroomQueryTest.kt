package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomBuildingResults
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.ClassroomRoom
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClassroomQueryTest {
    @Test fun reverseSelectionFormsAContinuousRange() {
        val selection = ClassroomPeriodSelection().toggle(4)
        assertEquals(4..4, selection.range)
        assertEquals(2..4, selection.toggle(2).range)
    }

    @Test fun tappingSingleSelectedPeriodRestoresDefault() {
        assertNull(ClassroomPeriodSelection().toggle(3).toggle(3).range)
    }

    @Test fun tappingAfterSelectingARangeStartsAnotherRange() {
        assertEquals(5..5, ClassroomPeriodSelection().toggle(1).toggle(4).toggle(5).range)
    }

    @Test fun automaticQueryOmitsPeriodAndBuildingFilters() = runBlocking {
        val api = RequestRecorder()
        ClassroomQuery("2026-12-09", ClassroomPeriodSelection(), null, false).run(api)
        assertEquals(ClassroomQuery("2026-12-09", null, null, null, false), api.request)
    }

    @Test fun automaticQueryUsesAfterClassRangeReturnedByServer() = runBlocking {
        val api = RequestRecorder(result().copy(from = 6, to = 6))
        val response = ClassroomQuery("2026-12-09", ClassroomPeriodSelection(), null, false).run(api)
        assertEquals(6..6, response.periodRange())
    }

    @Test fun explicitQuerySendsSortedRangeAndFilters() = runBlocking {
        val api = RequestRecorder()
        ClassroomQuery("2026-12-10", ClassroomPeriodSelection().toggle(6).toggle(2), "b13", true).run(api)
        assertEquals(ClassroomQuery("2026-12-10", 2, 6, "b13", true), api.request)
    }

    @Test fun lockedRoomsComeLastWithinTheirFloor() {
        val rooms = listOf(
            room("301", tags = listOf("LOCKED")),
            room("304", tags = listOf("LOCKED_NIGHT")),
            room("303", warn = "LOCKED_NIGHT"),
            room("302"),
        )
        val floors = classroomFloorGroups(rooms)
        assertEquals(listOf("304", "302", "301", "303"), floors[3]?.map { it.room })
    }

    @Test fun floorsSortNumericallyWithUnknownLast() {
        val floors = classroomFloorGroups(listOf(null, 10, 6, 2, 6, -1).mapIndexed { index, floor -> room("$index", floor) })
        assertEquals(listOf(-1, 2, 6, 10, null), floors.keys.toList())
        assertEquals(listOf("2", "4"), floors[6]?.map { it.room })
    }

    @Test fun missingSchedulesHaveTheirOwnFloorGroupsIncludingLockedRooms() {
        val layout = classroomBuildingLayout(listOf(
            room("601", floor = 6, status = "NO_SCHEDULE"),
            room("201", floor = 2),
            room("202", floor = 2, tags = listOf("LOCKED"), status = "NO_SCHEDULE"),
            room("203", floor = 2, status = "NO_SCHEDULE"),
        ))
        assertEquals(listOf(listOf("201")), layout.floors.values.map { rooms -> rooms.map { it.room } })
        assertEquals(listOf(listOf("203", "202"), listOf("601")), layout.noScheduleFloors.values.map { rooms -> rooms.map { it.room } })
        assertEquals(3, layout.noScheduleCount)
    }

    @Test fun freeCountIncludesOnlyFreeOrLikelyFreeRoomsThatAreOpen() {
        val layout = classroomBuildingLayout(listOf(
            room("301"),
            room("302", tags = listOf("LOCKED_NIGHT"), status = "LIKELY_FREE"),
            room("303", status = "NO_SCHEDULE"),
            room("304", tags = listOf("LOCKED")),
            room("305", warn = "LOCKED_NIGHT", status = "LIKELY_FREE"),
        ))
        assertEquals(2, layout.freeCount)
    }

    @Test fun lockedWarningTakesPrecedenceOverMissingScheduleInDetails() {
        assertEquals(ClassroomRoomState.Locked, room("301", warn = "LOCKED_NIGHT", status = "NO_SCHEDULE").state())
    }

    @Test fun noActiveTerm() {
        assertEquals(ClassroomEmptyState.NoTerm, result(term = null).emptyState())
    }

    @Test fun dateOutsideTerm() {
        assertEquals(ClassroomEmptyState.OutOfTerm, result(outOfTerm = true).emptyState())
    }

    @Test fun dayHasEnded() {
        assertEquals(ClassroomEmptyState.DayOver, result(dayOver = true).emptyState())
    }

    @Test fun noRoomsMatch() {
        assertEquals(ClassroomEmptyState.NoRooms, result().emptyState())
    }

    private class RequestRecorder(private val response: ClassroomResults = result()) : ClassroomApi {
        lateinit var request: ClassroomQuery
        override suspend fun free(date: String, from: Int?, to: Int?, building: String?, includeLabs: Boolean): ClassroomResults {
            request = ClassroomQuery(date, from, to, building, includeLabs)
            return response
        }
        override suspend fun meta() = error("查询条件不调用 meta")
        override suspend fun roomWeek(id: String, week: Int) = error("查询条件不调用详情")
    }

    private companion object {
        fun result(term: String? = "2026-2027-1", outOfTerm: Boolean = false, dayOver: Boolean = false) =
            ClassroomResults(term, 14, 3, null, null, outOfTerm, dayOver, listOf(ClassroomBuildingResults("b1", "一号楼", emptyList())))

        fun room(number: String, floor: Int? = 3, tags: List<String> = emptyList(), warn: String? = null, status: String = "FREE") =
            ClassroomRoom(number, number, floor, null, null, tags, null, status, 6, warn)
    }
}
