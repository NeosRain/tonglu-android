package cn.tonglu.app.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.CommunityPublicStatsDto
import cn.tonglu.app.data.community.TopicDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import android.util.Log
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.school.defaultCommunityScope
import cn.tonglu.app.ui.PullRefreshQuote
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.square.toCategoryName
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import coil3.compose.AsyncImage

internal fun hotRankColor(rank: Int): Long = when (rank) {
    1 -> 0xFFE0A33A
    2 -> 0xFF94A3B8
    3 -> 0xFFC2410C
    else -> 0xFF808080
}

@Composable
internal fun CommunityHotPage(
    destination: CommunityDestination.Hot, viewModel: AppViewModel, revision: Int,
    actions: CommunityActions, onBack: () -> Unit,
) {
    CommunityPageHeader("今日热门", onBack)
    val api = viewModel.apiOrNull()
    val schools = LocalSchoolNavigation.current
    val schoolId = schools?.school?.id
    val range = if (schoolId == null) defaultCommunityScope(null) else destination.range
    val scopeQuery = range.query.takeIf { schools?.assignmentReady == true }
    val online = rememberCommunityResource("在线人数加载失败") { api.communityPublicStats() }
    val state = rememberLazyListState()
    key(revision, scopeQuery, schoolId) {
        var updated by remember { mutableStateOf<String?>(null) }
        val hot = rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "热榜加载失败", moreAvailable = { false }) { _, _ ->
            val posts = loadHotWithFallback({ api.communityHotToday(scopeQuery, schoolId) }, {
                api.scopedCommunityFeed("recommended", null, 0, scopeQuery, schoolId)
            }) { failure -> Log.w("Community", "今日热榜加载失败，退回推荐流", failure) }
            updated = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date())
            posts
        }
        PullRefreshQuote(onRefresh = {
            coroutineScope {
                launch { online.load() }
                hot.load(reset = true)
            }
        }) {
            CommunityHotList(hot, online, state, visibleCommunityPosts(hot.items, actions, destination.search),
                destination.search, actions.openPost, destination.boardNames,
                updated, range.label.takeIf { scopeQuery != null })
        }
    }
}

@Composable
internal fun CommunityHotList(
    feed: CommunityList<PostDto>, stats: CommunityResource<CommunityPublicStatsDto>, state: LazyListState,
    posts: List<PostDto>, search: String, onOpen: (PostDto) -> Unit, boardNames: Map<String, String>,
    updated: String?, range: String?,
) {
    val ranks = remember(feed.items) { feed.items.mapIndexed { index, post -> post.id to index + 1 }.toMap() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(start = CommunityPostCardGap, end = CommunityPostCardGap,
            top = CommunityPostCardGap, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(CommunityPostCardGap),
    ) {
        item("online") {
            Column(Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(Color(0xFFCA2C32), Color(0xFFE9530A))), CommunityPostCardShape,
            ).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("🔥 今日热门", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                val meta = listOfNotNull(stats.value?.online?.let { "在线 $it 人" }, updated?.let { "$it 更新" }, range)
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = Color.White, fontSize = 13.sp)
            }
        }
        items(posts, key = { "hot:${it.id}" }) { post ->
            CommunityHotRow(post, ranks.getValue(post.id), boardNames[post.boardId], onOpen)
        }
        item("status") { CommunityFeedStatus(feed, posts, search, stringResource(R.string.community_hot_empty)) }
        stats.error?.let { error ->
            item("statsError") { CommunityStatus(error = error) { stats.attempt++ } }
        }
    }
}

@Composable
private fun CommunityHotRow(post: PostDto, rank: Int, boardName: String?, onOpen: (PostDto) -> Unit) {
    val media = remember(post.body) { parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown) }
    val title = remember(post.title, media.markdown) {
        post.title?.takeIf(String::isNotBlank) ?: markdownExcerpt(media.markdown).ifBlank { "图片帖子" }
    }
    val color = Color(hotRankColor(rank))
    val origin = rememberLaunchSource(post.id, CommunityPostCardCorner, AppColors.SurfaceOpaque)
    Row(
        Modifier.fillMaxWidth().launchOrigin(origin).clip(CommunityPostCardShape).background(AppColors.SurfaceOpaque)
            .clickable(role = Role.Button) { origin.launch { onOpen(post) } }
            .heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 30.dp, height = 28.dp).background(AppColors.ChipIdle, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Text(rank.toString(), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = AppColors.TextPrimary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val heat = remember(post) {
                post.score?.let { java.text.DecimalFormat("0.##").format(it) }
                    ?: post._count?.let { postEngagement(post).toString() }
            }
            val meta = listOfNotNull(boardName ?: post.category.toCategoryName(), heat?.let { "热度 $it" })
            Text(meta.joinToString(" · "), color = AppColors.TextSecondary, fontSize = 12.sp)
        }
        media.images.firstOrNull()?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 64.dp, height = 48.dp)
                    .clip(RoundedCornerShape(8.dp)).background(AppColors.ChipIdle))
        }
    }
}

@Composable
internal fun CommunityTopicList(
    feed: CommunityList<TopicDto>, recent: CommunityResource<Map<String, Int?>>, state: LazyListState,
    top: Dp, bottom: Dp, search: String, actions: CommunityActions,
) {
    val topics = feed.items.filter { it.name.contains(search, true) || it.description.orEmpty().contains(search, true) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(topics, key = { "topic:${it.id}" }) { topic ->
            val origin = rememberLaunchSource(topic.id, AppSurfaceCorner, AppColors.Surface)
            Row(
                Modifier.fillMaxWidth().launchOrigin(origin).clip(RoundedCornerShape(AppSurfaceCorner))
                    .background(AppColors.Surface).clickable(role = Role.Button) {
                        origin.launch { actions.navigate(CommunityDestination.Topic(topic.id)) }
                    }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(AppColors.ChipIdle),
                    contentAlignment = Alignment.Center) {
                    Text(topic.name.take(1), color = AppColors.AccentInk, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    topic.coverUrl?.takeIf { it.startsWith("https://") }?.let {
                        AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(topic.name, color = AppColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val count = topic.postCount?.let { "$it 帖" } ?: recent.value?.get(topic.id)?.let { "近 7 天 $it 帖" }
                    if (count != null) Text(count, color = AppColors.TextSecondary, fontSize = 12.sp)
                }
            }
        }
        // 同 feedRows：空列表时状态行是第一行，不能让它带着列表跳到末尾。
        item(if (topics.isEmpty()) "status:empty" else "status") {
            if (search.isNotBlank() && topics.isEmpty() && feed.items.isNotEmpty() && !feed.busy) {
                CommunityStatus(empty = "当前列表没搜到相关话题")
            }
            CommunityListStatus(feed, "暂无话题")
        }
        recent.error?.let { error ->
            item("countsError") { CommunityStatus(error = error) { recent.attempt++ } }
        }
    }
}
