package cn.tonglu.app.ui.home.widgets

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import java.util.UUID

internal enum class HomeWidgetSize(val columns: Int, val rows: Int) {
    SMALL(2, 1), MEDIUM(2, 2), WIDE(4, 2), LARGE(4, 4),
}

internal enum class HomeWidgetType(val key: String, val sizes: List<HomeWidgetSize>) {
    SCHEDULE("schedule", listOf(HomeWidgetSize.WIDE, HomeWidgetSize.LARGE)),
    CLASSROOM("classroom", listOf(HomeWidgetSize.SMALL, HomeWidgetSize.MEDIUM)),
    CALENDAR("calendar", listOf(HomeWidgetSize.SMALL, HomeWidgetSize.MEDIUM)),
    EXAM("exam", listOf(HomeWidgetSize.SMALL, HomeWidgetSize.MEDIUM)),
    COMMUNITY("community", listOf(HomeWidgetSize.WIDE, HomeWidgetSize.LARGE)),
    TOOLS("tools", listOf(HomeWidgetSize.WIDE)),
    DIARY("diary", listOf(HomeWidgetSize.MEDIUM, HomeWidgetSize.WIDE)),
}

internal data class HomeWidgetItem(val id: String, val type: HomeWidgetType, val size: HomeWidgetSize)

internal data class HomeWidgetLayout(val items: List<HomeWidgetItem>) {
    fun add(type: HomeWidgetType): HomeWidgetLayout {
        if (items.any { it.type == type }) return this
        val id = if (items.any { it.id == type.key }) UUID.randomUUID().toString() else type.key
        return copy(items = items + HomeWidgetItem(id, type, type.sizes.first()))
    }

    fun remove(id: String) = copy(items = items.filterNot { it.id == id })

    fun resize(id: String) = copy(items = items.map { item ->
        if (item.id != id) item
        else {
            val sizes = item.type.sizes
            item.copy(size = sizes[(sizes.indexOf(item.size) + 1) % sizes.size])
        }
    })

    fun move(fromId: String, toId: String): HomeWidgetLayout {
        val from = items.indexOfFirst { it.id == fromId }
        val to = items.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return this
        val reordered = items.toMutableList()
        reordered.add(to, reordered.removeAt(from))
        return copy(items = reordered)
    }

    companion object {
        val Default = listOf(
            HomeWidgetType.SCHEDULE, HomeWidgetType.CLASSROOM, HomeWidgetType.CALENDAR,
            HomeWidgetType.TOOLS, HomeWidgetType.COMMUNITY,
        ).fold(HomeWidgetLayout(emptyList())) { layout, type -> layout.add(type) }
    }
}

internal object HomeWidgetLayoutJson {
    private const val VERSION = 1
    private val gson = Gson()

    private data class Layout(
        @SerializedName("version") val version: Int,
        @SerializedName("items") val items: List<Item?>?,
    )
    private data class Item(
        @SerializedName("id") val id: String?,
        @SerializedName("type") val type: String?,
        @SerializedName("size") val size: String?,
    )

    fun encode(layout: HomeWidgetLayout): String = gson.toJson(Layout(VERSION, layout.items.map {
        Item(it.id, it.type.key, it.size.name)
    }))

    fun decode(raw: String): HomeWidgetLayout {
        val stored = gson.fromJson(raw, Layout::class.java)
        if (stored?.version != VERSION || stored.items == null) {
            throw JsonParseException("Unsupported home widget layout")
        }
        val ids = mutableSetOf<String>()
        val types = mutableSetOf<HomeWidgetType>()
        return HomeWidgetLayout(stored.items.mapNotNull { item ->
            val id = item?.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val type = HomeWidgetType.entries.firstOrNull { it.key == item.type } ?: return@mapNotNull null
            if (id in ids || type in types) return@mapNotNull null
            ids.add(id)
            types.add(type)
            val size = type.sizes.firstOrNull { it.name == item.size } ?: type.sizes.first()
            HomeWidgetItem(id, type, size)
        })
    }
}
