package cn.tonglu.app.ui.home

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HomeWidgetStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun newStoreUsesExistingHomeOrder() = runBlocking {
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            temporary.root.resolve("widgets.preferences_pb")
        }
        try {
            val layout = HomeWidgetStore(store).layouts.first()
            assertEquals(listOf("today", "exam_countdown", HomeTimetableKey, "empty_classroom", "tomorrow_first",
                "community_highlights", "tools"), layout.visibleKeys)
            assertTrue(layout.inlineExam)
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
                it.move(HomeWidgetId.Tools, HomeWidgetId.Today)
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
            assertEquals(listOf("tools", "today", "exam_countdown", "diary", HomeTimetableKey, "empty_classroom", "tomorrow_first"),
                restored.visibleKeys)
        } finally {
            readJob.cancelAndJoin()
        }
    }

    @Test
    fun newWidgetsAppendWithoutReorderingOrUnhidingExistingWidgets() {
        val old = listOf("community_highlights", "today", "exam_countdown", HomeTimetableKey, "home_quick_cards")
        val migrated = HomeWidgetLayout.restore(old, setOf("community_highlights"))

        assertEquals(old.dropLast(1) + listOf("empty_classroom", "tomorrow_first", "tools", "hitokoto", "diary"), migrated.order)
        assertEquals(setOf("community_highlights", "hitokoto", "diary"), migrated.hidden)
        assertEquals("tools", migrated.visibleKeys.last())
    }

    @Test
    fun readdingAnExamImmediatelyAfterTodayKeepsItIndependent() {
        val restored = HomeWidgetLayout.Default.hide(HomeWidgetId.Exams).add(HomeWidgetId.Exams, HomeTimetableKey)
        assertEquals(HomeWidgetLayout.Default.visibleKeys, restored.visibleKeys)
        assertFalse(restored.inlineExam)
    }

    @Test
    fun addingAtEndOnlyInsertsOnce() {
        val withQuote = HomeWidgetLayout.Default.add(HomeWidgetId.Quote)
        assertEquals(HomeWidgetId.Quote.key, withQuote.visibleKeys.last())
        assertEquals(withQuote, withQuote.add(HomeWidgetId.Quote, HomeTimetableKey))
    }
}
