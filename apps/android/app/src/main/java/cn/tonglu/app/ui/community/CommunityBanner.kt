package cn.tonglu.app.ui.community

import androidx.compose.ui.graphics.lerp
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.R
import cn.tonglu.app.data.ClubActivityDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.CommunityHomeBannerDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.clubs.BANNER_ASPECT
import cn.tonglu.app.ui.clubs.ClubActivityBannerCard
import cn.tonglu.app.ui.clubs.activityPhase
import cn.tonglu.app.ui.clubs.activityTimeLabel
import cn.tonglu.app.ui.clubs.animationsDisabledFrom
import cn.tonglu.app.ui.clubs.nextBannerIndex
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.toCategoryName
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

internal fun openCommunityBannerContact(context: Context, target: String) {
    val uri = Uri.parse(target)
    if (uri.scheme != "mailto") {
        Log.w("CommunityBanner", "未识别的横幅入口")
        Toast.makeText(context, "这个横幅暂时无法打开", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, uri))
    } catch (error: ActivityNotFoundException) {
        Log.w("CommunityBanner", "找不到系统邮件应用", error)
        Toast.makeText(context, "没有找到可以打开邮件的应用", Toast.LENGTH_SHORT).show()
    }
}

private sealed interface BannerPage {
    val key: String

    data class Featured(val post: PostDto) : BannerPage {
        override val key = "featured:${post.id}"
    }

    data class Activity(val activity: ClubActivityDto) : BannerPage {
        override val key = "activity:${activity.id}"
    }

    data class Managed(val banner: CommunityHomeBannerDto) : BannerPage {
        override val key = "managed:${banner.key}"
    }
}

/** 后台没配广告时，服务端仍会下发「广告位招租」占位；没有图片也没有副标题就不占一页。 */
internal fun visibleCommunityBanners(banners: List<CommunityHomeBannerDto>): List<CommunityHomeBannerDto> =
    banners.filterNot { it.key == "ad" && it.imageUrl.isNullOrBlank() && it.subtitle.isNullOrBlank() }

@Composable
internal fun CommunityBanner(
    posts: List<PostDto>,
    activities: List<ClubActivityDto>,
    visible: Boolean,
    onPost: (PostDto) -> Unit,
    onActivity: (ClubActivityDto) -> Unit,
    appGlass: Boolean = false,
    managed: List<CommunityHomeBannerDto> = emptyList(),
    onManaged: (CommunityHomeBannerDto) -> Unit = {},
) {
    val pages = remember(posts, activities, managed) {
        if (managed.isNotEmpty()) managed.map { BannerPage.Managed(it) }
        else posts.map { BannerPage.Featured(it) } + activities.distinctBy(ClubActivityDto::id)
            .take(BannerItemsPerSource).map { BannerPage.Activity(it) }
    }
    if (pages.isEmpty()) return
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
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
            if (!bannerCanAdvance(held, pager.isScrollInProgress)) continue
            pager.animateScrollToPage(nextBannerIndex(pager.settledPage, pages.size, animationsDisabled))
        }
    }
    // 先让内层 Pager 处理横滑，边界剩余位移和惯性不交给外层频道。
    val boundary = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                Offset(available.x, 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
                Velocity(available.x, 0f)
        }
    }
    val bannerInput = Modifier.nestedScroll(boundary).pointerInput(pager) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val gesture = BannerGesture()
            held = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.none { it.pressed }) break
                    val pointer = event.changes.firstOrNull { it.id == down.id && it.pressed } ?: continue
                    val delta = pointer.position - down.position
                    if (gesture.move(delta.x, delta.y, viewConfiguration.touchSlop)) pointer.consume()
                }
            } finally {
                held = false
            }
        }
    }
    if (appGlass) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val bannerHeight = (maxWidth / BANNER_ASPECT).coerceIn(132.dp, 200.dp)
            Box(Modifier.fillMaxWidth().height(bannerHeight).then(bannerInput)) {
                HorizontalPager(
                    state = pager,
                    key = { pages[it].key },
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    val page = pages[index]
                    val origin = rememberLaunchSource(page.key, AppSurfaceCorner, AppColors.SurfaceOpaque)
                    val modifier = Modifier.fillMaxSize().launchOrigin(origin).clickable(role = Role.Button) {
                        origin.launch {
                            when (page) {
                                is BannerPage.Featured -> onPost(page.post)
                                is BannerPage.Activity -> onActivity(page.activity)
                                is BannerPage.Managed -> onManaged(page.banner)
                            }
                        }
                    }
                    GlassBannerPage(page, modifier)
                }
                if (pages.size > 1) {
                    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)) {
                        pages.indices.forEach { index ->
                            val label = stringResource(R.string.community_choose_banner, index + 1)
                            Box(
                                Modifier.size(32.dp).semantics { contentDescription = label }
                                    .clickable(role = Role.Button) { scope.launch { pager.animateScrollToPage(index) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                val selected = index == pager.currentPage
                                Box(Modifier.width(if (selected) 14.dp else 5.dp).height(5.dp)
                                    .background(Color.White.copy(alpha = if (selected) 1f else .45f), CircleShape))
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        HorizontalPager(
            state = pager,
            key = { pages[it].key },
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().then(bannerInput).clipToBounds().layout { measurable, constraints ->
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
                            is BannerPage.Managed -> onManaged(page.banner)
                        }
                    }
                }
            when (page) {
                is BannerPage.Featured -> FeaturedBannerCard(page.post, modifier)
                is BannerPage.Activity -> ClubActivityBannerCard(
                    page.activity, modifier.padding(bottom = 12.dp), titleMinLines = 2,
                )
                is BannerPage.Managed -> ManagedBannerCard(page.banner, modifier.aspectRatio(BANNER_ASPECT))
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
private fun GlassBannerPage(page: BannerPage, modifier: Modifier) {
    when (page) {
        is BannerPage.Featured -> GlassFeaturedBanner(page.post, modifier)
        is BannerPage.Activity -> GlassActivityBanner(page.activity, modifier)
        is BannerPage.Managed -> ManagedBannerCard(page.banner, modifier)
    }
}

@Composable
private fun BoxScope.BannerArtwork() {
    val accent = AppColors.Accent
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
        listOf(accent, lerp(accent, Color.Black, .24f)),
    )))
    Icon(Icons.Rounded.Tag, null, Modifier.align(Alignment.CenterEnd).size(112.dp),
        tint = AppColors.OnAccent.copy(alpha = .16f))
}

@Composable
private fun ManagedBannerCard(banner: CommunityHomeBannerDto, modifier: Modifier) {
    Box(modifier) {
        BannerArtwork()
        banner.imageUrl?.takeIf(String::isNotBlank)?.let { image ->
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = .67f)),
            )))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 36.dp)) {
            Text(banner.title, color = AppColors.OnAccent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            banner.subtitle?.takeIf(String::isNotBlank)?.let {
                Text(it, color = AppColors.OnAccent, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GlassFeaturedBanner(post: PostDto, modifier: Modifier) {
    val media = remember(post.body) { parseCommunityPostMedia(post.body) }
    val title = remember(post.title, media.markdown) {
        post.title?.takeIf(String::isNotBlank) ?: markdownExcerpt(media.markdown).ifBlank { "精选帖" }
    }
    val topic = post.topics?.firstOrNull()?.topic?.name ?: when (post.category) {
        "ACTIVITY" -> "活动"
        "QUESTION" -> "问答"
        else -> post.category.toCategoryName()
    }
    val image = featuredBannerCover(media)
    Box(modifier) {
        if (image == null) {
            BannerArtwork()
        } else {
            Box(Modifier.matchParentSize().background(AppColors.Accent)) {
                AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize())
            }
            // 顶部轻压暗保证标题可读；底部 40% 渐暗给标签。
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Black.copy(alpha = .20f),
                0.55f to Color.Transparent,
            )))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0.60f to Color.Transparent,
                1f to Color.Black.copy(alpha = .35f),
            )))
        }
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 52.dp),
            verticalArrangement = Arrangement.Bottom) {
            Text("精选 · $topic", color = Color.White.copy(alpha = .92f), fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun GlassActivityBanner(activity: ClubActivityDto, modifier: Modifier) {
    val meta = listOfNotNull(activity.clubName, activityTimeLabel(activity.startAt, activity.endAt))
        .filter(String::isNotBlank).joinToString(" · ")
    Box(modifier) {
        BannerArtwork()
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 52.dp),
            verticalArrangement = Arrangement.Bottom) {
            Text(activityPhase(activity.startAt, activity.endAt, System.currentTimeMillis()).label,
                color = Color.White.copy(alpha = .92f), fontSize = 11.sp, maxLines = 1)
            Text(activity.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp))
            if (meta.isNotBlank()) Text(meta, color = Color.White.copy(alpha = .88f), fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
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
        Text(subtitle, color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
