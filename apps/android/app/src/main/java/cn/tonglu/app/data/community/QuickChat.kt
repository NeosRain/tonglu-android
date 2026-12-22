package cn.tonglu.app.data.community

data class QuickChatFeed(val schoolId: String, val activeToday: Int, val items: List<QuickChatItem>)
data class QuickChatItem(
    val displayName: String, val body: String, val expiresAt: Long,
    val id: String? = null, val avatarUrl: String? = null, val mine: Boolean = false,
)
data class QuickChatRequest(val schoolId: String, val body: String)
data class QuickChatReceipt(val visible: Boolean, val moderationState: String)
