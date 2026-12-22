package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.QuickChatItem

internal fun quickChatExpiry(remainingMs: Long): String? = when {
    remainingMs <= 0 -> null
    remainingMs < 3_600_000 -> "即将消失"
    else -> "剩 ${remainingMs / 3_600_000} 小时"
}

internal fun quickChatUnread(items: List<QuickChatItem>, lastOpened: Long, now: Long): Int =
    items.count { !it.mine && it.expiresAt > now && it.expiresAt - 86_400_000L > lastOpened }

internal fun quickChatBadge(count: Int): String? = when {
    count == 0 -> null
    count >= 50 -> "50+ 条新"
    else -> "$count 条新"
}

internal fun quickChatSummary(feed: QuickChatFeed?, now: Long): String {
    val latest = feed?.items?.firstOrNull { it.expiresAt > now }
    return if (latest != null) "${latest.displayName}：${latest.body}" else "今日活跃 ${feed?.activeToday ?: "—"} 人"
}
