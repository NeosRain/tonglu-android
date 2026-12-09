package cn.tonglu.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource

internal fun homeCommunityHighlights(posts: List<PostDto>): List<PostDto> = posts.take(3)

@Composable
internal fun HomeCommunityHighlights(
    highlights: CommunityResource<List<PostDto>>?,
    onOpenPost: (PostDto) -> Unit,
    onOpenCommunity: () -> Unit,
) {
    val posts = highlights?.value.orEmpty()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(stringResource(R.string.community_highlights), color = AppColors.TextPrimary,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            posts.forEach { post ->
                val origin = rememberLaunchSource(post.id, 12.dp, AppColors.Surface)
                val label = remember(post.title, post.body) {
                    post.title?.takeIf { it.isNotBlank() }
                        ?: markdownExcerpt(parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown).markdown)
                }
                Text(label.ifBlank { stringResource(R.string.community_image_post) },
                    color = AppColors.TextPrimary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).launchOrigin(origin)
                        .clickable { origin.launch { onOpenPost(post) } }.padding(vertical = 10.dp))
            }
            if (posts.isEmpty()) {
                CommunityStatus(
                    busy = highlights?.value == null && highlights?.error == null,
                    error = highlights?.error,
                    empty = stringResource(R.string.community_highlights_empty),
                    onNext = { if (highlights != null) highlights.attempt++ },
                )
            }
        }
        if (posts.isNotEmpty()) HorizontalDivider(color = AppColors.Divider)
        TextButton(onClick = onOpenCommunity, modifier = Modifier.heightIn(min = 48.dp).align(Alignment.End)) {
            Text(stringResource(R.string.community_see_more), color = AppColors.AccentInk)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.AccentInk)
        }
    }
}
