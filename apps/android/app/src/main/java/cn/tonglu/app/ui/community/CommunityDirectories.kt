package cn.tonglu.app.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.themeColor
import coil3.compose.AsyncImage

@Composable
internal fun CommunityHotList(
    feed: CommunityList<PostDto>, stats: CommunityResource<CommunityPublicStatsDto>, state: LazyListState,
    top: Dp, bottom: Dp, search: String, actions: CommunityActions,
) {
    val posts = visibleCommunityPosts(feed.items, actions, search)
    val ranks = remember(feed.items) { feed.items.mapIndexed { index, post -> post.id to index + 1 }.toMap() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top + 8.dp, bottom = bottom),
    ) {
        item("online") {
            val online = stats.value?.online
            Text(
                if (online == null) "今日热门" else "今日热门 · 在线 $online 人",
                color = AppColors.TextSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
            )
        }
        itemsIndexed(posts, key = { _, post -> "hot:${post.id}" }) { index, post ->
            CommunityHotRow(post, ranks.getValue(post.id), index == 0, index == posts.lastIndex, actions.openPost)
        }
        item("status") { CommunityFeedStatus(feed, posts, search, stringResource(R.string.community_hot_empty)) }
        stats.error?.let { error ->
            item("statsError") { CommunityStatus(error = error) { stats.attempt++ } }
        }
    }
}

@Composable
private fun CommunityHotRow(post: PostDto, rank: Int, first: Boolean, last: Boolean, onOpen: (PostDto) -> Unit) {
    val media = remember(post.body) { parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown) }
    val title = remember(post.title, media.markdown) {
        post.title?.takeIf(String::isNotBlank) ?: markdownExcerpt(media.markdown).ifBlank { "图片帖子" }
    }
    val color = when (rank) {
        1 -> AppColors.Danger
        2 -> AppPalette.Ember.colors(AppTheme.darkState).accentInk
        3 -> themeColor(Color(0xFF815A00), Color(0xFFEBC56C))
        else -> AppColors.TextSecondary
    }
    val topCorner = if (first) AppSurfaceCorner else 0.dp
    val bottomCorner = if (last) AppSurfaceCorner else 0.dp
    val shape = RoundedCornerShape(topStart = topCorner, topEnd = topCorner, bottomStart = bottomCorner, bottomEnd = bottomCorner)
    val origin = rememberLaunchSource(post.id, 0.dp, AppColors.Surface)
    Column(
        Modifier.fillMaxWidth().launchOrigin(origin).clip(shape).background(AppColors.Surface)
            .clickable(role = Role.Button) { origin.launch { onOpen(post) } },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 30.dp, height = 28.dp).background(AppColors.ChipIdle, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center) {
                Text(rank.toString(), color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = AppColors.TextPrimary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val counts = post._count
                val meta = listOfNotNull(counts?.reads?.let { "$it 浏览" }, counts?.comments?.let { "$it 评论" })
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = AppColors.TextSecondary, fontSize = 12.sp)
            }
            media.images.firstOrNull()?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp)).background(AppColors.ChipIdle))
            }
        }
        if (!last) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = AppColors.Divider)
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
        item("status") {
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
