package cn.tonglu.app.ui.home

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

internal const val HomeTimetableKey = "home_timetable"
internal const val AddHomeWidgetKey = "home_add_widget"

internal enum class HomeWidgetCategory(val label: String) {
    Courses("课程"), Campus("校园"), Community("社区"), Learning("学习"),
}

internal enum class HomeWidgetId(
    val key: String,
    val title: String,
    val category: HomeWidgetCategory,
    val description: String,
    val visibleByDefault: Boolean = true,
) {
    Context("context", "情境卡", HomeWidgetCategory.Courses, "随时间显示课程、考试与空教室"),
    Exams("exam_countdown", "考试倒计时", HomeWidgetCategory.Learning, "查看最近的置顶考试", false),
    Classroom("empty_classroom", "空教室", HomeWidgetCategory.Campus, "查看当前空闲教室"),
    Tomorrow("tomorrow_first", "明日首节", HomeWidgetCategory.Courses, "明天的第一节课", false),
    Community("community_highlights", "社区精选", HomeWidgetCategory.Community, "浏览社区推荐帖子"),
    Tools("tools", "快捷工具", HomeWidgetCategory.Campus, "打开常用校园工具"),
    Quote("hitokoto", "一言", HomeWidgetCategory.Community, "读一句话，下拉首页换一条", false),
    Diary("diary", "灵感与计划", HomeWidgetCategory.Learning, "查看今天的计划，随手记一下", false),
    ;

    companion object {
        private val byKey = entries.associateBy { it.key }
        fun fromKey(key: Any) = if (key is String) byKey[key] else null
    }
}

@ConsistentCopyVisibility
internal data class HomeWidgetLayout private constructor(
    val order: List<String>,
    val hidden: Set<String>,
) {
    val visibleKeys get() = order.filterNot(hidden::contains)

    fun move(from: HomeWidgetId, to: HomeWidgetId): HomeWidgetLayout {
        if (from == to || from.key in hidden || to.key in hidden) return this
        val destination = order.indexOf(to.key)
        return copy(order = order.toMutableList().apply {
            remove(from.key)
            add(destination, from.key)
        })
    }

    fun hide(id: HomeWidgetId) = copy(hidden = hidden + id.key)

    fun add(id: HomeWidgetId, before: String? = null): HomeWidgetLayout {
        if (id.key !in hidden) return this
        val updated = order - id.key
        val index = updated.indexOf(before).takeIf { it >= 0 } ?: updated.size
        return copy(order = updated.toMutableList().apply { add(index, id.key) }, hidden = hidden - id.key)
    }

    companion object {
        private val defaultOrder = listOf(HomeTimetableKey) + HomeWidgetId.entries.map { it.key }
        private val hiddenByDefault = HomeWidgetId.entries.filterNot { it.visibleByDefault }.map { it.key }.toSet()
        val Default = HomeWidgetLayout(defaultOrder, hiddenByDefault)

        fun restore(savedOrder: List<String>, savedHidden: Set<String>): HomeWidgetLayout {
            // 旧组合在原位拆开，隐藏状态一并继承。下次编辑时落盘为新键。
            fun migrate(key: String) = if (key == "today") HomeWidgetId.Context.key else key
            val legacy = "home_quick_cards"
            fun split(key: String) = if (key == legacy) {
                listOf(HomeWidgetId.Classroom.key, HomeWidgetId.Tomorrow.key)
            } else listOf(key)
            // 缺少课表的旧布局先保留已排好的组件，再补齐课表和新增组件，避免拆散旧组合。
            val known = savedOrder.map(::migrate).filter { it == legacy || it in defaultOrder }.distinct()
            val normalized = (known + defaultOrder).distinct()
            val hidden = savedHidden.map(::migrate).flatMap(::split).filterTo(mutableSetOf()) { HomeWidgetId.fromKey(it) != null }
            hidden += hiddenByDefault - known.toSet()
            // 仅在旧版升级时收起重复内容，之后用户加回的独立组件须保留。
            if ("today" in savedOrder) {
                hidden += HomeWidgetId.Exams.key
                hidden += HomeWidgetId.Tomorrow.key
            }
            return HomeWidgetLayout(normalized.flatMap(::split).distinct(), hidden)
        }
    }
}

private val Context.homeWidgetDataStore by preferencesDataStore(name = "home_widgets")

internal class HomeWidgetStore(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.homeWidgetDataStore)

    val layouts = store.data.map(::read)

    suspend fun update(change: (HomeWidgetLayout) -> HomeWidgetLayout): HomeWidgetLayout =
        read(store.edit { preferences ->
            val layout = change(read(preferences))
            preferences[OrderKey] = layout.order.joinToString(",")
            preferences[HiddenKey] = layout.hidden
        })

    private fun read(preferences: Preferences): HomeWidgetLayout {
        val order = preferences[OrderKey] ?: return HomeWidgetLayout.Default
        return HomeWidgetLayout.restore(order.split(','), preferences[HiddenKey].orEmpty())
    }

    companion object {
        private val OrderKey = stringPreferencesKey("widget_order")
        private val HiddenKey = stringSetPreferencesKey("widget_hidden")
    }
}
