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
            room("201", floor = 2),
            room("303", warn = "LOCKED_NIGHT"),
            room("302"),
        )
        val floors = classroomFloorGroups(rooms)
        assertEquals(listOf(3, 2), floors.keys.toList())
        assertEquals(listOf("304", "302", "301", "303"), floors[3]?.map { it.room })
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

        fun room(number: String, floor: Int = 3, tags: List<String> = emptyList(), warn: String? = null) =
            ClassroomRoom(number, number, floor, null, null, tags, null, "FREE", 6, warn)
    }
}
