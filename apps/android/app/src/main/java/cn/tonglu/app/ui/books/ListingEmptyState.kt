package cn.tonglu.app.ui.books

internal data class ListingEmptyState(val message: String, val action: String)

internal fun listingEmptyState(count: Int): ListingEmptyState? =
    if (count == 0) ListingEmptyState("还没有发布过二手书", "去发布") else null
