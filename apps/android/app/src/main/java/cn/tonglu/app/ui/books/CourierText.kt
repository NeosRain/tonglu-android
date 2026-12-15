package cn.tonglu.app.ui.books

import cn.tonglu.app.data.books.parseBookCents
import java.math.BigDecimal

internal fun courierFee(cents: Int): String =
    "¥" + BigDecimal.valueOf(cents.toLong(), 2).setScale(if (cents % 10 == 0) 1 else 2).toPlainString()

internal fun courierCents(input: String): Int? = parseBookCents(input)?.takeIf { it > 0 }

internal enum class CourierAction(val key: String, val label: String) {
    Accept("accept", "顺路接单"), Deliver("deliver", "标记送达"),
    Complete("complete", "确认完成"), Cancel("cancel", "取消订单"),
}

internal fun courierAction(status: String, mine: Boolean): CourierAction? = when (status) {
    "OPEN" -> if (mine) CourierAction.Cancel else CourierAction.Accept
    "ACCEPTED" -> CourierAction.Deliver.takeUnless { mine }
    "DELIVERED" -> CourierAction.Complete.takeIf { mine }
    else -> null
}

internal fun availableCourierAction(status: String, mine: Boolean, due: Long, now: Long): CourierAction? =
    courierAction(status, mine)?.takeUnless { it == CourierAction.Accept && now >= due }
