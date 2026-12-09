package cn.tonglu.app.ui.home.widgets

import com.google.gson.JsonParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HomeWidgetLayoutTest {
    @Test fun defaultLayoutFollowsTheOfficialOrderAndSizes() {
        assertEquals(
            listOf("schedule" to "WIDE", "classroom" to "SMALL", "calendar" to "SMALL", "tools" to "WIDE", "community" to "WIDE"),
            HomeWidgetLayout.Default.items.map { it.type.key to it.size.name },
        )
    }

    @Test fun editedLayoutRoundTripsWithStableOrderAndIds() {
        val layout = HomeWidgetLayout.Default.add(HomeWidgetType.DIARY)
            .resize("schedule").move("diary", "calendar").remove("tools")
        assertEquals(layout, HomeWidgetLayoutJson.decode(HomeWidgetLayoutJson.encode(layout)))
    }

    @Test fun intentionallyEmptyLayoutRoundTrips() {
        val layout = HomeWidgetLayout(emptyList())
        assertEquals(layout, HomeWidgetLayoutJson.decode(HomeWidgetLayoutJson.encode(layout)))
    }

    @Test fun resizeCyclesOnlyThroughSupportedSizes() {
        val layout = HomeWidgetLayout.Default
        assertEquals(HomeWidgetSize.LARGE, layout.resize("schedule").items.first().size)
        assertEquals(layout, layout.resize("schedule").resize("schedule").resize("tools"))
    }

    @Test fun addingAnAlreadyInstalledWidgetKeepsTheLayout() {
        val layout = HomeWidgetLayout.Default
        assertEquals(layout, layout.add(HomeWidgetType.CALENDAR))
    }

    @Test fun removedWidgetCanBeAddedAtTheEnd() {
        val layout = HomeWidgetLayout.Default.remove("classroom")
        assertEquals(listOf("schedule", "calendar", "tools", "community"), layout.items.map { it.id })
        assertEquals("classroom", layout.add(HomeWidgetType.CLASSROOM).items.last().id)
    }

    @Test fun movingWorksInBothDirectionsAndIgnoresNonWidgetTargets() {
        val layout = HomeWidgetLayout.Default
        val moved = layout.move("classroom", "tools")
        assertEquals(listOf("schedule", "calendar", "tools", "classroom", "community"), moved.items.map { it.id })
        assertEquals(layout, moved.move("classroom", "calendar"))
        assertEquals(layout, layout.move("classroom", "import"))
    }

    @Test fun unknownTypesAreSkippedWithoutDroppingRecognizedItems() {
        val raw = """
            {"version":1,"items":[
              {"id":"custom","type":"unknown","size":"SMALL"},
              {"id":"retained","type":"calendar","size":"MEDIUM"}
            ]}
        """.trimIndent()
        assertEquals(
            listOf(HomeWidgetItem("retained", HomeWidgetType.CALENDAR, HomeWidgetSize.MEDIUM)),
            HomeWidgetLayoutJson.decode(raw).items,
        )
    }

    @Test fun unsupportedAndUnknownSizesUseTheTypesDefaultSize() {
        val raw = """
            {"version":1,"items":[
              {"id":"calendar","type":"calendar","size":"LARGE"},
              {"id":"diary","type":"diary","size":"future"}
            ]}
        """.trimIndent()
        assertEquals(listOf(HomeWidgetSize.SMALL, HomeWidgetSize.MEDIUM),
            HomeWidgetLayoutJson.decode(raw).items.map { it.size })
    }

    @Test fun refusesToInterpretAFutureLayoutVersion() {
        assertThrows(JsonParseException::class.java) { HomeWidgetLayoutJson.decode("""{"version":2,"items":[]}""") }
    }
}
