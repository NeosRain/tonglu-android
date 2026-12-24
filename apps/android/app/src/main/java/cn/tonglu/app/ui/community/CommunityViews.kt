package cn.tonglu.app.ui.community

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.filledSearchFieldColors
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.TopEdgeContentLayout
import cn.tonglu.app.ui.glass.mainHeaderFullWidth
import cn.tonglu.app.ui.glass.topBarScrollPx
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.square.CategoryTab
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val POST_PAGE_SIZE = 20
internal const val DIRECTORY_PAGE_SIZE = 50

internal class CommunityList<T>(
    private val pageSize: Int,
    private val id: (T) -> String,
    private val failureMessage: String,
    private val include: (T) -> Boolean = { true },
    /** 单页接口（如今日热榜）可以覆盖「还有下一页」的判断。 */
    private val moreAvailable: (List<T>) -> Boolean = { it.size == pageSize },
    private val request: suspend (cursor: String?, page: Int) -> List<T>,
) {
    var items by mutableStateOf(emptyList<T>())
        private set
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasMore by mutableStateOf(false)
        private set
    private val requests = Mutex()
    private var page = 0
    private var cursor: String? = null
    private var retryReset = false

    suspend fun load(reset: Boolean = false) {
        // 下拉刷新排在正在加载的一页之后，普通加载保持单飞。
        if (reset) requests.lock() else if (!requests.tryLock()) return
        busy = true
        error = null
        val replacing = reset || retryReset
        try {
            val next = request(if (replacing) null else cursor, if (replacing) 0 else page)
            // 筛选只影响展示，分页继续按服务端原始响应推进。
            items = ((if (replacing) emptyList() else items) + next.filter(include)).distinctBy(id)
            hasMore = moreAvailable(next)
            cursor = next.lastOrNull()?.let(id)
            page = if (replacing) 1 else page + 1
            retryReset = false
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            retryReset = replacing
            error = communityErrorMessage(failure, failureMessage)
        } finally {
            busy = false
            requests.unlock()
        }
    }
}

@Composable
internal fun <T> rememberCommunityList(
    pageSize: Int,
    id: (T) -> String,
    failureMessage: String,
    include: (T) -> Boolean = { true },
    moreAvailable: (List<T>) -> Boolean = { it.size == pageSize },
    request: suspend (String?, Int) -> List<T>,
): CommunityList<T> {
    val latestRequest by rememberUpdatedState(request)
    val latestInclude by rememberUpdatedState(include)
    val latestMoreAvailable by rememberUpdatedState(moreAvailable)
    val list = remember {
        CommunityList(pageSize, id, failureMessage, { latestInclude(it) }, { latestMoreAvailable(it) }) { cursor, page ->
            latestRequest(cursor, page)
        }
    }
    LaunchedEffect(list) { list.load() }
    return list
}

internal open class CommunityResource<T> {
    var value by mutableStateOf<T?>(null)
    var error by mutableStateOf<String?>(null)
    var attempt by mutableIntStateOf(0)
}

internal class LoadableCommunityResource<T>(
    private val failureMessage: () -> String,
    private val request: suspend () -> T,
) : CommunityResource<T>() {
    private val requests = Mutex()

    suspend fun load() {
        requests.withLock {
            error = null
            communityResult { request() }
                .onSuccess { value = it }
                .onFailure { error = communityErrorMessage(it, failureMessage()) }
        }
    }
}

@Composable
internal fun <T> rememberCommunityResource(
    failureMessage: String, refreshRevision: Int = 0, request: suspend () -> T,
): LoadableCommunityResource<T> {
    val latestRequest by rememberUpdatedState(request)
    val latestMessage by rememberUpdatedState(failureMessage)
    val result = remember { LoadableCommunityResource({ latestMessage }) { latestRequest() } }
    LaunchedEffect(result.attempt, refreshRevision) { result.load() }
    return result
}

@Composable
internal fun CommunityStatus(
    busy: Boolean = false,
    error: String? = null,
    empty: String? = null,
    more: Boolean = false,
    onNext: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when {
            busy -> CircularProgressIndicator(color = AppColors.Accent, modifier = Modifier.size(24.dp))
            error != null -> {
                Text(error, color = AppColors.Danger, fontSize = 14.sp)
                TextButton(onClick = onNext) { Text("重试") }
            }
            more -> TextButton(onClick = onNext) { Text("加载更多") }
            empty != null -> Text(empty, color = AppColors.TextSecondary, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun <T> CommunityListStatus(list: CommunityList<T>, empty: String) {
    val scope = rememberCoroutineScope()
    CommunityStatus(list.busy, list.error, empty.takeIf { list.items.isEmpty() }, list.hasMore) {
        scope.launch { list.load() }
    }
}

@Composable
internal fun CommunityGrid(
    bottom: PaddingValues = PaddingValues(bottom = 16.dp),
    feedHeaderHeight: Dp = 0.dp,
    gridState: LazyGridState = rememberLazyGridState(),
    fixedColumns: Int? = null,
    modifier: Modifier = Modifier,
    sidePadding: Dp = CommunityPostCardGap,
    itemSpacing: Dp = 8.dp,
    content: LazyGridScope.() -> Unit,
) {
    val window = LocalConfiguration.current
    val wide = window.screenWidthDp >= 600 && window.screenHeightDp >= 480
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = fixedColumns ?: if (wide && maxWidth >= 520.dp) 2 else 1
        if (feedHeaderHeight > 0.dp) BindMainTopBarScroll { gridState.topBarScrollPx() }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = sidePadding, end = sidePadding, top = feedHeaderHeight + itemSpacing,
                bottom = bottom.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
            horizontalArrangement = Arrangement.spacedBy(itemSpacing),
            content = content,
        )
    }
}

// 给最后一条内容留出按钮、外边距和与正文之间的间隙。
private val CommunityPostFabMargin = 16.dp
internal val CommunityPostFabClearance = 56.dp + CommunityPostFabMargin * 2

internal fun communityPostFabExpanded(canScrollBackward: Boolean, lastScrolledForward: Boolean): Boolean =
    !canScrollBackward || !lastScrolledForward

@Composable
internal fun CommunityPostFab(
    scrollState: ScrollableState,
    bottomBarInset: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val expanded by remember(scrollState) {
        derivedStateOf { communityPostFabExpanded(scrollState.canScrollBackward, scrollState.lastScrolledForward) }
    }
    val origin = rememberLaunchSource("community-post", 16.dp, AppColors.Accent)
    ExtendedFloatingActionButton(
        onClick = { origin.launch(onClick) },
        modifier = modifier.padding(end = CommunityPostFabMargin, bottom = bottomBarInset + CommunityPostFabMargin)
            .launchOrigin(origin),
        expanded = expanded,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = if (expanded) null else "发帖") },
        text = { Text("发帖") },
        shape = if (expanded) RoundedCornerShape(16.dp) else CircleShape,
        containerColor = AppColors.Accent,
        contentColor = AppColors.OnAccent,
    )
}

/** 固定控件留在原处，信息流的顶部留白随列表一起滚走。 */
@Composable
internal fun CommunityFeedLayout(
    topInset: Dp,
    header: @Composable () -> Unit,
    content: @Composable (Dp) -> Unit,
    headerModifier: Modifier = Modifier.background(AppColors.CanvasOpaque),
    underlap: Boolean = true,
) {
    TopEdgeContentLayout(underlap, header = {
        Column(Modifier.mainHeaderFullWidth().fillMaxWidth().then(headerModifier).padding(top = topInset),
            horizontalAlignment = Alignment.CenterHorizontally) {
            header()
        }
    }, content = content)
}

internal fun LazyGridScope.communityFullRow(key: String? = null, content: @Composable () -> Unit) {
    // 一行里可能放多块（入口、话题、状态），用 Column 纵向排，避免叠在一起。
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.fillMaxWidth()) { content() } }
}

@Composable
internal fun <T> CommunityTabs(items: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        items.forEach { (value, label) ->
            CategoryTab(label, value == selected, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) { onSelect(value) }
        }
    }
    HorizontalDivider(color = AppColors.Divider)
}

@Composable
internal fun CommunityField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    limit: Int,
    enabled: Boolean = true,
    lines: Int = 1,
    appGlass: Boolean = false,
) {
    Text(label, color = AppColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
    val shape = RoundedCornerShape(14.dp)
    val colors = if (appGlass) filledSearchFieldColors() else TextFieldDefaults.colors(
        focusedContainerColor = AppColors.SurfaceOpaque, unfocusedContainerColor = AppColors.SurfaceOpaque,
        disabledContainerColor = AppColors.SurfaceOpaque, focusedIndicatorColor = AppColors.SurfaceOpaque,
        unfocusedIndicatorColor = AppColors.SurfaceOpaque, disabledIndicatorColor = AppColors.SurfaceOpaque,
    )
    TextField(
        value, { onChange(it.take(limit)) }, enabled = enabled, singleLine = lines == 1, minLines = lines,
        modifier = Modifier.fillMaxWidth(),
        shape = shape, colors = colors,
    )
}

@Composable
internal fun CommunityDescription(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (body.isNotBlank()) Text(body, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
    }
}
