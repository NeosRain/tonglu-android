package cn.tonglu.app.ui.community

internal fun quickChatExpiry(remainingMs: Long): String? = when {
    remainingMs <= 0 -> null
    remainingMs < 3_600_000 -> "即将消失"
    else -> "${remainingMs / 3_600_000}h后消"
}
