package cn.tonglu.app.ui.books

import cn.tonglu.app.data.books.BookCondition
import cn.tonglu.app.data.books.formatBookYuan

internal data class ListingEmptyState(val message: String, val action: String)

internal fun listingEmptyState(count: Int): ListingEmptyState? =
    if (count == 0) ListingEmptyState("还没有在卖的书", "＋去发布二手书") else null

internal fun bookConditionLabel(value: String): String = when (value) {
    BookCondition.NEW.name -> "全新"
    BookCondition.LIKE_NEW.name -> "九成新"
    BookCondition.GOOD.name -> "有笔记"
    else -> "较旧"
}

internal fun bookTitleMaxLines() = 2

internal fun bookCoverColumns(widthDp: Int) = if (widthDp >= 600) 3 else 2

internal fun bookPriceLabel(price: Int): String = if (price == 0) "免费" else "¥${formatBookYuan(price)}"
