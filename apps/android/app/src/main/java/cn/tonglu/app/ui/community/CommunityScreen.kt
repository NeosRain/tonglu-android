package cn.tonglu.app.ui.community

import android.util.Log
import android.widget.Toast
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.LinkedPackDto
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalMainNavigationBottomPadding
import cn.tonglu.app.ui.SquarePullRefresh
import cn.tonglu.app.ui.square.CategoryTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface CommunityDestination {
    data class Board(val id: String) : CommunityDestination
    data class Topic(val id: String) : CommunityDestination
    data object Directory : CommunityDestination
    data object Rules : CommunityDestination
    data object Apply : CommunityDestination
}

internal data class CommunityComposeTarget(
    val board: BoardDto? = null,
    val topic: TopicDto? = null,
    /** 只按名字预填、服务端还没有的话题（固定标签「发第一条」）；发布时走现有建话题接口。 */
    val topicName: String? = null,
)

internal fun feedComposeTarget(topicName: String?, topic: TopicDto?): CommunityComposeTarget =
    CommunityComposeTarget(topic = topic, topicName = topicName.takeIf { topic == null })

internal data class CommunityActions(
    val navigate: (CommunityDestination) -> Unit,
    val openPost: (PostDto) -> Unit,
    val reportPost: (PostDto) -> Unit,
    val openPack: (LinkedPackDto) -> Unit,
    val compose: (CommunityComposeTarget) -> Unit,
    val openClub: (String) -> Unit,
    val createClub: () -> Unit,
    val refreshFeeds: () -> Unit,
    val interactions: CommunityPostInteractions,
)

private val homeTabs = listOf("recommended" to "推荐", "following" to "关注", "latest" to "最新")
private val boardTabs = listOf("latest" to "最新", "featured" to "精华", "pinned" to "置顶")
private val boardTypes = mapOf("OFFICIAL" to "官方圈子", "USER" to "用户圈子", "CLUB" to "社团圈子")

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommunityHome(
    viewModel: AppViewModel, sessionId: String?, search: String, revision: Int, actions: CommunityActions,
    banner: (@Composable () -> Unit)?, bannerStatus: (@Composable () -> Unit)?, refreshBanner: () -> Unit,
    bottomBarInset: Dp,
    overlayHeader: (@Composable () -> Unit)? = null, topInset: Dp = 0.dp, followingRevision: Int = 0,
    fixedTabs: Boolean = false, recordTopicVisits: Boolean = true,
) {
    val api = viewModel.apiOrNull()
    val boards = key(revision) {
        rememberCommunityResource("圈子标签加载失败") {
            val catalog = mutableListOf<BoardDto>()
            var cursor: String? = null
            do {
                val page = api.communityBoards(cursor)
                catalog += page
                cursor = page.lastOrNull()?.id
            } while (page.size == DIRECTORY_PAGE_SIZE)
            catalog
        }
    }
    var selected by rememberSaveable { mutableStateOf("recommended") }
    val catalog = boards.value.orEmpty()
    val boardNames = remember(catalog) { catalog.associate { it.id to it.name } }
    // 固定话题标签始终显示，不再按圈子名找入口。
    val tabs = homeTabs + feedTopicNames.map { topicTab(it) to it }
    val sort = selected.takeIf { current -> tabs.any { it.first == current } } ?: "recommended"
    val feedTopicName = feedTopicNameOf(sort)
    // 解析到的话题按名字缓存在本次社区会话里；没解析到的不缓存，发完第一条后能重新解析出来。
    val topicCache = remember(sessionId) { mutableStateMapOf<String, TopicDto>() }
    if (recordTopicVisits) RecordTopicVisit(feedTopicName?.let(topicCache::get))
    val compose = { actions.compose(feedComposeTarget(feedTopicName, feedTopicName?.let(topicCache::get))) }
    val controls: @Composable () -> Unit = {
        val headerInk = AppColors.OnHeader.takeIf { fixedTabs }
        Row(Modifier.fillMaxWidth().background(if (fixedTabs) AppColors.Header else AppColors.CanvasOpaque),
            verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                tabs.forEach { (value, label) ->
                    CategoryTab(label, value == sort, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), headerInk) {
                        selected = value
                    }
                }
            }
            IconButton(onClick = { actions.navigate(CommunityDestination.Directory) }) {
                Icon(Icons.Rounded.Menu, "圈子目录", tint = headerInk ?: AppColors.TextPrimary)
            }
        }
    }
    val emptyAction: (@Composable () -> Unit)? = if (feedTopicName == null) null else {
        { TextButton(onClick = compose) { Text("发第一条") } }
    }
    val gridState = key(sort) { rememberLazyGridState() }
    val bottom = PaddingValues(bottom = maxOf(LocalMainNavigationBottomPadding.current, bottomBarInset + CommunityPostFabClearance))
    val feedContent: @Composable (Dp) -> Unit = { headerHeight ->
        val feedHeader: LazyGridScope.() -> Unit = {
            communityFullRow("banner") { banner?.invoke() }
            if (!fixedTabs) stickyHeader(key = "feed-tabs") {
                val pinnedPosition = if (headerHeight == 0.dp) Modifier else Modifier.offset {
                    val top = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "feed-tabs" }?.offset?.y ?: 0
                    IntOffset(0, (-top).coerceIn(0, headerHeight.roundToPx()))
                }
                Box(pinnedPosition) { controls() }
            }
            if (bannerStatus != null) communityFullRow("banner-status", bannerStatus)
        }
        if (sessionId == null && sort == "following") {
            CommunityGrid(bottom, headerHeight, gridState) {
                feedHeader()
                communityFullRow {
                    TextButton(onClick = viewModel::openLogin) { Text("登录后查看关注的帖子") }
                }
            }
        } else {
            val feed = key(sort, sessionId, revision, followingRevision.takeIf { sort == "following" }) {
                rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "社区帖子加载失败") { cursor, page ->
                    when {
                        feedTopicName != null -> {
                            val topic = topicCache[feedTopicName]
                                ?: resolveTopicForTab(api, feedTopicName)?.also { topicCache[feedTopicName] = it }
                            if (topic == null) emptyList() else api.communityTopicPosts(topic.id, cursor)
                        }
                        sort == "following" -> viewModel.communityAuthorized(checkNotNull(sessionId)) { communityFollowing(it, cursor) }
                        sort == "recommended" -> if (page <= 500) api.communityFeed(sort, null, page) else emptyList()
                        else -> api.communityFeed(sort, cursor, null)
                    }
                }
            }
            SquarePullRefresh(onRefresh = { refreshBanner(); feed.load(reset = true) }, topInset = headerHeight) {
                CommunityPostGrid(
                    feed, actions, search,
                    bottom = bottom,
                    feedHeaderHeight = headerHeight,
                    gridState = gridState,
                    empty = when {
                        feedTopicName != null -> "还没有 #$feedTopicName 的帖子"
                        sort == "following" -> "关注作者、圈子或话题后，可在这里浏览更新"
                        else -> "暂时没有帖子"
                    },
                    emptyAction = emptyAction,
                    source = null,
                    boardNames = boardNames,
                    footer = {
                        boards.error?.let { CommunityStatus(error = it) { boards.attempt++ } }
                    },
                    header = feedHeader,
                )
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (fixedTabs) controls()
        Box(Modifier.weight(1f).fillMaxWidth().then(if (fixedTabs) Modifier.clipToBounds() else Modifier)) {
            if (overlayHeader != null) CommunityFeedLayout(topInset, overlayHeader, feedContent) else feedContent(0.dp)
            CommunityPostFab(gridState, bottomBarInset, Modifier.align(Alignment.BottomEnd), compose)
        }
    }
}

@Composable
internal fun CommunityPage(
    destination: CommunityDestination, viewModel: AppViewModel, sessionId: String?, userId: String?,
    revision: Int, actions: CommunityActions, onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().then(if (destination == CommunityDestination.Rules) Modifier else Modifier.safeDrawingPadding())) {
        when (destination) {
            is CommunityDestination.Board -> key(sessionId) { BoardPage(destination.id, viewModel, sessionId, userId, revision, actions, onBack) }
            is CommunityDestination.Topic -> TopicPage(destination.id, viewModel, sessionId, revision, actions, onBack)
            CommunityDestination.Directory -> DirectoryPage(viewModel, sessionId, revision, actions, onBack)
            CommunityDestination.Rules -> CommunityRulesPage(viewModel, sessionId, onBack)
            CommunityDestination.Apply -> ApplyBoardPage(viewModel, sessionId, onBack)
        }
    }
}

@Composable
private fun DirectoryPage(viewModel: AppViewModel, sessionId: String?, revision: Int, actions: CommunityActions, onBack: () -> Unit) {
    CommunityPageHeader("圈子目录", onBack) {
        TextButton(onClick = {
            if (sessionId == null) viewModel.openLogin() else actions.navigate(CommunityDestination.Apply)
        }) { Text(if (sessionId == null) "登录后申请建圈" else "申请建圈") }
    }
    val boards = key(revision) {
        rememberCommunityList(DIRECTORY_PAGE_SIZE, BoardDto::id, "圈子目录加载失败") { cursor, _ ->
            viewModel.apiOrNull().communityBoards(cursor)
        }
    }
    CommunityGrid {
        if (sessionId != null) communityFullRow {
            TextButton(onClick = actions.createClub) { Text("创建社团") }
        }
        items(boards.items, key = BoardDto::id) { board ->
            val origin = rememberLaunchSource(board.id, 14.dp)
            Surface(
                onClick = { origin.launch { actions.navigate(CommunityDestination.Board(board.id)) } },
                modifier = Modifier.launchOrigin(origin),
                color = AppColors.Surface, shape = RoundedCornerShape(14.dp),
            ) {
                CommunityDescription(
                    board.name,
                    listOfNotNull(boardTypes[board.type], board.description.takeIf { it.isNotBlank() }).joinToString("\n"),
                )
            }
        }
        communityFullRow {
            CommunityListStatus(boards, "暂无开放的圈子")
            CommunityRulesLink { actions.navigate(CommunityDestination.Rules) }
        }
    }
}

@Composable
private fun BoardPage(
    id: String, viewModel: AppViewModel, sessionId: String?, userId: String?, revision: Int,
    actions: CommunityActions, onBack: () -> Unit,
) {
    val source = rememberCommunityResource("圈子加载失败") {
        if (sessionId == null) viewModel.apiOrNull().communityBoard(id)
        else viewModel.communityAuthorized(sessionId) { communityBoard(id, it) }
    }
    val board = source.value
    CommunityPageHeader(board?.name ?: "圈子", onBack) {
        if (board != null && sessionId != null) FollowButton(viewModel, sessionId, "boards", board.id, actions.refreshFeeds)
    }
    if (board == null) {
        CommunityStatus(busy = source.error == null, error = source.error) { source.attempt++ }
        return
    }
    var sort by rememberSaveable { mutableStateOf("latest") }
    if (sessionId == null) {
        BoardGuestPrompt(board, viewModel::openLogin)
        return
    }
    CommunityTabs(boardTabs, sort) { sort = it }
    val moderation = rememberBoardModeration(viewModel, sessionId, board, { source.attempt++ }, actions.refreshFeeds)
    val feed = key(sort, revision) {
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "圈子帖子加载失败") { cursor, _ ->
            viewModel.communityAuthorized(sessionId) { communityBoardPosts(it, id, sort, cursor) }
        }
    }
    CommunityPostGrid(feed, actions, empty = "这个分类暂时没有帖子", source = board.name,
        onManage = if (moderation.canManage) ({ post -> moderation.managePost(post, userId) }) else null) {
        communityFullRow {
            Column {
                if (board.description.isNotBlank()) {
                    Text(board.description, color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    if (board.clubId != null) TextButton(onClick = { actions.openClub(board.clubId) }) { Text("进入社团") }
                    else if (board.type != "CLUB") {
                        TextButton(onClick = { actions.compose(CommunityComposeTarget(board = board)) }) { Text("在圈子发帖") }
                    }
                    if (moderation.canManage) TextButton(onClick = moderation::openTrash) { Text("回收站") }
                    if (moderation.canReview) TextButton(onClick = moderation::openReports) { Text("处理举报") }
                }
                moderation.error?.let { CommunityStatus(error = it, onNext = moderation::retryAccess) }
                source.error?.let { CommunityStatus(error = it) { source.attempt++ } }
            }
        }
    }
    BoardModerationDialogs(moderation)
}

@Composable
private fun BoardGuestPrompt(board: BoardDto, onLogin: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (board.description.isNotBlank()) {
            Text(board.description, color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp)
        }
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = AppColors.SurfaceOpaque,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("登录后查看圈子帖子", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                val isClub = board.clubId != null
                Text(
                    if (isClub) "登录后可进入社团，查看频道和活动。" else "登录后可查看圈子讨论、关注圈子并参与交流。",
                    color = AppColors.TextSecondary, fontSize = 14.sp, lineHeight = 21.sp,
                )
                Button(
                    onClick = onLogin,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
                ) { Text(if (isClub) "登录后进入社团" else "登录") }
            }
        }
    }
}

@Composable
private fun TopicPage(
    id: String, viewModel: AppViewModel, sessionId: String?, revision: Int, actions: CommunityActions, onBack: () -> Unit,
) {
    val source = rememberCommunityResource("话题加载失败") { viewModel.apiOrNull().communityTopic(id) }
    val topic = source.value
    CommunityPageHeader(topic?.let { "#" + it.name } ?: "话题", onBack) {
        if (topic != null && sessionId != null) FollowButton(viewModel, sessionId, "topics", topic.id, actions.refreshFeeds)
    }
    if (topic == null) {
        CommunityStatus(busy = source.error == null, error = source.error) { source.attempt++ }
        return
    }
    RecordTopicVisit(topic)
    val feed = key(revision) {
        rememberCommunityList(POST_PAGE_SIZE, PostDto::id, "话题帖子加载失败") { cursor, _ ->
            viewModel.apiOrNull().communityTopicPosts(id, cursor)
        }
    }
    CommunityPostGrid(feed, actions, empty = "这个话题暂时没有帖子") {
        communityFullRow {
            Column {
                topic.description?.takeIf(String::isNotBlank)?.let {
                    Text(it, color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
                }
                TextButton(onClick = {
                    if (sessionId == null) viewModel.openLogin() else actions.compose(CommunityComposeTarget(topic = topic))
                }) { Text("参与话题") }
            }
        }
    }
}

@Composable
private fun RecordTopicVisit(topic: TopicDto?) {
    val context = LocalContext.current
    LaunchedEffect(topic?.id) {
        if (topic == null) return@LaunchedEffect
        val visit = TopicVisit(topic.id, topic.name, System.currentTimeMillis())
        communityResult { withContext(Dispatchers.IO) { topicHistoryStore(context).record(visit) } }
            .onFailure {
                Log.w("TopicHistory", "本机话题浏览记录写入失败（${it.javaClass.simpleName}）")
                Toast.makeText(context, R.string.topic_history_save_failed, Toast.LENGTH_SHORT).show()
            }
    }
}

@Composable
private fun FollowButton(viewModel: AppViewModel, sessionId: String, resource: String, id: String, onChanged: () -> Unit) {
    CommunityFollowButton(
        load = { viewModel.communityAuthorized(sessionId) { communityFollowState(it, resource, id) } },
        setFollowing = { following ->
            viewModel.communityAuthorized(sessionId) {
                if (following) followCommunity(it, resource, id) else unfollowCommunity(it, resource, id)
            }
        },
        onChanged = onChanged,
    )
}

@Composable
internal fun CommunityFollowButton(
    load: suspend () -> CommunityFollowDto,
    setFollowing: suspend (Boolean) -> CommunityFollowDto,
    onChanged: () -> Unit,
    compact: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val follow = rememberCommunityResource("关注状态加载失败", load)
    var busy by remember { mutableStateOf(false) }
    val current = follow.value
    val label = follow.error?.let { if (compact) "重试关注" else "$it · 重试" } ?: when {
        busy || current == null -> "加载中…"
        current.following -> "已关注"
        else -> "关注"
    }
    val toggle: () -> Unit = {
        if (follow.error != null) {
            follow.attempt++
        } else if (current != null) scope.launch {
            busy = true
            communityResult { setFollowing(!current.following) }
                .onSuccess { follow.value = it; onChanged() }
                .onFailure { follow.error = communityErrorMessage(it, "关注操作失败") }
            busy = false
        }
    }
    if (compact) {
        // 详情顶栏的「关注」：描边按钮；已关注后收成灰色，不再抢主色。
        val following = current?.following == true
        OutlinedButton(
            enabled = !busy && (current != null || follow.error != null),
            onClick = toggle,
            shape = RoundedCornerShape(50),
            border = BorderStroke(
                1.dp,
                if (following) AppColors.Divider else AppColors.Accent,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = when {
                    follow.error != null -> AppColors.Danger
                    following -> AppColors.TextMuted
                    else -> AppColors.AccentInk
                },
                disabledContentColor = AppColors.TextMuted,
                containerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
        ) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        return
    }
    TextButton(
        enabled = !busy && (current != null || follow.error != null),
        onClick = toggle,
    ) {
        Text(label, maxLines = Int.MAX_VALUE)
    }
}

@Composable
private fun CommunityPostGrid(
    feed: CommunityList<PostDto>, actions: CommunityActions,
    search: String = "", bottom: PaddingValues = PaddingValues(bottom = 16.dp),
    feedHeaderHeight: Dp = 0.dp,
    empty: String, source: String? = null, onManage: ((PostDto) -> Unit)? = null,
    boardNames: Map<String, String> = emptyMap(),
    emptyAction: (@Composable () -> Unit)? = null,
    footer: @Composable () -> Unit = {},
    gridState: LazyGridState = rememberLazyGridState(),
    header: LazyGridScope.() -> Unit = {},
) {
    val posts = feed.items.filter { post ->
        post.id !in actions.interactions.hidden && (search.isBlank() || post.title.orEmpty().contains(search, true) ||
            post.body.contains(search, true) || post.author?.displayName.orEmpty().contains(search, true))
    }
    CommunityGrid(bottom, feedHeaderHeight, gridState) {
        header()
        if (search.isNotBlank()) communityFullRow {
            Text("正在筛选已加载的帖子", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
        }
        items(posts, key = PostDto::id) { post ->
            Column {
                CommunityPostCard(post, source ?: post.boardId?.let(boardNames::get), actions)
                if (onManage != null) {
                    TextButton(onClick = { onManage(post) }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                        Text("管理帖子")
                    }
                }
            }
        }
        communityFullRow {
            if (search.isNotBlank() && posts.isEmpty() && feed.items.isNotEmpty()) {
                CommunityStatus(empty = "已加载的帖子中没有匹配内容")
            }
            if (emptyAction != null && feed.items.isEmpty() && !feed.busy && feed.error == null) {
                // 固定话题标签的空状态：文案 +「发第一条」入口。
                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(empty, color = AppColors.TextSecondary, fontSize = 14.sp)
                    emptyAction()
                }
            } else {
                CommunityListStatus(feed, empty)
            }
            if (search.isBlank() && posts.isEmpty() && feed.items.isNotEmpty() && !feed.busy) {
                CommunityStatus(empty = "暂无可显示的帖子")
            }
            footer()
        }
    }
}

@Composable
internal fun CommunityPageHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = AppColors.TextPrimary) }
        Text(title, modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
        actions()
    }
    HorizontalDivider(color = AppColors.Divider)
}

@Composable
private fun ApplyBoardPage(viewModel: AppViewModel, sessionId: String?, onBack: () -> Unit) {
    CommunityPageHeader("申请创建圈子", onBack)
    if (sessionId == null) {
        TextButton(onClick = viewModel::openLogin) { Text("登录后申请建圈") }
        return
    }
    val level = rememberCommunityResource("无法读取信任等级") {
        viewModel.communityAuthorized(sessionId) { communityLevel(it) }
    }
    val current = level.value
    if (current == null) {
        CommunityStatus(busy = level.error == null, error = level.error) { level.attempt++ }
        return
    }
    if (current.muted || current.trustLevel < 2) {
        val restriction = if (current.muted) "全站禁言期间无法申请建圈" else "当前信任等级为 TL" + current.trustLevel + "，达到 TL2 后可申请建圈"
        CommunityStatus(empty = restriction)
        return
    }
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val submittedName = submitted
        if (submittedName != null) {
            CommunityDescription("申请已提交", "「$submittedName」正在等待管理员审核。")
        } else {
            CommunityField(name, { name = it }, "圈子名称（必填，最多 60 字）", 60, !busy)
            CommunityField(description, { description = it }, "圈子简介（必填，最多 500 字）", 500, !busy, lines = 3)
            error?.let { Text(it, color = AppColors.Danger) }
            TextButton(enabled = !busy && name.isNotBlank() && description.isNotBlank(), onClick = {
                busy = true
                error = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) { applyCommunityBoard(it, ApplyBoardRequest(name.trim(), description.trim())) }
                    }.onSuccess { submitted = it.name }.onFailure { error = communityErrorMessage(it, "建圈申请提交失败") }
                    busy = false
                }
            }) { Text(if (busy) "提交中…" else "提交申请") }
        }
    }
}
