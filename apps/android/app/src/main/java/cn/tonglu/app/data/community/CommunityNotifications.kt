package cn.tonglu.app.data.community

data class NotificationPageDto(
    val items: List<CommunityNotificationDto>,
    val nextCursor: String?,
)

data class CommunityNotificationDto(
    val id: String,
    val type: String,
    val actor: NotificationActorDto?,
    val post: NotificationPostDto?,
    val commentId: String?,
    val commentSummary: String?,
    val text: String?,
    val createdAt: String,
    val read: Boolean,
    val contentDeleted: Boolean,
)

data class NotificationActorDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String?,
    val level: Int?,
)

data class NotificationPostDto(
    val id: String,
    val title: String?,
    val thumbnailUrl: String?,
    val clubId: String?,
    val channelId: String?,
)

data class NotificationUnreadDto(
    val total: Int = 0,
    val reply: Int = 0,
    val like: Int = 0,
    val mention: Int = 0,
    val follow: Int = 0,
    val system: Int = 0,
)

data class ReadNotificationsRequest(val group: String)
