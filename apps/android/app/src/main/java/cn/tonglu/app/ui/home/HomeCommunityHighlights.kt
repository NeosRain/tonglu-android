package cn.tonglu.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.community.CommunityResource
import cn.tonglu.app.ui.community.CommunityStatus
import cn.tonglu.app.ui.community.decodeCommunityPostLayout
import cn.tonglu.app.ui.community.parseCommunityPostMedia
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource

internal fun homeCommunityHighlights(posts: List<PostDto>): List<PostDto> = posts.take(3)

private fun highlightLabel(post: PostDto): String =
    post.title?.takeIf { it.isNotBlank() }
        ?: markdownExcerpt(parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown).markdown)

@Composable
internal fun highlightsPreview(highlights: CommunityResource<List<PostDto>>?): String {
    val post = highlights?.value?.firstOrNull()
    return when {
        post != null -> remember(post.title, post.body) { highlightLabel(post) }
            .ifBlank { stringResource(R.string.community_image_post) }
        highlights?.error != null -> "社区精选暂不可用"
        highlights?.value == null -> "社区精选加载中"
        else -> stringResource(R.string.community_highlights_empty)
    }
}

@Composable
internal fun HomeCommunityHighlights(
    highlights: CommunityResource<List<PostDto>>?,
    onOpenPost: (PostDto) -> Unit,
    onOpenCommunity: () -> Unit,
) {
    val posts = highlights?.value.orEmpty()
    AppSurface(Modifier.fillMaxWidth()) {
        Column {
            Text(stringResource(R.string.community_highlights), color = AppColors.TextPrimary,
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
            posts.forEach { post ->
                val origin = rememberLaunchSource(post.id, 12.dp, AppColors.Surface)
                val label = remember(post.title, post.body) { highlightLabel(post) }
                Surface(
                    onClick = { origin.launch { onOpenPost(post) } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).launchOrigin(origin),
                    color = Color.Transparent, shape = RoundedCornerShape(12.dp),
                ) {
                    Text(label.ifBlank { stringResource(R.string.community_image_post) },
                        color = AppColors.TextPrimary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 12.dp))
                }
            }
            if (highlights != null && posts.isEmpty()) {
                CommunityStatus(
                    busy = highlights.value == null && highlights.error == null,
                    error = highlights.error,
                    empty = stringResource(R.string.community_highlights_empty),
                    onNext = { highlights.attempt++ },
                )
            }
            if (posts.isNotEmpty()) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = AppColors.Divider)
            TextButton(onClick = onOpenCommunity, modifier = Modifier.heightIn(min = 48.dp).align(Alignment.End).padding(end = 8.dp)) {
                Text(stringResource(R.string.community_see_more), color = AppColors.TextPrimary)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.TextPrimary)
            }
        }
    }
}
