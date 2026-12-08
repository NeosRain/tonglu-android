package cn.tonglu.app.data.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicHistoryStoreTest {
    private var payload: String? = null
    private fun store() = TopicHistoryStore(read = { payload }, write = { payload = it })

    @Test
    fun revisitUpdatesTheSameIdAndMovesItToTheTop() {
        val history = store()
        val original = TopicVisit("food", "食堂", 100)
        val other = TopicVisit("news", "最新消息", 200)
        val revisit = TopicVisit("food", "食堂指南", 300)

        history.record(original)
        history.record(other)
        history.record(revisit)

        assertEquals(listOf(revisit, other), store().all())
    }

    @Test
    fun keepsOnlyTheHundredMostRecentVisits() {
        val history = store()
        for (index in 110 downTo 1) {
            history.record(TopicVisit("topic-$index", "话题 $index", index.toLong()))
        }

        assertEquals((110 downTo 11).map { "topic-$it" }, store().all().map { it.id })
    }

    @Test
    fun removeLeavesOtherTopicsInHistory() {
        val history = store()
        val remaining = TopicVisit("news", "最新消息", 100)
        history.record(remaining)
        history.record(TopicVisit("food", "食堂", 200))

        history.remove("food")

        assertEquals(listOf(remaining), store().all())
    }

    @Test
    fun clearLeavesNoVisitsWhenReopened() {
        val history = store()
        history.record(TopicVisit("food", "食堂", 100))
        history.record(TopicVisit("news", "最新消息", 200))

        history.clear()

        assertTrue(store().all().isEmpty())
    }
}
