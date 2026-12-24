package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.OriginAlertDialog

import cn.tonglu.app.data.school.SchoolBadge
import cn.tonglu.app.data.school.postSchoolLabel
import cn.tonglu.app.ui.school.LocalSchoolNavigation

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.PostLikeState
import cn.tonglu.app.data.community.PostTopicDto
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.share.PostShareLinks
import cn.tonglu.app.ui.glass.PopupScrim
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.PostPackCard
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.profile.publicProfileLink
import cn.tonglu.app.ui.relativeIsoTime
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.toCategoryName
import coil3.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal val CommunityPostCardCorner = 10.dp
internal val CommunityPostCardShape = RoundedCornerShape(CommunityPostCardCorner)
internal val CommunityPostCardGap = 10.dp

/** 帖子详情里评论增删后的最新数量。列表重新拉到这篇帖子后，以服务端的数字为准。 */
internal class PostCommentCounts {
    private val latest = mutableStateMapOf<String, Int>()

    /** 每次从详情返回加一，列表据此按当前时间重算「几分钟前」。 */
    var returns by mutableIntStateOf(0)
        private set

    fun of(post: PostDto): Int? = latest[post.id] ?: post._count?.comments

    fun sync(postId: String, count: Int) { latest[postId] = count }

    fun returned() { returns++ }

    fun refreshed(posts: List<PostDto>): List<PostDto> = posts.onEach { latest.remove(it.id) }
}

internal class CommunityPostInteractions(
    private val viewModel: AppViewModel,
    private val sessionId: String?,
    private val scope: CoroutineScope,
    private val context: Context,
) {
    val hidden = mutableStateMapOf<String, Unit>()
    val likes = mutableStateMapOf<String, PostLikeState>()
    val favorites = mutableStateMapOf<String, Int>()
    val shares = mutableStateMapOf<String, Int>()
    val pendingLikes = mutableStateMapOf<String, Unit>()
    val comments = PostCommentCounts()

    fun toggleLike(post: PostDto) {
        if (sessionId == null) {
            viewModel.openLogin()
            return
        }
        val clubId = post.clubId?.takeIf { post.visibility == "MEMBERS" || post.visibility == "COHORT" }
        if (pendingLikes.put(post.id, Unit) != null) return
        scope.launch {
            try {
                communityResult {
                    viewModel.communityAuthorized(sessionId) { bearer ->
                        val id = post.id
                        if (clubId == null) {
                            if (postLikeState(bearer, id).liked) unlikePost(bearer, id) else likePost(bearer, id)
                        } else {
                            if (clubPostLikeState(bearer, clubId, id).liked) clubUnlikePost(bearer, clubId, id)
                            else clubLikePost(bearer, clubId, id)
                        }
                    }
                }.onSuccess { likes[post.id] = PostLikeState(it.liked, it.count) }
                    .onFailure { showPostMessage(context, communityErrorMessage(it, "点赞失败")) }
            } finally {
                pendingLikes.remove(post.id)
            }
        }
    }

    fun recordShare(postId: String, supported: Boolean) {
        if (sessionId == null || !supported) return
        scope.launch {
            communityResult {
                viewModel.communityAuthorized(sessionId) { sharePost(it, postId) }
            }.onSuccess { shares[postId] = maxOf(shares[postId] ?: 0, it.shares) }
                .onFailure {
                    Log.w("CommunityShare", "分享计数未记录：${it.javaClass.simpleName}")
                    showPostMessage(context, "分享数暂时没加上，不影响你发出去的链接")
                }
        }
    }
}

internal fun shareCommunityPost(
    context: Context, id: String, title: String?, body: String, onChooserOpened: () -> Unit,
) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, PostShareLinks.buildPostShareText(title, decodeCommunityPostLayout(body).markdown, id))
    }
    try {
        context.startActivity(Intent.createChooser(intent, "分享到"))
        onChooserOpened()
    } catch (error: ActivityNotFoundException) {
        Log.w("CommunityShare", "找不到系统分享应用", error)
        showPostMessage(context, "没有找到可以分享的应用")
    }
}

private fun showPostMessage(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

internal data class CommunityMenuAction(val label: String, val onClick: () -> Unit)

/** 自己的帖子给「删除」，别人的帖子给「举报」「不感兴趣」。 */
@Composable
internal fun CommunityFeedPostMenu(post: PostDto, actions: CommunityActions, onShare: (() -> Unit)?) {
    val mine = actions.isMine(post.author?.id)
    CommunityPostMenu(
        post.id,
        onReport = { actions.reportPost(post) }.takeUnless { mine },
        onHide = { actions.interactions.hidden[post.id] = Unit }.takeUnless { mine },
        onShare = onShare,
        onDelete = { actions.deletePost(post) }.takeIf { mine },
    )
}

@Composable
internal fun DeletePostDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    OriginAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除这篇帖子？") },
        text = { Text("删除后其他人看不到帖子和下面的回复，不能恢复。") },
        confirmButton = { TextButton(onClick = { closeWith { onDismiss(); onConfirm() } }) { Text("删除", color = AppColors.Danger) } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )
}

@Composable
internal fun CommunityPostMenu(
    postId: String,
    onReport: (() -> Unit)?,
    onHide: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onEdit: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    staffActions: List<CommunityMenuAction> = emptyList(),
) {
    val context = LocalContext.current
    var expanded by remember(postId) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.MoreHoriz, "帖子操作", tint = AppColors.TextSecondary)
        }
        PopupScrim(expanded)
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
            containerColor = AppColors.SurfaceOpaque) {
            listOf(
                "举报" to onReport,
                "不感兴趣" to onHide,
                "复制链接" to onShare?.let {
                    {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard.setPrimaryClip(ClipData.newPlainText("帖子链接", PostShareLinks.postWebUrl(postId)))
                    }
                },
                "分享" to onShare,
                "编辑" to onEdit,
                "删除" to onDelete,
                "刷新评论" to onRefresh,
            ).forEach { (label, action) ->
                if (action != null) DropdownMenuItem(text = { Text(label, color = AppColors.TextPrimary) }, onClick = {
                    expanded = false
                    action()
                })
            }
            staffActions.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.label, color = AppColors.TextPrimary) },
                    onClick = { expanded = false; entry.onClick() },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommunityTopics(
    topics: List<PostTopicDto>, appGlass: Boolean = false,
    leading: (@Composable () -> Unit)? = null, onOpen: (String) -> Unit,
) {
    if (topics.isEmpty() && leading == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        leading?.invoke()
        topics.forEach { (topic) ->
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onOpen(topic.id) },
                contentAlignment = Alignment.Center) {
                Text("#${topic.name}", color = AppColors.TextSecondary, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .then(if (appGlass) Modifier else Modifier.background(AppColors.ChipIdle))
                        .padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable
internal fun PostInteractionCount(
    icon: ImageVector, label: String, count: Int?, modifier: Modifier = Modifier,
    enabled: Boolean = true, selected: Boolean = false, stacked: Boolean = false,
    iconSize: Dp = 17.dp, minWidth: Dp = 48.dp, minHeight: Dp = 48.dp,
    caption: String? = null,
    onClick: () -> Unit,
) {
    val color = if (selected) AppColors.Accent else AppColors.TextSecondary
    // 选中态的文字用强调字色（AccentInk），11sp 的计数也能达到正文可读性；
    // 图标仍用主色，保持「激活态主色」的观感。
    val textColor = if (selected) AppColors.AccentInk else AppColors.TextSecondary
    val symbol: @Composable () -> Unit = { Icon(icon, label.takeIf { caption == null }, Modifier.size(iconSize), tint = color) }
    val number: @Composable () -> Unit = {
        (caption ?: count?.toString())?.let { Text(it, fontSize = 11.sp, color = textColor, maxLines = 1) }
    }
    Box(modifier.sizeIn(minWidth = minWidth, minHeight = minHeight)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        if (stacked) Column(horizontalAlignment = Alignment.CenterHorizontally) { symbol(); number() }
        else Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            symbol()
            number()
        }
    }
}

@Composable
internal fun CommunityPostCard(post: PostDto, source: String?, actions: CommunityActions, appGlass: Boolean = false) {
    val context = LocalContext.current
    val interactions = actions.interactions
    val origin = rememberLaunchSource(post.id, CommunityPostCardCorner, AppColors.SurfaceOpaque)
    val open = { origin.launch { actions.openPost(post) } }
    val content = remember(post.body) { decodeCommunityPostLayout(post.body) }
    val media = remember(content) { parseCommunityPostMedia(content.markdown) }
    val firstLine = media.markdown.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val explicitTitle = post.title?.takeIf { it.isNotBlank() }
    val headline = explicitTitle ?: remember(firstLine) { markdownExcerpt(firstLine) }
    val excerpt = remember(media.markdown, explicitTitle, firstLine) {
        markdownExcerpt(if (explicitTitle == null) media.markdown.removePrefix(firstLine) else media.markdown)
    }
    val share = if (post.visibility == "PUBLIC") {
        { shareCommunityPost(context, post.id, post.title, post.body) { interactions.recordShare(post.id, post.shares != null) } }
    } else null
    val time = remember(post.createdAt, interactions.comments.returns) { relativeIsoTime(post.createdAt) }
    val sourceName = source ?: post.category.toCategoryName()
    val like = interactions.likes[post.id]
    Surface(Modifier.fillMaxWidth().launchOrigin(origin),
        shape = CommunityPostCardShape, color = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary) {
        Column(Modifier.clickable(onClick = open).padding(start = 14.dp, end = 14.dp, top = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(post.author?.displayName, post.author?.avatarUrl,
                    Modifier.size(36.dp).publicProfileLink(post.author?.id, 18.dp))
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(post.author?.displayName ?: "同学", fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.publicProfileLink(post.author?.id))
                    Text(listOf("来自 $sourceName", time).filter(String::isNotBlank).joinToString(" · "),
                        color = if (appGlass) AppColors.TextSecondary else AppColors.TextMuted,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CommunityFeedPostMenu(post, actions, share)
            }
            val labels = listOfNotNull("置顶".takeIf { post.pinnedAt != null }, "精华".takeIf { post.featuredAt != null })
            if (labels.isNotEmpty()) {
                Text(labels.joinToString(" · "), color = if (appGlass) AppColors.TextPrimary else AppColors.AccentInk, fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                        .then(if (appGlass) Modifier else Modifier.background(AppColors.ChipIdle, RoundedCornerShape(50)))
                        .padding(horizontal = 8.dp, vertical = 2.dp))
            }
            CommunityPostTitle(headline, post.school, FontWeight.Bold)
            CommunityFeedImages(media, content.layout)
            if (excerpt.isNotBlank()) Text(excerpt, fontSize = 14.sp, lineHeight = 21.sp,
                color = AppColors.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp))
            CommunityTopics(post.topics.orEmpty(), appGlass) { actions.navigate(CommunityDestination.Topic(it)) }
            post.linkedPack?.let { pack ->
                PostPackCard(pack = pack, onAction = { actions.openPack(pack) }, transparentContainer = appGlass)
            }
            Row(Modifier.fillMaxWidth()) {
                val liked = like?.liked == true
                PostInteractionCount(if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "点赞",
                    like?.count ?: post._count?.likes ?: 0, Modifier.weight(1f), post.id !in interactions.pendingLikes,
                    selected = liked) { interactions.toggleLike(post) }
                PostInteractionCount(Icons.Outlined.ChatBubbleOutline, "评论", interactions.comments.of(post) ?: 0, Modifier.weight(1f),
                    onClick = open)
                PostInteractionCount(Icons.Outlined.BookmarkBorder, "收藏", interactions.favorites[post.id] ?: post._count?.favorites,
                    Modifier.weight(1f), onClick = open)
                if (share != null) PostInteractionCount(Icons.Outlined.Share, "分享",
                    interactions.shares[post.id] ?: post.shares, Modifier.weight(1f), onClick = share)
            }
        }
    }
}

@Composable
internal fun CommunityPostTitle(title: String?, school: SchoolBadge?, weight: FontWeight) {
    val label = postSchoolLabel(LocalSchoolNavigation.current?.assignment?.school?.id, school)
    if (title.isNullOrBlank() && label == null) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        title?.takeIf(String::isNotBlank)?.let {
            Text(it, fontWeight = weight, fontSize = 17.sp, color = AppColors.TextPrimary, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        }
        label?.let {
            Text(it, color = AppColors.AccentInk, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 106.dp).background(AppColors.ChipIdle, RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}

@Composable
internal fun CommunityFeedImages(media: CommunityPostMedia, layout: CommunityPostLayout?, fixedGrid: Boolean = false) {
    if (media.images.isEmpty()) return
    val cover = media.images.firstOrNull().takeIf { layout?.hasCover == true }
    val images = if (cover == null) media.images else media.images.drop(1)
    val columns = if (layout != null || (fixedGrid && images.size > 1)) 3 else minOf(images.size, 3)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cover?.let { FeedImage(it, Modifier.fillMaxWidth().aspectRatio(16f / 9f), label = "帖子封面") }
        images.chunked(columns).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { columnIndex, url ->
                    val extra = media.extraImages.takeIf {
                        it > 0 && rowIndex * columns + columnIndex == images.lastIndex
                    }
                    FeedImage(url, Modifier.weight(1f).aspectRatio(if (columns == 1) 16f / 9f else 1f), extra = extra)
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FeedImage(url: String, modifier: Modifier, label: String = "帖子图片", extra: Int? = null) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(AppColors.ChipIdle), contentAlignment = Alignment.Center) {
        var failed by remember(url) { mutableStateOf(false) }
        if (failed) Text("图片加载失败", color = AppColors.TextMuted, fontSize = 12.sp)
        else AsyncImage(model = url, contentDescription = label, contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(), onError = {
                failed = true
                Log.w("CommunityMedia", "帖子图片加载失败：${it.result.throwable.javaClass.simpleName}")
            })
        if (extra != null) Box(Modifier.matchParentSize().background(AppColors.CanvasOpaque.copy(alpha = 0.8f)),
            contentAlignment = Alignment.Center) {
            Text("+$extra", color = AppColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
    }
}
