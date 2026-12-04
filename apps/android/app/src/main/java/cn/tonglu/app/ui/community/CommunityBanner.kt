package cn.tonglu.app.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.ClubActivityDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.clubs.BANNER_ASPECT
import cn.tonglu.app.ui.clubs.ClubActivityBannerCard
import cn.tonglu.app.ui.clubs.animationsDisabledFrom
import cn.tonglu.app.ui.clubs.nextBannerIndex
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.toCategoryName
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import retrofit2.http.GET
import top.yukonga.miuix.kmp.basic.Text

internal interface CommunityActivityBannerApi {
    @GET("clubs/activities/upcoming")
    suspend fun upcoming(): List<ClubActivityDto>

    companion object {
        val service by lazy { ApiFactory.createService(CommunityActivityBannerApi::class.java) }
    }
}

private const val BannerIntervalMs = 4_000L
private const val BannerItemsPerSource = 5

internal fun communityFeaturedPosts(posts: List<PostDto>): List<PostDto> = posts
    .filter { it.featuredAt != null && it.visibility == "PUBLIC" }
    .sortedByDescending { it.featuredAt }
    .distinctBy(PostDto::id)
    .take(BannerItemsPerSource)

internal fun featuredBannerCover(media: CommunityPostMedia): String? = media.images.firstOrNull()

private sealed interface BannerPage {
    val key: String

    data class Featured(val post: PostDto) : BannerPage {
        override val key = "featured:${post.id}"
    }

    data class Activity(val activity: ClubActivityDto) : BannerPage {
        override val key = "activity:${activity.id}"
    }
}

@Composable
internal fun CommunityBanner(
    posts: List<PostDto>,
    activities: List<ClubActivityDto>,
    visible: Boolean,
    onPost: (PostDto) -> Unit,
    onActivity: (ClubActivityDto) -> Unit,
) {
    val pages = remember(posts, activities) {
        posts.map { BannerPage.Featured(it) } + activities.distinctBy(ClubActivityDto::id)
            .take(BannerItemsPerSource).map { BannerPage.Activity(it) }
    }
    if (pages.isEmpty()) return
    val pager = rememberPagerState { pages.size }
    val pageHeights = remember(pages) { mutableStateMapOf<String, Int>() }
    var held by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val animationsDisabled = remember(context, lifecycle) { animationsDisabledFrom(context) }
    LaunchedEffect(pages, visible, held, lifecycle, animationsDisabled) {
        if (!visible || held || pages.size < 2 || lifecycle != Lifecycle.State.RESUMED || animationsDisabled) {
            return@LaunchedEffect
        }
        while (true) {
            snapshotFlow { pager.isScrollInProgress }.first { !it }
            delay(BannerIntervalMs)
            pager.animateScrollToPage(nextBannerIndex(pager.settledPage, pages.size, animationsDisabled))
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        HorizontalPager(
            state = pager,
            key = { pages[it].key },
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                // 观察按住和抬起，点击、横滑及纵向滚动仍交给各自的 Compose 手势。
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    held = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        held = false
                    }
                }
            }.clipToBounds().layout { measurable, constraints ->
                // 横滑时 Pager 会同时测量相邻页，外层只用当前页的高度。
                val placeable = measurable.measure(constraints)
                val height = pages.getOrNull(pager.currentPage)?.let { pageHeights[it.key] } ?: placeable.height
                layout(placeable.width, constraints.constrainHeight(height)) {
                    placeable.placeRelative(0, 0)
                }
            },
        ) { index ->
            val page = pages[index]
            val origin = rememberLaunchSource(page.key, 12.dp, AppColors.SurfaceOpaque)
            val modifier = Modifier.fillMaxWidth().onSizeChanged { pageHeights[page.key] = it.height }
                .launchOrigin(origin).clickable(role = Role.Button) {
                    origin.launch {
                        when (page) {
                            is BannerPage.Featured -> onPost(page.post)
                            is BannerPage.Activity -> onActivity(page.activity)
                        }
                    }
                }
            when (page) {
                is BannerPage.Featured -> FeaturedBannerCard(page.post, modifier)
                is BannerPage.Activity -> ClubActivityBannerCard(
                    page.activity, modifier.padding(bottom = 12.dp), titleMinLines = 2,
                )
            }
        }
        if (pages.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                pages.indices.forEach { index ->
                    val color = if (index == pager.currentPage) AppColors.Accent else AppColors.Divider
                    Box(Modifier.size(6.dp).background(color, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun FeaturedBannerCard(post: PostDto, modifier: Modifier) {
    val media = remember(post.body) { parseCommunityPostMedia(post.body) }
    val title = remember(post.title, media.markdown) {
        post.title?.takeIf(String::isNotBlank) ?: markdownExcerpt(media.markdown).ifBlank { "精选帖" }
    }
    val image = featuredBannerCover(media)
    val shape = RoundedCornerShape(12.dp)
    if (image == null) {
        val topic = post.topics?.firstOrNull()?.topic?.name ?: when (post.category) {
            "ACTIVITY" -> "活动"
            "QUESTION" -> "问答"
            else -> post.category.toCategoryName()
        }
        Row(
            modifier.clip(shape).background(AppColors.SurfaceOpaque).heightIn(min = 112.dp).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(64.dp).background(AppColors.ChipIdle, shape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Tag, contentDescription = null, tint = AppColors.AccentInk)
            }
            FeaturedBannerText(title, "精选 · $topic", Modifier.weight(1f))
        }
        return
    }

    val gradient = Brush.linearGradient(listOf(AppColors.Accent.copy(alpha = .28f), AppColors.Surface))
    Column(modifier.padding(bottom = 12.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(BANNER_ASPECT).clip(shape).background(gradient)) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize())
        }
        FeaturedBannerText(title, "精选帖", Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun FeaturedBannerText(title: String, subtitle: String, modifier: Modifier) {
    Column(modifier) {
        Text(title, color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = AppColors.TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
