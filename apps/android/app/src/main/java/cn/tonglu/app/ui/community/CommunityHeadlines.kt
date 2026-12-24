package cn.tonglu.app.ui.community

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.PublicProfileDto
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.PostPackCard
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.profile.publicProfileLink
import cn.tonglu.app.ui.relativeIsoTime
import cn.tonglu.app.ui.rememberLaunchSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import retrofit2.HttpException

/** 同一频道或不同频道里，同一作者的公开等级和关注状态只查一次。 */
internal class CommunityFeedAuthors(
    private val viewModel: AppViewModel,
    private val sessionId: String?,
    private val scope: CoroutineScope,
    private val context: Context,
    private val onFollowChanged: () -> Unit,
) {
    private val requested = mutableSetOf<String>()
    val profiles = mutableStateMapOf<String, PublicProfileDto>()
    val pending = mutableStateMapOf<String, Unit>()
    val signedIn get() = sessionId != null

    fun load(id: String) {
        if (!requested.add(id)) return
        scope.launch {
            communityResult {
                if (sessionId == null) viewModel.apiOrNull().publicProfile(id, null)
                else viewModel.communityAuthorized(sessionId) { publicProfile(id, it) }
            }.onSuccess { profiles[id] = it }
                .onFailure {
                    if (it !is HttpException || it.code() != 404) {
                        Log.w("Community", "帖子作者资料加载失败", it)
                    }
                }
        }
    }

    fun toggle(id: String) {
        if (sessionId == null) {
            viewModel.openLogin()
            return
        }
        val profile = profiles[id] ?: return
        val following = profile.viewerFollowing ?: return
        if (pending.put(id, Unit) != null) return
        scope.launch {
            try {
                communityResult {
                    viewModel.communityAuthorized(sessionId) {
                        if (following) unfollowProfile(it, id) else followProfile(it, id)
                    }
                }.onSuccess {
                    profiles[id] = profile.copy(viewerFollowing = it.following)
                    onFollowChanged()
                }.onFailure {
                    Toast.makeText(context, communityErrorMessage(it, "关注操作失败"), Toast.LENGTH_SHORT).show()
                }
            } finally {
                pending.remove(id)
            }
        }
    }
}

@Composable
internal fun CommunityBannerFrame(banner: @Composable () -> Unit) {
    AppSurface(Modifier.fillMaxWidth().padding(horizontal = CommunityPostCardGap)) { banner() }
}

/**
 * 帖子行加底部状态行。还没有帖子时状态行就是第一行，LazyColumn 按 key 记住第一行；
 * 帖子到了 key 不变就会跟着它跳到列表末尾，所以空列表用另一个 key（issue #105）。
 */
internal fun <T> LazyListScope.feedRows(
    rows: List<T>, key: (T) -> String, status: @Composable () -> Unit, row: @Composable (T) -> Unit,
) {
    items(rows, key = key) { row(it) }
    item(if (rows.isEmpty()) "status:empty" else "status") { status() }
}

@Composable
internal fun CommunityHeadlines(
    feed: CommunityList<PostDto>, state: LazyListState, top: Dp, bottom: Dp, search: String,
    actions: CommunityActions, authors: CommunityFeedAuthors, userId: String?, boardNames: Map<String, String>,
    empty: String, banner: (@Composable () -> Unit)? = null, bannerStatus: (@Composable () -> Unit)? = null,
    emptyAction: (@Composable () -> Unit)? = null,
) {
    val posts = visibleCommunityPosts(feed.items, actions, search)
    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(top = top + CommunityPostCardGap, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(CommunityPostCardGap),
    ) {
        if (search.isBlank()) {
            if (banner != null) item("banner") { CommunityBannerFrame(banner) }
            if (bannerStatus != null) item("bannerStatus") { bannerStatus() }
        } else item("searchHint") {
            Text("仅在当前列表中查找，没找到可滑到底加载更多", color = AppColors.TextSecondary,
                fontSize = 13.sp, modifier = Modifier.padding(horizontal = CommunityPostCardGap, vertical = 6.dp))
        }
        feedRows(posts, { "post:${it.id}" }, { CommunityFeedStatus(feed, posts, search, empty, emptyAction) }) { post ->
            CommunityHeadlineCard(post, post.boardId?.let(boardNames::get), actions, authors, userId)
        }
    }
}

@Composable
internal fun CommunityGuestFollowing(
    state: LazyListState, top: Dp, bottom: Dp, onLogin: () -> Unit, discover: @Composable () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(top = top + 16.dp, bottom = bottom)) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("登录后可看关注同学的新动态", color = AppColors.TextSecondary, fontSize = 14.sp)
                TextButton(onClick = onLogin) { Text("去登录") }
                discover()
            }
        }
    }
}

private val headlineHashtags = Regex("#[^#\\s](?:[^#\\r\\n]*?[^#\\s])?#")

@Composable
private fun CommunityHeadlineCard(
    post: PostDto, boardName: String?, actions: CommunityActions, authors: CommunityFeedAuthors, userId: String?,
) {
    val interactions = actions.interactions
    val context = LocalContext.current
    val origin = rememberLaunchSource(post.id, CommunityPostCardCorner, AppColors.SurfaceOpaque)
    val open = { origin.launch { actions.openPost(post) } }
    val media = remember(post.body) { parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown) }
    val excerpt = remember(media.markdown) { markdownExcerpt(media.markdown) }
    val accentInk = AppColors.AccentInk
    val body = remember(excerpt, accentInk) {
        buildAnnotatedString {
            append(excerpt)
            headlineHashtags.findAll(excerpt).forEach { token ->
                addStyle(SpanStyle(color = accentInk), token.range.first, token.range.last + 1)
            }
        }
    }
    val share = if (post.visibility == "PUBLIC") {
        { shareCommunityPost(context, post.id, post.title, post.body) { interactions.recordShare(post.id, post.shares != null) } }
    } else null
    val like = interactions.likes[post.id]
    val liked = like?.liked == true
    Column(
        Modifier.fillMaxWidth().padding(horizontal = CommunityPostCardGap).launchOrigin(origin)
            .clip(CommunityPostCardShape).background(AppColors.SurfaceOpaque).clickable(onClick = open)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp),
    ) {
        CommunityHeadlineAuthor(post, authors, userId, interactions.comments.returns) {
            CommunityFeedPostMenu(post, actions, share)
        }
        val labels = listOfNotNull("置顶".takeIf { post.pinnedAt != null }, "精华".takeIf { post.featuredAt != null })
        if (labels.isNotEmpty()) Text(labels.joinToString(" · "), color = accentInk, fontSize = 12.sp)
        CommunityPostTitle(post.title, post.school, FontWeight.SemiBold)
        if (body.isNotEmpty()) Text(body, color = AppColors.TextPrimary, fontSize = 15.sp, lineHeight = 22.sp,
            maxLines = 6, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        CommunityFeedImages(media, layout = null, fixedGrid = true)
        val boardId = post.boardId
        // 圈子标签和话题同排，酷安式一行排开。
        val boardChip: (@Composable () -> Unit)? = if (boardName != null && boardId != null) { {
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) {
                actions.navigate(CommunityDestination.Board(boardId))
            }, contentAlignment = Alignment.Center) {
                Text(boardName, color = accentInk, fontSize = 12.sp,
                    modifier = Modifier.background(AppColors.ChipIdle, AppSurfaceCapsule).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        } } else null
        CommunityTopics(post.topics.orEmpty(), leading = boardChip) { actions.navigate(CommunityDestination.Topic(it)) }
        post.linkedPack?.let { pack ->
            PostPackCard(pack = pack, onAction = { actions.openPack(pack) }, transparentContainer = true)
        }
        HorizontalDivider(Modifier.padding(top = 6.dp), color = AppColors.Divider)
        Row(Modifier.fillMaxWidth()) {
            PostInteractionCount(
                if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "点赞",
                like?.count ?: post._count?.likes, Modifier.weight(1f),
                enabled = post.id !in interactions.pendingLikes, selected = liked,
            ) { interactions.toggleLike(post) }
            PostInteractionCount(Icons.Outlined.ChatBubbleOutline, "评论", interactions.comments.of(post),
                Modifier.weight(1f), onClick = open)
            PostInteractionCount(Icons.Outlined.BookmarkBorder, "收藏", null, Modifier.weight(1f), caption = "收藏", onClick = open)
            PostInteractionCount(Icons.Outlined.Share, "分享", null, Modifier.weight(1f),
                caption = "分享", enabled = share != null, onClick = { share?.invoke() })
        }
    }
}

@Composable
private fun CommunityHeadlineAuthor(
    post: PostDto, authors: CommunityFeedAuthors, userId: String?, returns: Int, menu: @Composable () -> Unit,
) {
    val author = post.author
    val authorId = author?.id
    val profile = authorId?.let(authors.profiles::get)
    LaunchedEffect(authors, authorId) { authorId?.let(authors::load) }
    val time = remember(post.createdAt, returns) { relativeIsoTime(post.createdAt) }
    val meta = listOfNotNull(time.takeIf(String::isNotBlank), author?.cohortYear?.let { "$it 级" }).joinToString(" · ")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(author?.displayName, author?.avatarUrl, Modifier.size(40.dp).publicProfileLink(authorId, 20.dp))
        Column(Modifier.weight(1f).padding(start = 8.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(author?.displayName ?: "同学", Modifier.weight(1f, fill = false).publicProfileLink(authorId),
                    color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                profile?.level?.let {
                    Text("Lv.$it", modifier = Modifier.background(AppColors.ChipIdle, AppSurfaceCapsule).padding(horizontal = 5.dp),
                        color = AppColors.AccentInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (meta.isNotEmpty()) Text(meta, color = AppColors.TextSecondary, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (authorId != null && authorId != userId && (!authors.signedIn || profile?.viewerFollowing != null)) {
            val followed = profile?.viewerFollowing == true
            Button(
                onClick = { authors.toggle(authorId) }, enabled = authorId !in authors.pending,
                shape = AppSurfaceCapsule,
                modifier = Modifier.height(28.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                colors = communityFollowButtonColors(followed),
            ) {
                Text(if (followed) "已关注" else "+ 关注", fontSize = 12.sp, maxLines = 1)
            }
        }
        menu()
    }
}
