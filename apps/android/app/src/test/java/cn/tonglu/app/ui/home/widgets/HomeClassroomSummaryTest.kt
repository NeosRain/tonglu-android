package cn.tonglu.app.ui.home.widgets

import cn.tonglu.app.data.ClassroomBuildingResults
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.ClassroomRoom
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeClassroomSummaryTest {
    @Test fun countsAvailableRoomsAndUsesFirstBuildingWithAnAvailableRoom() {
        val data = ClassroomResults("term", 3, 1, 1, 1, false, false, listOf(
            ClassroomBuildingResults("a", "甲楼", listOf(room("FREE", listOf("LOCKED")), room("NO_SCHEDULE"))),
            ClassroomBuildingResults("b", "乙楼", listOf(room("LIKELY_FREE"), room("FREE", warning = "LOCKED_NIGHT"))),
            ClassroomBuildingResults("c", "丙楼", listOf(room("FREE"))),
        ))
        assertEquals(HomeClassroomSummary(2, "乙楼", null), data.homeSummary())
    }

    private fun room(status: String, tags: List<String> = emptyList(), warning: String? = null) =
        ClassroomRoom(null, null, null, null, null, tags, null, status, null, warning)
}
