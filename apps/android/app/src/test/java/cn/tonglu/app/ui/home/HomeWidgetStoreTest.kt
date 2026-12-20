package cn.tonglu.app.ui.home

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeWidgetStoreTest {
    @Test fun `旧版升级收起重复组件并把情境卡放到课表下`() {
        // 场景：旧版今日排在课表前，升级后情境卡紧跟课表且收起三个重复组件（issue #058）
        withLayout("today,tools,exam_countdown,home_timetable,empty_classroom,tomorrow_first") { store ->
            val layout = store.layouts.first()
            assertEquals(listOf("tools", "home_timetable", "context", "community_highlights"), layout.visibleKeys)
            assertTrue(layout.hidden.containsAll(listOf("empty_classroom", "exam_countdown", "tomorrow_first")))
        }
    }

    @Test fun `已升级的布局只去重一次`() {
        // 场景：已保存新键的布局首次读取时去重，用户加回空教室后重读仍保留（issue #058）
        withLayout("context,tools,home_timetable,empty_classroom,exam_countdown,tomorrow_first") { store ->
            assertEquals(listOf("tools", "home_timetable", "context", "community_highlights"),
                store.layouts.first().visibleKeys)
            store.update { it.add(HomeWidgetId.Classroom) }
            assertEquals(listOf("tools", "home_timetable", "context", "community_highlights", "empty_classroom"),
                store.layouts.first().visibleKeys)
        }
    }

    @Test fun `情境卡已隐藏时保留独立组件`() {
        // 场景：用户已隐藏情境卡，升级后保留三个独立组件及其顺序（issue #058）
        withLayout("empty_classroom,context,tomorrow_first,home_timetable,exam_countdown", setOf("context")) { store ->
            assertEquals(listOf("empty_classroom", "tomorrow_first", "home_timetable", "exam_countdown",
                "community_highlights", "tools"), store.layouts.first().visibleKeys)
            assertFalse(store.consumeUpgradeHint())
        }
    }

    @Test fun `课表可以拖到情境卡下面`() {
        // 场景：将课表拖到情境卡下方，保存后重读仍按新顺序显示（issue #058）
        withLayout("home_timetable,context,tools") { store ->
            store.update { it.move(HomeTimetableKey, "context") }
            assertEquals(listOf("context", "home_timetable", "tools", "community_highlights"),
                store.layouts.first().visibleKeys)
        }
    }

    @Test fun `升级收起提示只显示一次`() {
        // 场景：升级后多次读取首页，只有首次进入编辑模式能取得收起提示（issue #058）
        withLayout("context,empty_classroom,home_timetable") { store ->
            store.layouts.first()
            store.layouts.first()
            assertTrue(store.consumeUpgradeHint())
            store.layouts.first()
            assertFalse(store.consumeUpgradeHint())
        }
    }

    private fun withLayout(
        order: String,
        hidden: Set<String> = emptySet(),
        test: suspend (HomeWidgetStore) -> Unit,
    ) = runBlocking {
        val job = SupervisorJob()
        // Windows 上 File.renameTo 不能覆盖已有文件，用 DataStore 的 Okio 存储验证连续写入。
        val data = PreferenceDataStoreFactory.create(
            storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) {
                temporary.root.resolve("widgets.preferences_pb").toOkioPath()
            },
            scope = CoroutineScope(Dispatchers.IO + job),
        )
        try {
            data.edit {
                it[stringPreferencesKey("widget_order")] = order
                it[stringSetPreferencesKey("widget_hidden")] = hidden
            }
            test(HomeWidgetStore(data))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test fun `今日隐藏状态和重新添加的组件能够保留`() {
        // 场景：用户曾隐藏今日，升级后手动加回考试和明日首节，再次读取时保留选择。
        val migrated = HomeWidgetLayout.restore(listOf("tools", "today"), setOf("today"))
        assertTrue("context" in migrated.hidden)
        val layout = migrated.add(HomeWidgetId.Exams).add(HomeWidgetId.Tomorrow)
        assertEquals(listOf("exam_countdown", "tomorrow_first"), layout.visibleKeys.takeLast(2))
        assertEquals(layout, HomeWidgetLayout.restore(layout.order, layout.hidden))
    }

    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun `新布局在课表下方显示情境卡`() = runBlocking {
        // 场景：首次打开首页，课表下方展示情境卡并收起重复组件。
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            temporary.root.resolve("widgets.preferences_pb")
        }
        try {
            val layout = HomeWidgetStore(store).layouts.first()
            assertEquals(listOf(HomeTimetableKey, "context", "empty_classroom",
                "community_highlights", "tools"), layout.visibleKeys)
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun orderAndVisibilitySurviveReopeningPreferences() = runBlocking {
        val file = temporary.root.resolve("widgets.preferences_pb")
        val writeJob = SupervisorJob()
        val writer = HomeWidgetStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + writeJob)) { file })
        val expected = try {
            writer.update {
                it.move(HomeWidgetId.Tools, HomeWidgetId.Context)
                    .hide(HomeWidgetId.Community)
                    .add(HomeWidgetId.Diary, HomeTimetableKey)
            }
        } finally {
            writeJob.cancelAndJoin()
        }
        val readJob = SupervisorJob()
        val reader = HomeWidgetStore(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + readJob)) { file })
        try {
            val restored = reader.layouts.first()
            assertEquals(expected, restored)
            assertEquals(listOf("diary", HomeTimetableKey, "tools", "context", "empty_classroom"),
                restored.visibleKeys)
        } finally {
            readJob.cancelAndJoin()
        }
    }

    @Test
    fun newWidgetsAppendWithoutReorderingOrUnhidingExistingWidgets() {
        val old = listOf("community_highlights", "today", "exam_countdown", HomeTimetableKey, "home_quick_cards")
        val migrated = HomeWidgetLayout.restore(old, setOf("community_highlights"))

        assertEquals(listOf("community_highlights", "context", "exam_countdown", HomeTimetableKey,
            "empty_classroom", "tomorrow_first", "tools", "hitokoto", "diary"), migrated.order)
        assertEquals(setOf("community_highlights", "exam_countdown", "tomorrow_first", "hitokoto", "diary"), migrated.hidden)
        assertEquals("tools", migrated.visibleKeys.last())
    }

    @Test
    fun addingAtEndOnlyInsertsOnce() {
        val withQuote = HomeWidgetLayout.Default.add(HomeWidgetId.Quote)
        assertEquals(HomeWidgetId.Quote.key, withQuote.visibleKeys.last())
        assertEquals(withQuote, withQuote.add(HomeWidgetId.Quote, HomeTimetableKey))
    }
}
