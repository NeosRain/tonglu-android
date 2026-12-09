package cn.tonglu.app.ui.community

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.toCategoryName
import coil3.compose.AsyncImage

internal fun communityTextCardPalette(name: String): AppPalette =
    AppPalette.entries[Math.floorMod(name.hashCode(), AppPalette.entries.size)]

internal fun communitySoftTint(accent: Color): Color =
    accent.copy(alpha = .12f).compositeOver(AppColors.SurfaceOpaque)

@Composable
internal fun CommunityRecommendationCard(
    post: PostDto, boardName: String?, actions: CommunityActions, appGlass: Boolean = false,
) {
    val media = remember(post.body) { parseCommunityPostMedia(decodeCommunityPostLayout(post.body).markdown) }
    val excerpt = remember(media.markdown) { markdownExcerpt(media.markdown) }
    val cover = media.images.firstOrNull()
    val title = post.title?.takeIf { it.isNotBlank() }
    val name = post.topics?.firstOrNull()?.topic?.name ?: boardName ?: post.category.toCategoryName()
    val color = if (appGlass) Color.Transparent else if (cover == null) {
        communitySoftTint(communityTextCardPalette(name).colors(AppTheme.darkState).accent)
    } else AppColors.Surface
    val origin = rememberLaunchSource(post.id, if (appGlass) AppSurfaceCorner else 14.dp,
        if (appGlass) AppColors.SurfaceOpaque else color)
    Surface(
        onClick = { origin.launch { actions.openPost(post) } },
        modifier = Modifier.fillMaxWidth().launchOrigin(origin).then(if (appGlass) Modifier.appSurface() else Modifier),
        color = color, shape = if (appGlass) AppSurfaceShape else RoundedCornerShape(14.dp),
    ) {
        Column {
            if (cover != null) CommunityCover(cover, appGlass)
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cover != null || title != null) {
                    Text(
                        title ?: excerpt.ifBlank { stringResource(R.string.community_image_post) },
                        color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (cover == null && excerpt.isNotBlank()) {
                    Text(excerpt, color = AppColors.TextPrimary, fontSize = 16.sp, lineHeight = 22.sp,
                        maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    UserAvatar(post.author?.displayName, post.author?.avatarUrl, Modifier.size(20.dp))
                    Text(post.author?.displayName ?: "同学", modifier = Modifier.weight(1f),
                        color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.FavoriteBorder, stringResource(R.string.community_like_count),
                        modifier = Modifier.size(14.dp), tint = AppColors.TextSecondary)
                    val likes = actions.interactions.likes[post.id]?.count ?: post._count?.likes ?: 0
                    Text(likes.toString(), color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CommunityCover(url: String, appGlass: Boolean) {
    var aspect by remember(url) { mutableFloatStateOf(1f) }
    var failed by remember(url) { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(aspect).then(if (appGlass) Modifier else Modifier.background(AppColors.ChipIdle)),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Text(stringResource(R.string.community_cover_failed), color = AppColors.TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(8.dp))
        } else {
            AsyncImage(
                model = url, contentDescription = null, modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                onSuccess = {
                    val image = it.result.image
                    if (image.width > 0 && image.height > 0) {
                        aspect = (image.width.toFloat() / image.height).coerceIn(3f / 4f, 4f / 3f)
                    }
                },
                onError = {
                    failed = true
                    Log.w("CommunityMedia", "帖子封面加载失败：${it.result.throwable.javaClass.simpleName}")
                },
            )
        }
    }
}
