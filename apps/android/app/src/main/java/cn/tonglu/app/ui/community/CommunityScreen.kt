package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.glass.GlassTopBar
import android.util.Log
import android.widget.Toast

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.LinkedPackDto
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.PostDto
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface CommunityDestination {
    data class Board(val id: String) : CommunityDestination
    data class Topic(val id: String) : CommunityDestination
    data class QuickChat(val schoolId: String) : CommunityDestination
    data class Hot(val range: CommunityScope, val boardNames: Map<String, String>, val search: String) : CommunityDestination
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
    val userId: String? = null,
    val deletePost: (PostDto) -> Unit = {},
) {
    fun isMine(authorId: String?) = !userId.isNullOrBlank() && userId == authorId
}

@Composable
internal fun CommunityPage(
    destination: CommunityDestination, viewModel: AppViewModel, session: LocalSession?,
    revision: Int, actions: CommunityActions, onBack: () -> Unit, visible: Boolean,
) {
    val sessionId = session?.sessionId
    Column(Modifier.fillMaxSize().then(if (destination == CommunityDestination.Rules) Modifier else Modifier.safeDrawingPadding())) {
        when (destination) {
            is CommunityDestination.Board -> key(destination.id, sessionId) {
                BoardHome(destination.id, viewModel, sessionId, session?.userId, revision, actions, onBack)
            }
            is CommunityDestination.QuickChat -> {
                val schools = LocalSchoolNavigation.current
                if (session != null && schools?.school?.id == destination.schoolId && schools.postRestriction == null) {
                    QuickChatPage(session, destination.schoolId, visible, onBack, viewModel::loadQuickChat) { body ->
                        viewModel.communityAuthorized(session.sessionId) {
                            publishQuickChat(it, QuickChatRequest(destination.schoolId, body))
                        }
                    }
                } else {
                    CommunityPageHeader("# 校园快聊", onBack)
                    CommunityStatus(empty = "学校已变更，请刷新社区")
                }
            }
            is CommunityDestination.Topic -> TopicPage(destination.id, viewModel, sessionId, revision, actions, onBack)
            is CommunityDestination.Hot -> CommunityHotPage(destination, viewModel, revision, actions, onBack)
            CommunityDestination.Rules -> CommunityRulesPage(viewModel, sessionId, onBack)
            CommunityDestination.Apply -> ApplyBoardPage(viewModel, sessionId, onBack)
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
            actions.interactions.comments.refreshed(viewModel.apiOrNull().communityTopicPosts(id, cursor))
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
internal fun RecordTopicVisit(topic: TopicDto?) {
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
        followedLabel = "已订阅",
        followLabel = "订阅",
    )
}

@Composable
internal fun CommunityFollowButton(
    load: suspend () -> CommunityFollowDto,
    setFollowing: suspend (Boolean) -> CommunityFollowDto,
    onChanged: () -> Unit,
    compact: Boolean = false,
    followedLabel: String = "已关注",
    followLabel: String = "关注",
) {
    val scope = rememberCoroutineScope()
    val follow = rememberCommunityResource("加载失败", request = load)
    var busy by remember { mutableStateOf(false) }
    val current = follow.value
    val label = if (follow.error != null) "重试" else when {
        busy || current == null -> "加载中…"
        current.following -> followedLabel
        else -> followLabel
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
        val following = current?.following == true
        Button(
            enabled = !busy && (current != null || follow.error != null),
            onClick = toggle,
            shape = AppSurfaceCapsule,
            colors = communityFollowButtonColors(following, error = follow.error != null),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.height(28.dp),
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
internal fun communityFollowButtonColors(followed: Boolean, error: Boolean = false): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = if (followed || error) AppColors.ChipIdle else AppColors.Accent,
        contentColor = when {
            error -> AppColors.Danger
            followed -> AppColors.TextSecondary
            else -> AppColors.OnAccent
        },
        disabledContainerColor = AppColors.ChipIdle,
        disabledContentColor = AppColors.TextMuted,
    )

@Composable
internal fun CommunityPostGrid(
    feed: CommunityList<PostDto>, actions: CommunityActions,
    search: String = "", bottom: PaddingValues = PaddingValues(bottom = 16.dp),
    feedHeaderHeight: Dp = 0.dp,
    empty: String, source: String? = null, onManage: ((PostDto) -> Unit)? = null,
    boardNames: Map<String, String> = emptyMap(),
    emptyAction: (@Composable () -> Unit)? = null,
    columns: Int? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    appGlass: Boolean = false,
    modifier: Modifier = Modifier,
    header: LazyGridScope.() -> Unit = {},
) {
    val posts = visibleCommunityPosts(feed.items, actions, search)
    CommunityGrid(bottom, feedHeaderHeight, gridState, fixedColumns = columns, modifier = modifier,
        sidePadding = CommunityPostCardGap, itemSpacing = CommunityPostCardGap) {
        header()
        if (search.isNotBlank()) communityFullRow {
            Text("仅在当前列表中查找，没找到可滑到底加载更多", color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp))
        }
        items(posts, key = PostDto::id) { post ->
            Column {
                CommunityPostCard(post, source ?: post.boardId?.let(boardNames::get), actions, appGlass)
                if (onManage != null) {
                    TextButton(onClick = { onManage(post) }, modifier = Modifier.align(Alignment.End).padding(end = 8.dp)) {
                        Text("管理帖子")
                    }
                }
            }
        }
        communityFullRow { CommunityFeedStatus(feed, posts, search, empty, emptyAction) }
    }
}

internal fun visibleCommunityPosts(posts: List<PostDto>, actions: CommunityActions, search: String): List<PostDto> =
    posts.filter { post ->
        post.id !in actions.interactions.hidden && (search.isBlank() || post.title.orEmpty().contains(search, true) ||
            post.body.contains(search, true) || post.author?.displayName.orEmpty().contains(search, true))
    }

@Composable
internal fun CommunityFeedStatus(
    feed: CommunityList<PostDto>, posts: List<PostDto>, search: String, empty: String,
    emptyAction: (@Composable () -> Unit)? = null,
) {
    if (posts.isEmpty() && feed.items.isNotEmpty() && !feed.busy) {
        CommunityStatus(empty = if (search.isBlank()) "这一页帖子都被隐藏了，下拉刷新或加载更多看看" else "当前列表没搜到，换个词或加载更多试试")
    }
    if (emptyAction != null && feed.items.isEmpty() && !feed.busy && feed.error == null && !feed.hasMore) {
        CommunityStatus(empty = empty)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { emptyAction() }
    } else {
        CommunityListStatus(feed, empty)
    }
}

@Composable
internal fun CommunityPageHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    GlassTopBar(
        Modifier.padding(end = 12.dp),
        navigation = { BackButton(onClick = onBack) },
        actions = actions,
    ) {
        Text(title, modifier = Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
    }
    HorizontalDivider(color = AppColors.Divider)
}

@Composable
private fun ApplyBoardPage(viewModel: AppViewModel, sessionId: String?, onBack: () -> Unit) {
    CommunityPageHeader("申请创建圈子", onBack)
    if (sessionId == null) {
        TextButton(onClick = viewModel::openLogin) { Text("去登录") }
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
        val restriction = if (current.muted) "全站禁言期间无法申请建圈" else "你现在是 TL" + current.trustLevel + "，升到 TL2 就能申请建圈，去「社区准则」看看怎么升级吧"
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
                    }.onSuccess { submitted = it.name }.onFailure { error = communityErrorMessage(it, "申请没交上去，再点一次提交试试") }
                    busy = false
                }
            }) { Text(if (busy) "提交中…" else "提交申请") }
        }
    }
}
