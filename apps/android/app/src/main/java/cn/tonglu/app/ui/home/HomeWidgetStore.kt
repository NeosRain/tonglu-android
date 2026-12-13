package cn.tonglu.app.ui.home

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
    Today("today", "今日", HomeWidgetCategory.Courses, "今日课程和下一节课"),
    Exams("exam_countdown", "考试倒计时", HomeWidgetCategory.Learning, "查看最近的置顶考试"),
    Classroom("empty_classroom", "空教室", HomeWidgetCategory.Campus, "查看当前空闲教室"),
    Tomorrow("tomorrow_first", "明日首节", HomeWidgetCategory.Courses, "明天的第一节课"),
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
    val separateExam: Boolean = false,
) {
    val visibleKeys get() = order.filterNot(hidden::contains)

    // 原版倒计时在「今日」底部。两项仍相邻时可沿用该布局。
    val inlineExam get() = !separateExam && visibleKeys.zipWithNext().any { (first, second) ->
        first == HomeWidgetId.Today.key && second == HomeWidgetId.Exams.key
    }

    fun move(from: HomeWidgetId, to: HomeWidgetId): HomeWidgetLayout {
        if (from == to || from.key in hidden || to.key in hidden) return this
        val destination = order.indexOf(to.key)
        return copy(separateExam = separateExam || from == HomeWidgetId.Exams, order = order.toMutableList().apply {
            remove(from.key)
            add(destination, from.key)
        })
    }

    fun hide(id: HomeWidgetId) = copy(hidden = hidden + id.key, separateExam = separateExam || id == HomeWidgetId.Exams)

    fun add(id: HomeWidgetId, before: String? = null): HomeWidgetLayout {
        if (id.key !in hidden) return this
        val updated = order - id.key
        val index = updated.indexOf(before).takeIf { it >= 0 } ?: updated.size
        return copy(order = updated.toMutableList().apply { add(index, id.key) }, hidden = hidden - id.key,
            separateExam = separateExam || id == HomeWidgetId.Exams)
    }

    companion object {
        private val defaultOrder = HomeWidgetId.entries.map { it.key }.toMutableList().apply {
            add(2, HomeTimetableKey)
        }.toList()
        private val hiddenByDefault = HomeWidgetId.entries.filterNot { it.visibleByDefault }.map { it.key }.toSet()
        val Default = HomeWidgetLayout(defaultOrder, hiddenByDefault)

        fun restore(savedOrder: List<String>, savedHidden: Set<String>, separateExam: Boolean = false): HomeWidgetLayout {
            // 旧组合在原位拆开，隐藏状态一并继承。下次编辑时落盘为新键。
            val legacy = "home_quick_cards"
            fun split(key: String) = if (key == legacy) {
                listOf(HomeWidgetId.Classroom.key, HomeWidgetId.Tomorrow.key)
            } else listOf(key)
            // 先按旧槽位补课表，否则第三个槽位可能正落在拆开的两张卡之间。
            val known = savedOrder.filter { it == legacy || it in defaultOrder }.distinct()
            val normalized = (known + defaultOrder).distinct().toMutableList()
            if (HomeTimetableKey !in known) {
                normalized.remove(HomeTimetableKey)
                normalized.add(2, HomeTimetableKey)
            }
            val hidden = savedHidden.flatMap(::split).filterTo(mutableSetOf()) { HomeWidgetId.fromKey(it) != null }
            return HomeWidgetLayout(normalized.flatMap(::split).distinct(), hidden + (hiddenByDefault - known.toSet()), separateExam)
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
            preferences[SeparateExamKey] = layout.separateExam
        })

    private fun read(preferences: Preferences): HomeWidgetLayout {
        val order = preferences[OrderKey] ?: return HomeWidgetLayout.Default
        return HomeWidgetLayout.restore(order.split(','), preferences[HiddenKey].orEmpty(), preferences[SeparateExamKey] == true)
    }

    companion object {
        private val OrderKey = stringPreferencesKey("widget_order")
        private val HiddenKey = stringSetPreferencesKey("widget_hidden")
        private val SeparateExamKey = booleanPreferencesKey("widget_separate_exam")
    }
}
