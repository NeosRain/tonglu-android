package cn.tonglu.app.ui.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeWidgetStoreTest {
    @Test fun `今日迁移为情境卡并保持位置`() {
        // 场景：旧布局中今日在工具前，迁移后保留位置并收起考试和明日首节。
        val layout = HomeWidgetLayout.restore(listOf("today", "exam_countdown", "tools"), emptySet())
        assertEquals(listOf("context", "tools"), layout.visibleKeys.take(2))
        assertTrue(layout.hidden.containsAll(listOf("exam_countdown", "tomorrow_first")))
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
