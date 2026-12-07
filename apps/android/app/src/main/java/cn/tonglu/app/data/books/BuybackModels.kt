package cn.tonglu.app.data.books

data class BookBuybackOffer(val accepting: Boolean, val prices: Map<BookCondition, Int>? = null)

data class BuybackQuote(
    val isbn: String,
    val title: String? = null,
    val coverUrl: String? = null,
    val listPrice: Int? = null,
    val accepting: Boolean,
    val reason: BuybackReason? = null,
    val prices: Map<BookCondition, Int>? = null,
)

enum class BuybackReason {
    NOT_LISTED, FULL, PAUSED, BUDGET,
}

internal fun buybackUnavailableLabel(reason: BuybackReason?): String = when (reason) {
    BuybackReason.NOT_LISTED -> "暂不收这本"
    BuybackReason.FULL -> "已收满"
    BuybackReason.PAUSED, BuybackReason.BUDGET, null -> "暂停收书"
}

enum class BuybackOrderStatus(val label: String) {
    BOOKED("已预约"), RECEIVED("已收书"), PAID("已付款"),
    REJECTED("已拒收"), CANCELLED("已取消"), NO_SHOW("已爽约"),
}

data class BuybackSession(
    val id: String,
    val startsAt: String,
    val endsAt: String,
    val place: String,
    val capacity: Int,
    val booked: Int,
) {
    val remaining: Int get() = (capacity - booked).coerceAtLeast(0)
}

data class BuybackOrderSession(val startsAt: String, val endsAt: String, val place: String)

data class BuybackOrder(
    val id: String,
    val isbn: String,
    val title: String,
    val condition: BookCondition,
    val quotedPrice: Int,
    val finalPrice: Int? = null,
    val status: BuybackOrderStatus,
    val session: BuybackOrderSession,
    val rejectReason: String? = null,
    val createdAt: String,
)

data class CreateBuybackOrder(val isbn: String, val condition: BookCondition, val sessionId: String, val contact: String)

internal fun formatBuybackPrice(cents: Int): String = "¥${formatBookYuan(cents)}"
