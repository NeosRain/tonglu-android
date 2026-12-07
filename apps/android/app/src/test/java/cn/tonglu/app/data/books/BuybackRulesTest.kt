package cn.tonglu.app.data.books

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BuybackRulesTest {
    @Test
    fun displaysExactYuanIncludingZeroAndFractionalAmounts() {
        assertEquals("¥0", formatBuybackPrice(0))
        assertEquals("¥0.05", formatBuybackPrice(5))
        assertEquals("¥12.3", formatBuybackPrice(1230))
        assertEquals("¥12", formatBuybackPrice(1200))
    }

    @Test
    fun explainsEachReasonForAnUnavailableQuote() {
        assertEquals("暂不收这本", buybackUnavailableLabel(BuybackReason.NOT_LISTED))
        assertEquals("已收满", buybackUnavailableLabel(BuybackReason.FULL))
        assertEquals("暂停收书", buybackUnavailableLabel(BuybackReason.PAUSED))
        assertEquals("暂停收书", buybackUnavailableLabel(BuybackReason.BUDGET))
        assertEquals("暂停收书", buybackUnavailableLabel(null))
    }

    @Test
    fun distinguishesAllBuybackOrderStatuses() {
        assertEquals(
            listOf("已预约", "已收书", "已付款", "已拒收", "已取消", "已爽约"),
            BuybackOrderStatus.entries.map { it.label },
        )
    }

    @Test
    fun quotePricesUseConditionKeysAndRemainInCents() {
        val offer = Gson().fromJson(
            """{"accepting":true,"prices":{"NEW":1200,"LIKE_NEW":1000,"GOOD":800,"WORN":400}}""",
            BookBuybackOffer::class.java,
        )
        assertEquals(
            mapOf(BookCondition.NEW to 1200, BookCondition.LIKE_NEW to 1000, BookCondition.GOOD to 800, BookCondition.WORN to 400),
            offer.prices,
        )
    }

    @Test
    fun olderListingResponsesKeepPeerToPeerDefaults() {
        val listing = Gson().fromJson("""{"id":"listing","status":"ON_SALE"}""", BookListing::class.java)
        assertFalse(listing.official)
        assertNull(listing.pickup)
    }
}
