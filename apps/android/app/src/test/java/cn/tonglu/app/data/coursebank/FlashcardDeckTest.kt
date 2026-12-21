package cn.tonglu.app.data.coursebank

import org.junit.Assert.*
import org.junit.Test

class FlashcardDeckTest {
    @Test
    fun `不会的题排到末尾最多三次`() {
        // 场景：不会的卡排队再出，模糊和会了不重排，第三次不会也结束。
        val deck = FlashcardDeck(listOf("q1", "q2", "q3"))
        assertEquals("q1", deck.current)
        deck.rate(SelfRating.UNKNOWN)
        assertEquals("q2", deck.current)
        deck.rate(SelfRating.FUZZY)
        assertEquals("q3", deck.current)
        deck.rate(SelfRating.KNOWN)
        assertEquals("q1", deck.current)
        deck.rate(SelfRating.UNKNOWN)
        assertEquals("q1", deck.current)
        deck.rate(SelfRating.UNKNOWN)
        assertNull(deck.current)
    }

    @Test fun `有概念时闪卡只用概念`() {
        // 场景：题库同时有题和概念，整轮只展示术语和解释（issue #082）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "题目")),
            concepts = listOf(CourseConcept("c1", "遥感", "非接触探测")))
        val cards = FlashcardDeck.cards(bank)
        assertEquals(listOf("c1"), cards.map { it.id })
        assertEquals("遥感", cards.single().prompt)
        assertEquals("非接触探测", cards.single().reference)
    }

    @Test fun `再刷一轮包含已会的卡`() {
        // 场景：旧题库没有概念，题目评为会了后再开一轮仍包含全部题（issue #082）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "甲"), CourseQuestion("q2", "short", "乙")))
        val deck = FlashcardDeck(FlashcardDeck.cards(bank).map { it.id })
        deck.rate(SelfRating.KNOWN)
        deck.rate(SelfRating.FUZZY)
        assertNull(deck.current)
        deck.restart()
        assertEquals(2, deck.remaining)
        assertEquals("q1", deck.current)
        deck.rate(SelfRating.KNOWN)
        assertEquals("q2", deck.current)
    }
}
