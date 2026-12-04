package cn.tonglu.app.ui

import cn.tonglu.app.ui.profile.publicProfileLink

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.Backdrop
import cn.tonglu.app.ui.glass.GlassBottomActionPanel
import cn.tonglu.app.ui.glass.GlassPanelStyle
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.compose.foundation.lazy.rememberLazyListState
import cn.tonglu.app.ui.glass.topBarScrollPx
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.offset
import androidx.compose.foundation.interaction.MutableInteractionSource
import cn.tonglu.app.ui.glass.ComposerMotionState
import cn.tonglu.app.ui.glass.LocalPopupScrimUnderlay
import cn.tonglu.app.ui.glass.PopupScrim
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.glass.blurScrimUnderlay
import cn.tonglu.app.ui.glass.blurredScrim
import cn.tonglu.app.ui.glass.rememberComposerMotion
import androidx.compose.ui.graphics.graphicsLayer
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.LinkedPackDto
import cn.tonglu.app.data.PostCommentDto
import cn.tonglu.app.data.StaffAction
import cn.tonglu.app.data.StaffCommentResultDto
import cn.tonglu.app.data.StaffOperation
import cn.tonglu.app.data.StaffTarget
import cn.tonglu.app.data.StaffTargetKind
import cn.tonglu.app.data.canMuteCommunity
import cn.tonglu.app.data.canReviewCommunity
import cn.tonglu.app.ui.profile.StaffReasonDialog
import cn.tonglu.app.data.PostDetailDto
import cn.tonglu.app.data.community.CommunityRead
import cn.tonglu.app.ui.community.CommunityMenuAction
import cn.tonglu.app.ui.community.CommunityPostLabels
import cn.tonglu.app.ui.community.CommunityPostMenu
import cn.tonglu.app.ui.community.PostInteractionCount
import cn.tonglu.app.ui.community.parseCommunityPostMedia
import cn.tonglu.app.ui.community.parsePostMedia
import cn.tonglu.app.ui.community.shareCommunityPost
import cn.tonglu.app.ui.community.TrackCommunityRead
import cn.tonglu.app.ui.square.PostMediaGrid
import cn.tonglu.app.ui.square.toCategoryName
import kotlinx.coroutines.launch

/**
 * 帖子详情：主楼 + 楼层 + 楼中楼。
 *
 * 这一页就是「类似贴吧」的那部分 —— 主楼是博主自己写的内容（学习笔记发布过来时是 Markdown），
 * 下面按楼层排开，每一层可以再回复（楼中楼）。
 * 只有两层：楼中楼不再往下缩进，回「楼中楼」也会挂回根层。
 */
@Composable
internal fun PostDetailScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onReport: () -> Unit,
    onMore: () -> Unit,
    onOrder: (String) -> Unit,
        onCommentAction: (PostCommentDto, String) -> Unit,
        onReply: (body: String, parentId: String?, done: (String?) -> Unit) -> Unit,
        /** 编辑自己的帖子（title 传空串 = 不改标题） */
        onEditPost: (title: String, body: String, done: (Boolean) -> Unit) -> Unit = { _, _, done -> done(false) },
        /** 编辑自己的回复 */
        onEditComment: (commentId: String, body: String, done: (Boolean) -> Unit) -> Unit = { _, _, done -> done(false) },
        /** 帖子点赞/收藏（2026-10-13 全链路；未登录时 UI 已禁用） */
        onToggleLike: () -> Unit = {},
        onToggleFavorite: () -> Unit = {},
        /** 点开帖子贴附的资料包（47 §3 P4）。 */
        onOpenPack: (LinkedPackDto) -> Unit = {},
        isLocalPreview: Boolean = false,
        emojiGateway: cn.tonglu.app.data.community.EmojiGateway? = null,
        community: Boolean = false,
        boardName: String? = null,
        onOpenBoard: (String) -> Unit = {},
        onOpenTopic: (String) -> Unit = {},
        onRead: ((String, String, CommunityRead, Int) -> Unit)? = null,
        readingVisible: Boolean = true,
        shareCount: Int? = state.activePost?.shares,
        onShareOpened: () -> Unit = {},
        onNotInterested: (() -> Unit)? = null,
        authorAction: @Composable (String) -> Unit = {},
        onStaffOperation: (suspend (StaffOperation, String, Int) -> StaffCommentResultDto?)? = null,
) {
    // 三套配色下统一取主题强调色：不再沿用发帖器写死的品牌蓝。
    val accent = AppColors.Accent
    val staff = state.session?.takeIf {
        it.canReviewCommunity && !isLocalPreview && state.activePostClubRef == null && onStaffOperation != null
    }
    val staffWithheld = state.staffRetainedPostId?.let { it == state.activePost?.id } == true
    val post = state.activePost.takeUnless { staffWithheld && staff == null }
    val hiddenComments = remember(post?.id, staff?.sessionId) { mutableStateMapOf<String, PostCommentDto>() }
    var staffOperation by remember(post?.id, staff?.sessionId) { mutableStateOf<StaffOperation?>(null) }
    var staffComment by remember(post?.id, staff?.sessionId) { mutableStateOf<PostCommentDto?>(null) }
    val selectCommentAction: ((PostCommentDto, StaffAction) -> Unit)? = if (staff != null && post != null) {
        { comment, action ->
            staffComment = comment
            staffOperation = StaffOperation(StaffTarget(StaffTargetKind.Comment, comment.id, post.id, comment.updatedAt), action)
        }
    } else null
    val staffPostActions = if (staff != null && post != null) buildList<CommunityMenuAction> {
        fun addPost(action: StaffAction) {
            add(CommunityMenuAction(action.label) {
                staffComment = null
                staffOperation = StaffOperation(StaffTarget(StaffTargetKind.Post, post.id, post.id, post.updatedAt), action)
            })
        }
        if (post.deletedAt != null) {
            addPost(StaffAction.RestoreDeleted)
        } else {
            if (post.moderationState != null && post.moderationState != "CLEAR") {
                addPost(StaffAction.Restore)
            } else {
                addPost(StaffAction.Hide)
                addPost(if (post.featuredAt == null) StaffAction.Feature else StaffAction.Unfeature)
            }
            addPost(StaffAction.Delete)
        }
        val authorId = post.author?.id
        if (staff.canMuteCommunity && authorId != null && authorId != staff.userId) {
            add(CommunityMenuAction(StaffAction.Mute.label) {
                staffComment = null
                staffOperation = StaffOperation(StaffTarget(StaffTargetKind.Author, authorId, post.id), StaffAction.Mute)
            })
        }
    } else emptyList()
    // 「正在回复谁」的**唯一**来源：底部写评论条点开时是 null（发新楼层），
    // 楼层里的「回复」点开时是那一层。以前 `replyTo` 挂在旧的内联输入框上，
    // 现在输入升成底部面板，这个值就是它唯一的驱动源 —— 不再有第二个布尔量。
    var composerTarget by remember(post?.id, state.session?.userId) { mutableStateOf<PostCommentDto?>(null) }
    var composerOpen by remember(post?.id, state.session?.userId) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<PostCommentDto?>(null) }
    var editPostOpen by remember { mutableStateOf(false) }
    var editCommentTarget by remember { mutableStateOf<PostCommentDto?>(null) }
    val readingSession = state.session?.sessionId
    if (post != null && onRead != null && readingSession != null) {
        val visible = readingVisible && !staffWithheld && staffOperation == null && !editPostOpen && editCommentTarget == null && confirmDelete == null
        TrackCommunityRead(post.id, readingSession, visible, onRead)
    }
    val backdrop = rememberLayerBackdrop()
    val listState = rememberLazyListState()
    val detailScope = rememberCoroutineScope()
    val context = LocalContext.current
    val share: (() -> Unit)? = if (post != null && state.activePostClubRef == null && !staffWithheld) {
        { shareCommunityPost(context, post.id, post.title, post.body, onShareOpened) }
    } else null
    val contextPost = staffOperation
    if (staff != null && contextPost != null && onStaffOperation != null) {
        StaffReasonDialog(
            contextPost,
            onDismiss = { staffOperation = null },
            onRefresh = if (staffWithheld) null else ({
                staffOperation = null
                hiddenComments.remove(contextPost.target.id)
                onRefresh()
            }),
            onSubmit = { reason, days ->
                val result = onStaffOperation(contextPost, reason, days)
                staffComment?.let { comment ->
                    if (contextPost.action == StaffAction.Hide && result != null) {
                        hiddenComments[comment.id] = comment.copy(visible = false, updatedAt = result.updatedAt)
                    } else hiddenComments.remove(comment.id)
                }
            },
            onSuccess = {
                android.widget.Toast.makeText(context, "已${contextPost.action.label}", android.widget.Toast.LENGTH_SHORT).show()
                staffOperation = null
            },
        )
    }
    fun action(comment: PostCommentDto, action: String) {
        if (action == "copy") {
            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("评论", comment.body))
        } else if (action == "delete") confirmDelete = comment
        else if (action == "edit") editCommentTarget = comment
        else onCommentAction(comment, action)
    }
    confirmDelete?.let { comment -> OriginAlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text("删除自己的回复？") }, text = { Text(if (comment.parentId == null) "删除这一层后，其下回复也会隐藏。" else "删除后将不再公开显示。") }, confirmButton = { TextButton(onClick = { closeWith { onCommentAction(comment, "delete"); confirmDelete = null } }) { Text("删除") } }, dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } }) }

    // 编辑自己的帖子：预填现标题/正文；失败保留内容（与发帖同一口径）。
    if (editPostOpen && post != null) EditPostDialog(post = post, onDismiss = { editPostOpen = false }, onSave = onEditPost)
    // 编辑自己的回复：同样预填、失败保留。
    editCommentTarget?.let { target -> EditCommentDialog(comment = target, onDismiss = { editCommentTarget = null }, onSave = { body, done -> onEditComment(target.id, body, done) }) }

    // 详情页是**内联**在 TongluApp 里的全屏层（不是 Dialog），能吃到系统返回的**进度**，
    // 所以走 selfDrag = false —— 真正的「左边缘往右拖跟手」。
    // 返回键也归它管（手势与返回键进同一个 flow，后者只是没有中间进度），
    // 所以那条裸 `BackHandler` 必须删掉：留着会与外壳各注册一次，一次返回退两层。
    // 不接管返回的话按返回会直接退出 Activity —— 走查时实测过：一下从详情跳回桌面。
    val motion = rememberOverlayMotion(
        onClose = onBack,
        predictive = OverlayMotion.enabledState,
        selfDrag = false,
        container = true,
    )

    // 顶部给玻璃顶栏让出的高度 = 状态栏 + 顶栏本体（GlassTokens.TopBarInsetDp）。
    // 内容必须能滚到玻璃**底下**，玻璃才采得到东西；只在流式布局里空一块地方放栏，
    // 它采样到的是一片空白，看上去就是一条实心板（GlassTopBar 注释里明确写过）。
    val density = LocalDensity.current
    val topSpace = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + GlassTokens.TopBarInsetDp.dp
    val contentStartPx = with(density) { (topSpace + 8.dp).toPx() }
    val titleRevealPx = with(density) { 44.dp.toPx() }
    // 主楼滚到标题离开顶栏下缘之后，顶栏改为显示帖子标题缩略（首行），
    // 第二行继续放来源和相对时间；还没滚到就维持作者昵称。
    val showTitleInBar by remember(listState, contentStartPx, titleRevealPx) {
        derivedStateOf {
            // 首帧还没量出可见项时 topBarScrollPx 会返回 0，不先当成「已滚动」。
            if (listState.layoutInfo.visibleItemsInfo.isEmpty()) false
            else detailTitleInTopBar(
                detailContentScrollPx(listState.topBarScrollPx(), contentStartPx),
                titleRevealPx,
            )
        }
    }
    // 详情页默认就按「最热」排评论；ViewModel 的初始值仍是兼容旧口径的 oldest，
    // 只在第一次进入这篇帖子时切一次，之后用户选「最新」不会被抢回去。
    LaunchedEffect(post?.id) {
        if (post != null && !staffWithheld && state.commentOrder == "oldest") onOrder("hot")
    }

    val popupUnderlay = remember { ScrimUnderlay() }
    val composerUnderlay = remember { ScrimUnderlay() }
    val composerMotion = if (composerOpen && !staffWithheld) rememberComposerMotion() else null
    Box(
        Modifier
            .fillMaxSize()
            .overlayMotion(motion, fade = false, containerColor = AppColors.Canvas)
            .background(AppColors.Canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        CompositionLocalProvider(LocalPopupScrimUnderlay provides popupUnderlay) {
        Box(Modifier.fillMaxSize().blurScrimUnderlay(
            { maxOf(popupUnderlay.progress(), composerUnderlay.progress()) },
            tintProgress = popupUnderlay::progress,
        )) {
        // 画布层：顶栏与底部回复条的玻璃都采样它。
        // ⚠️ 两者必须是它的**兄弟**而不是包在它里面 —— 同父会循环绘制，直接 SIGSEGV。
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            when {
                post == null && state.postLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                post == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("帖子不存在或已下线", color = AppColors.TextSecondary)
                        TextButton(onClick = { motion.requestClose() }) { Text("返回") }
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    // 底部给贴底操作栏留出空间：栏本体约 58dp + 手势导航内边距。
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topSpace + 8.dp, bottom = if (composerOpen) 230.dp else 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "main") {
                        MainPostCard(
                            post = post,
                            accent = accent,
                            community = community,
                            onOpenPack = onOpenPack,
                            labels = {
                                if (community) CommunityPostLabels(post, boardName,
                                    onOpenBoard = { onOpenBoard(it); motion.requestClose() },
                                    onOpenTopic = { onOpenTopic(it); motion.requestClose() },
                                )
                            },
                        )
                    }
                    if (staffWithheld) item(key = "staff-status") {
                        Text(if (post.deletedAt != null) "帖子已删除" else "帖子已隐藏", color = AppColors.Danger)
                    }
                    if (!staffWithheld) item(key = "like") {
                        PostLikeHero(
                            liked = state.postLiked,
                            count = state.postLikeCount,
                            signedIn = state.session != null,
                            accent = accent,
                            onToggle = onToggleLike,
                        )
                    }
                    if (!staffWithheld) item(key = "comments") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "评论 ${post._count?.comments ?: state.postComments.size}",
                                color = AppColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.weight(1f))
                            CommentOrderSwitch(order = state.commentOrder, onOrder = onOrder)
                        }
                    }
                    if (!staffWithheld && state.postComments.isEmpty()) item(key = "empty") {
                        CommentEmptyState(accent = accent, signedIn = state.session != null) {
                            composerTarget = null
                            composerOpen = true
                        }
                    }
                    if (!staffWithheld) items(state.postComments, key = { it.id }) { comment ->
                        FloorRow(
                            comment = comment,
                            onStaffAction = selectCommentAction,
                            accent = accent,
                            onReply = { composerTarget = comment; composerOpen = true },
                            state = state,
                            onAction = ::action,
                            onNestedReply = { composerTarget = it; composerOpen = true },
                            postAuthorId = post.author?.id,
                        )
                    }
                    // hot 排序由服务端按页码分页，当前客户端接口只带 cursor；先如实说明只显示首屏，
                    // 不让「加载更多」按下去毫无反应。切到「最新」仍然沿用游标分页。
                    if (!staffWithheld && selectCommentAction != null && hiddenComments.isNotEmpty()) {
                        item(key = "staff-hidden-comments") {
                            Text("已隐藏评论", color = AppColors.TextSecondary)
                        }
                        items(hiddenComments.values.toList(), key = { "hidden-${it.id}" }) { comment ->
                            HiddenStaffComment(comment, state, ::action, selectCommentAction)
                        }
                    }
                    if (!staffWithheld && state.commentsHasMore && state.commentOrder == "hot") item(key = "hot-limit") {
                        Text(
                            "最热榜先显示前 20 条，切到「最新」可继续加载。",
                            color = AppColors.TextMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                    }
                    if (!staffWithheld && state.commentsHasMore && state.commentOrder != "hot") item(key = "more") {
                        TextButton(onClick = onMore, enabled = !state.commentsLoading, modifier = Modifier.fillMaxWidth()) {
                            Text(if (state.commentsLoading) "加载中…" else "加载更多评论")
                        }
                    }
                }
            }
        }

        GlassTopBar(backdrop, modifier = Modifier.align(Alignment.TopCenter), scrollOffsetPx = { listState.topBarScrollPx() }) {
            IconButton(onClick = { motion.requestClose() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
            val authorId = post?.author?.id
            val authorName = post?.author?.displayName?.takeIf { it.isNotBlank() } ?: "帖子详情"
            val source = post?.let {
                it.channel?.name?.takeIf { name -> name.isNotBlank() }
                    ?: boardName?.takeIf { name -> name.isNotBlank() }
                    ?: it.category.toCategoryName()
            }
            val time = post?.let { relativeIsoTime(it.createdAt) }.orEmpty()
            val title = post?.title?.takeIf { it.isNotBlank() }
            if (post != null) UserAvatar(post.author?.displayName, post.author?.avatarUrl,
                Modifier.size(34.dp).publicProfileLink(authorId, 17.dp))
            Column(Modifier.weight(1f).padding(start = if (post == null) 0.dp else 8.dp)) {
                Text(
                    if (showTitleInBar) title ?: authorName else authorName,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.publicProfileLink(authorId),
                )
                val metadata = buildList {
                    // 标题顶上去以后作者名从第一行让位，就在第二行补回来。
                    if (showTitleInBar) add(authorName)
                    source?.let { add(it) }
                    if (time.isNotBlank()) add(time)
                }.joinToString(" · ")
                if (metadata.isNotBlank()) {
                    Text(metadata, color = AppColors.TextMuted, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (authorId != null && state.session?.userId != authorId) authorAction(authorId)
            if (post != null) CommunityPostMenu(
                postId = post.id,
                onReport = onReport.takeIf { !staffWithheld && (state.activePostClubRef == null || community) },
                onShare = share,
                onHide = onNotInterested?.takeUnless { staffWithheld }?.let { hide -> { hide(); motion.requestClose() } },
                onEdit = if (!staffWithheld && state.activePostClubRef == null && authorId != null &&
                    state.session?.userId == authorId && !state.postLoading
                ) ({ editPostOpen = true }) else null,
                onRefresh = onRefresh.takeUnless { state.postLoading || staffWithheld },
                staffActions = staffPostActions,
            )
        }

        // 贴底整条操作栏：不再是两块各自飘着的玻璃胶囊。
        // 操作内容避让键盘，栏底色延伸到屏幕底边。
        if (post != null && !staffWithheld) DetailDock(
            modifier = Modifier.align(Alignment.BottomCenter),
            commentCount = post._count?.comments ?: state.postComments.size,
            favoriteCount = post._count?.favorites,
            shareCount = shareCount,
            replyTo = composerTarget.takeIf { composerOpen },
            signedIn = state.session != null,
            onCancelReplyTo = { composerTarget = null },
            onOpenComposer = { composerTarget = it; composerOpen = true },
            postLiked = state.postLiked,
            postLikeCount = state.postLikeCount,
            postFavorited = state.postFavorited,
            onToggleLike = onToggleLike,
            onToggleFavorite = onToggleFavorite,
            onShowComments = { detailScope.launch { listState.animateScrollToItem(2) } },
            onShare = share,
        )
        }
        }
        // 评论输入面板：从底部升起 + 遮罩，**正文留在遮罩下**（plan §三.4）。
        ComposerPanel(
            backdrop = backdrop,
            emojiGateway = emojiGateway,
            sessionId = state.session?.sessionId,
            localPreview = isLocalPreview,
            draftOwner = state.session?.userId?.takeIf { it.isNotBlank() } ?: state.session?.username,
            postId = post?.id,
            motion = composerMotion,
            scrimUnderlay = composerUnderlay,
            target = composerTarget,
            signedIn = state.session != null,
            accent = accent,
            onDismiss = {
                // 关面板 = 关掉一层浮层 → 必须 arm 一次，否则这一次触摸的 UP 会穿透到
                // 刚露出来的底部操作栏 / 顶栏上（OverlayDismissGuard 注释里的老问题）。
                // 系统收键盘引发折叠和发送成功，也必须经过这一关闭出口。
                OverlayDismissGuard.arm()
                composerOpen = false
            },
            onSend = { body, done ->
                onReply(body, composerTarget?.id) { error ->
                    // 面板收到成功回调后统一清焦点/收键盘/arm，不在这里直接移除。
                    if (error == null) composerTarget = null
                    done(error)
                }
            },
        )
    }
}

@Composable
private fun MainPostCard(
    post: PostDetailDto, accent: Color, community: Boolean, onOpenPack: (LinkedPackDto) -> Unit,
    labels: @Composable () -> Unit,
) {
    // 先把图片挑出来交给九宫格，正文里不再重复渲染图片语法；
    // 社区帖只认站内图床，广场/社团帖沿用原来任意 https 的口径。
    val media = remember(post.body, community) {
        if (community) parseCommunityPostMedia(post.body) else parsePostMedia(post.body)
    }
    Column(Modifier.fillMaxWidth()) {
        post.title?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                color = AppColors.TextPrimary,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
            )
        }
        if (media.markdown.isNotBlank()) {
            MarkdownBody(
                markdown = media.markdown,
                fontSizeSp = 16,
                accentColor = accent,
                showDocumentTitle = false,
            )
        }
        PostMediaGrid(post.body, urls = media.images)
        if (media.extraImages > 0) {
            Text(
                "+${media.extraImages} 张图片",
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        labels()
        post.linkedPack?.let { pack ->
            Box(Modifier.padding(top = 12.dp)) {
                PostPackCard(pack = pack, onAction = { onOpenPack(pack) })
            }
        }
    }
}

/**
 * 互动区的「点赞」主按钮：正文之后单独一行居中，比底栏的小图标更显眼。
 *
 * 只有点赞数与是否点过赞可用 —— 服务端详情接口不返回点赞用户列表，
 * 所以有计数时显示「N 人点赞」，没有头像堆叠数据就不硬凑。
 */
@Composable
private fun PostLikeHero(
    liked: Boolean,
    count: Int,
    signedIn: Boolean,
    accent: Color,
    onToggle: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (liked) accent.copy(alpha = 0.12f) else AppColors.ChipIdle,
            border = BorderStroke(1.dp, if (liked) accent.copy(alpha = 0.45f) else AppColors.Divider),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(enabled = signedIn, onClick = onToggle)
                .semantics { contentDescription = if (liked) "取消点赞" else "点赞" },
        ) {
            Row(
                Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    null,
                    Modifier.size(20.dp),
                    tint = if (liked) accent else AppColors.TextSecondary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (liked) "已点赞" else "点赞",
                    color = if (liked) AppColors.AccentInk else AppColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (count > 0) {
            Text(
                "$count 人点赞",
                color = AppColors.TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** 「最热 / 最新」分段；oldest 是 ViewModel 的兼容初值，显示上归到最热。 */
@Composable
private fun CommentOrderSwitch(order: String, onOrder: (String) -> Unit) {
    val selected = detailCommentOrderTab(order)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(AppColors.ChipIdle)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("hot" to "最热", "latest" to "最新").forEach { (value, label) ->
            val active = selected == value
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) AppColors.SurfaceOpaque else Color.Transparent)
                    .clickable(enabled = !active) { onOrder(value) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    label,
                    color = if (active) AppColors.AccentInk else AppColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** 评论空态：图标占位 + 一句话；登录后点一下直接开输入面板。 */
@Composable
private fun CommentEmptyState(accent: Color, signedIn: Boolean, onCompose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 40.dp)
            .clickable(enabled = signedIn, onClick = onCompose),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(AppColors.ChipIdle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.ChatBubbleOutline,
                null,
                Modifier.size(32.dp),
                tint = accent.copy(alpha = 0.7f),
            )
        }
        Text(
            "还没有评论，来抢沙发",
            color = AppColors.TextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

/**
 * 玻璃质感小胶囊（评论的点赞 / 回复按钮）。
 *
 * 🔴 刻意**不做** `drawBackdrop` 真玻璃：评论是 LazyColumn 里的**逐条**元素，
 * 每一条都开一次 backdrop 采样 + blur + lens，等于把整屏玻璃的开销乘上屏内条数 ——
 * 实测弹层 1.9% jank 的瓶颈就在 GPU，这样铺一定会拖帧。
 * 真玻璃只留给**数量固定**的浮层（顶栏、底部回复条）；这里用
 * 「半透底色 + 高光描边 + 内阴影」凑出同样的观感，滚动时零额外开销。
 */
@Composable
private fun GlassPill(
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val container = if (active) accent.copy(alpha = 0.16f) else AppColors.ChipIdle.copy(alpha = 0.62f)
    val edge = if (active) accent.copy(alpha = 0.30f) else AppColors.TextPrimary.copy(alpha = 0.10f)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .border(0.5.dp, edge, RoundedCornerShape(50))
            // 未登录时禁用点击（与旧版「点赞按钮 enabled」同一口径）：
            // 让它能看见但点不动，比点了没反应好。
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 一层楼：作者行 + 正文 + 操作行 + 楼中楼。**不包卡片**，直接铺在页面底色上。
 *
 * 层级按 plan §三.3 收敛成三段、**不再叠卡**（录屏里一层评论就是「头像/作者 → 正文 → 时间+操作」）：
 * 1. 头部：头像 + 昵称（+「楼主」标）→ 下一行时间；
 * 2. 正文；
 * 3. 操作行：左侧点赞/回复（[GlassPill] 伪玻璃），右侧溢出菜单。
 *
 * 操作**不做成强玻璃卡片** —— 真玻璃留给数量固定的浮层（顶栏 / 底部两块），
 * 逐条评论开 backdrop 会把整屏玻璃开销乘上屏内条数（见 `GlassPill` 注释）。
 */
@Composable
private fun FloorRow(comment: PostCommentDto, accent: Color, onReply: () -> Unit, state: AppUiState, onAction: (PostCommentDto, String) -> Unit, onNestedReply: (PostCommentDto) -> Unit, postAuthorId: String? = null, onStaffAction: ((PostCommentDto, StaffAction) -> Unit)? = null) {
    var menu by remember(comment.id) { mutableStateOf(false) }
    var expanded by remember(comment.id) { mutableStateOf(false) }
    val liked = comment.id in state.likedComments
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(comment.author?.displayName, comment.author?.avatarUrl, Modifier.size(30.dp).publicProfileLink(comment.author?.id, 15.dp))
            Column(Modifier.weight(1f).padding(start = 9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        comment.author?.displayName ?: "同学",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).publicProfileLink(comment.author?.id),
                    )
                    if (isPostAuthor(comment.author?.id, postAuthorId)) {
                        Spacer(Modifier.width(5.dp))
                        Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                            Text("楼主", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                    }
                    if (state.activePost?.answerCommentId == comment.id) {
                        Spacer(Modifier.width(5.dp))
                        Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                            Text("✓ 已采纳", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                    }
                }
                // 时间单独一行、更小更灰（酷安同一层级：作者在上、时间在下）。
                // 楼层号保留（**我们不照抄酷安取消楼层号那点**）：瓶盖校区后端有 `floor`，
                // 而楼中楼是「回某层」，没有楼层号用户没法说清回的是哪一层。
                Text(
                    "${comment.floor} 楼 · ${relativeIsoTime(comment.createdAt)}",
                    fontSize = 10.sp,
                    color = AppColors.TextMuted,
                    modifier = Modifier.padding(top = 1.dp).staffCommentLongPress(onStaffAction) { menu = true },
                )
            }
        }
        Box(Modifier.padding(top = 7.dp).staffCommentLongPress(onStaffAction) { menu = true }) {
            CommentBody(comment.body, selectable = onStaffAction == null)
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // 社团帖：评论点赞路由（posts/{id}/comment-likes 等）C1 未建社团对应物 —— 胶囊不显示。
            if (state.activePostClubRef == null) {
                GlassPill(
                    active = liked,
                    accent = accent,
                    enabled = state.session != null,
                    onClick = { onAction(comment, "like") },
                ) {
                    Icon(Icons.Outlined.ThumbUp, "点赞", Modifier.size(14.dp), tint = if (liked) accent else AppColors.TextMuted)
                    Spacer(Modifier.width(4.dp))
                    Text("${comment._count?.likes ?: 0}", fontSize = 11.sp, color = if (liked) AppColors.AccentInk else AppColors.TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
            }
            GlassPill(active = false, accent = accent, onClick = onReply) {
                Text("回复", fontSize = 11.sp, color = AppColors.TextSecondary)
            }
            AcceptPill(comment, state, accent, onAction)
            Spacer(Modifier.weight(1f))
            CommentMenu(comment, state, onAction, menu, { menu = it }, onStaffAction)
        }
        val replies = comment.replies.orEmpty()
        if (replies.isNotEmpty()) {
            // 楼中楼：**轻背景块 + 紧凑行距**（plan §三.3），默认只显 3 条，其余折叠。
            // 不无限嵌套：深层回复也走同一种缩进，正文不会被越压越窄。
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .background(AppColors.ChipIdle, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                replies.take(if (expanded) replies.size else 3).forEach { reply -> NestedReply(reply, accent, state, onAction, { onNestedReply(reply) }, isPostAuthor = isPostAuthor(reply.author?.id, postAuthorId), onStaffAction = onStaffAction) }
                if (replies.size > 3) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) { Text(if (expanded) "收起回复" else "展开 ${replies.size} 条回复", fontSize = 12.sp) }
            }
        }
    }
}

/** 楼中楼：只显示「谁 · 什么时间 · 说了什么」，不再缩进第二层。 */
@Composable
private fun NestedReply(reply: PostCommentDto, accent: Color, state: AppUiState, onAction: (PostCommentDto, String) -> Unit, onReply: () -> Unit, isPostAuthor: Boolean = false, onStaffAction: ((PostCommentDto, StaffAction) -> Unit)? = null) {
    var menu by remember(reply.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                reply.author?.displayName ?: "同学",
                modifier = Modifier.publicProfileLink(reply.author?.id),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isPostAuthor) {
                Spacer(Modifier.width(4.dp))
                Surface(color = accent.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text("楼主", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                relativeIsoTime(reply.createdAt),
                modifier = Modifier.staffCommentLongPress(onStaffAction) { menu = true },
                fontSize = 10.sp,
                color = AppColors.TextMuted,
            )
        }
        Box(Modifier.padding(top = 2.dp).staffCommentLongPress(onStaffAction) { menu = true }) {
            CommentBody(reply.body, selectable = onStaffAction == null)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val liked = reply.id in state.likedComments
            if (state.activePostClubRef == null) {
                GlassPill(
                    active = liked,
                    accent = accent,
                    enabled = state.session != null,
                    onClick = { onAction(reply, "like") },
                ) {
                    Icon(Icons.Outlined.ThumbUp, "点赞", Modifier.size(13.dp), tint = if (liked) accent else AppColors.TextMuted)
                    Spacer(Modifier.width(4.dp))
                    Text("${reply._count?.likes ?: 0}", fontSize = 11.sp, color = if (liked) AppColors.AccentInk else AppColors.TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
            }
            GlassPill(active = false, accent = accent, onClick = onReply) {
                Text("回复", fontSize = 11.sp, color = AppColors.TextSecondary)
            }
            AcceptPill(reply, state, accent, onAction)
            Spacer(Modifier.weight(1f))
            CommentMenu(reply, state, onAction, menu, { menu = it }, onStaffAction)
        }
    }
}

/**
 * 「采纳」胶囊：只在**问答帖 + 发帖人本人**登录时出现（服务端同口径，客户端不猜权限）。
 * 已采纳的那条显示「取消采纳」（active 态），其余显示「采纳」；改选直接点另一条的「采纳」。
 */
@Composable
private fun AcceptPill(comment: PostCommentDto, state: AppUiState, accent: Color, onAction: (PostCommentDto, String) -> Unit) {
    val post = state.activePost ?: return
    // 社团帖：采纳路由是公共帖专属（C1 无社团对应物）—— 胶囊不显示。
    if (state.activePostClubRef != null) return
    if (post.category != "QUESTION") return
    if (state.session?.userId != post.author?.id) return
    val accepted = post.answerCommentId == comment.id
    Spacer(Modifier.width(8.dp))
    GlassPill(active = accepted, accent = accent, enabled = state.session != null,
        onClick = { onAction(comment, if (accepted) "unaccept" else "accept") }) {
        Text(if (accepted) "取消采纳" else "采纳", fontSize = 11.sp, color = if (accepted) AppColors.AccentInk else AppColors.TextSecondary)
    }
}

/** 评论输入面板上按一次「返回」该做什么（plan §四.4 的顺序表）。 */
internal enum class ComposerBackAction {
    /** 键盘还显示着 → 这一次返回交给 IME 收键盘，**面板留下**。 */
    HIDE_KEYBOARD,

    /** 键盘已经收起 → 这一次返回关掉面板，回到原帖。 */
    CLOSE_PANEL,
}

/**
 * 输入面板的返回判定：**只看键盘此刻是否可见**。
 *
 * 抽成纯函数是为了让「返回顺序」这条规则能被单测钉住 —— 它写死在 Composable 里的话，
 * 以后谁改一下 `if` 的条件（比如顺手加个「草稿为空就直接关」）都不会有任何测试变红。
 * 判定里**不掺草稿是否为空**：有草稿时按返回直接关面板 = 丢内容，宁可让面板留着。
 *
 * @param imeVisible 系统 IME 当前是否占着屏幕底部
 */
internal fun composerBackAction(imeVisible: Boolean): ComposerBackAction =
    if (imeVisible) ComposerBackAction.HIDE_KEYBOARD else ComposerBackAction.CLOSE_PANEL

/** 仅在键盘真正显示后收起时折叠；初始尚未弹出、硬件键盘均不误关。 */
internal fun shouldCollapseComposer(keyboardWasShown: Boolean, imeVisible: Boolean, closeRequested: Boolean, emojiPanelOpen: Boolean = false): Boolean =
    closeRequested && keyboardWasShown && !imeVisible && !emojiPanelOpen

/** 超出上限不截断Unicode；插入替换选区，后续输入从新光标继续。 */
internal fun insertCommentToken(value: TextFieldValue, token: String): TextFieldValue {
    val start = value.selection.min.coerceIn(0, value.text.length)
    val end = value.selection.max.coerceIn(start, value.text.length)
    val text = value.text.replaceRange(start, end, token)
    return if (text.length > 2000) value else TextFieldValue(text, TextRange(start + token.length))
}

private enum class CommentInputMode { Keyboard, Emoji }

/** 插入占位话题后选中名称；超过上限时原文本和光标均保持不变。 */
internal fun insertCommentTopic(value: TextFieldValue): TextFieldValue {
    val next = insertCommentToken(value, "#话题#")
    return if (next === value) value else next.copy(selection = TextRange(next.selection.end - 3, next.selection.end - 1))
}

/**
 * 这条内容是不是「楼主」发的。
 *
 * 两个 id 都必须是**非空的真 id** 才算：游客 / 匿名时 `id` 可能缺失，
 * 那时 `null == null` 会让每一条评论都盖上「楼主」—— 比不标记更误导。
 */
internal fun isPostAuthor(authorId: String?, postAuthorId: String?): Boolean =
    !authorId.isNullOrBlank() && authorId == postAuthorId

/**
 * 把「首项相对视口的偏移」换算成「正文已经滚了多少」。
 *
 * [androidx.compose.foundation.lazy.LazyListState.topBarScrollPx] 返回的是第一个 item
 * 的 `-offset`，而列表带顶部 contentPadding，静止时它是负值。加上 contentPadding 后
 * 才是用户真正滚过的距离；首项已经划出屏幕时是 +∞，直接当成滚到底。
 */
internal fun detailContentScrollPx(topBarScrollPx: Float, contentStartPx: Float): Float =
    (topBarScrollPx + contentStartPx).coerceAtLeast(0f)

/** 主楼标题离开顶栏下缘后，才让顶栏改显标题缩略，避免一进页面就闪。 */
internal fun detailTitleInTopBar(contentScrollPx: Float, revealAtPx: Float): Boolean =
    contentScrollPx >= revealAtPx

/** 分段控件的选中项：老初值 oldest 归到「最热」，其余只有 latest 是「最新」。 */
internal fun detailCommentOrderTab(order: String): String =
    if (order == "latest") "latest" else "hot"

/**
 * 详情页底部：**贴底整条操作栏**，替换旧版两块各自飘着的磨砂胶囊。
 *
 * 背景用卡片色、顶边 0.5dp 分割线、底部消费手势导航内边距；左侧是圆角输入框样式
 * 的「说点什么…」，右侧四个同尺寸线性图标（赞 / 评论 / 收藏 / 分享），数字在图标右侧。
 * 点输入条仍然只负责升起 [ComposerPanel]，真正的输入框在面板里。
 */
@Composable
private fun DetailDock(
    modifier: Modifier,
    commentCount: Int,
    favoriteCount: Int?,
    shareCount: Int?,
    replyTo: PostCommentDto?,
    signedIn: Boolean,
    onCancelReplyTo: () -> Unit,
    onOpenComposer: (PostCommentDto?) -> Unit,
    postLiked: Boolean,
    postLikeCount: Int,
    postFavorited: Boolean,
    onToggleLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowComments: () -> Unit,
    onShare: (() -> Unit)?,
) {
    Surface(modifier.fillMaxWidth(), color = AppColors.SurfaceOpaque) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.5.dp, color = AppColors.Divider)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WriteCommentBar(
                    replyTo = replyTo,
                    signedIn = signedIn,
                    onCancelReplyTo = onCancelReplyTo,
                    onClick = { onOpenComposer(replyTo) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                DockAction(
                    icon = if (postLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    label = "点赞", count = postLikeCount, enabled = signedIn,
                    selected = postLiked, onClick = onToggleLike,
                )
                DockAction(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = "评论", count = commentCount, enabled = true,
                    selected = false, onClick = onShowComments,
                )
                DockAction(
                    icon = if (postFavorited) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = "收藏", count = favoriteCount, enabled = signedIn,
                    selected = postFavorited, onClick = onToggleFavorite,
                )
                if (onShare != null) DockAction(
                    icon = Icons.Outlined.Share,
                    label = "分享", count = shareCount, enabled = true,
                    selected = false, onClick = onShare,
                )
            }
        }
    }
}

/**
 * 底栏单个动作。复用社区卡片的 [PostInteractionCount]，只把图标和命中区调成
 * 底栏尺寸 —— 四个图标的 Icon 尺寸一致，数字保持在同一行右侧。
 */
@Composable
private fun DockAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    count: Int?,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    PostInteractionCount(
        icon = icon,
        label = label,
        count = count,
        enabled = enabled,
        selected = selected,
        stacked = false,
        iconSize = 20.dp,
        minWidth = 38.dp,
        minHeight = 44.dp,
        onClick = onClick,
    )
}

/** 左侧「说点什么…」圆角输入框样式按钮；点它升起 [ComposerPanel]。 */
@Composable
private fun WriteCommentBar(
    replyTo: PostCommentDto?,
    signedIn: Boolean,
    onCancelReplyTo: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val label = when {
        !signedIn -> "登录后才能评论"
        replyTo != null -> "回复 ${replyTo.author?.displayName ?: "同学"}"
        else -> "说点什么…"
    }
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(50))
            .background(AppColors.ChipIdle)
            .clickable(enabled = signedIn, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp), tint = AppColors.TextMuted)
        Text(
            label,
            color = if (replyTo != null) AppColors.AccentInk else AppColors.TextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        if (replyTo != null) {
            // 取消「回复某人」不丢面板里的草稿，只清回复目标。
            Text(
                "取消",
                color = AppColors.AccentInk,
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable(onClick = onCancelReplyTo)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * 评论输入面板：遮罩 + 从底部升起的面板。
 *
 * 输入内容消费 IME 安全区，面板材质一直画到窗口底边。
 *
 * ## 收起时为什么不会「重弹键盘」
 * 关闭路径统一走 [onDismiss]：先 `keyboard.hide()` + `clearFocus()`，
 * 再把 `open` 置 false。若只置 false 而输入框还留着焦点，系统会在面板移除的下一帧
 * 把键盘重新弹出来（录屏反复开合时最明显）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComposerPanel(
    backdrop: Backdrop,
    emojiGateway: cn.tonglu.app.data.community.EmojiGateway?,
    sessionId: String?,
    localPreview: Boolean,
    draftOwner: String?,
    postId: String?,
    motion: ComposerMotionState?,
    scrimUnderlay: ScrimUnderlay,
    target: PostCommentDto?,
    signedIn: Boolean,
    accent: Color,
    onDismiss: () -> Unit,
    onSend: (String, (String?) -> Unit) -> Unit,
) {
    var draft by remember(draftOwner, postId) { mutableStateOf(TextFieldValue()) }
    var sending by remember(draftOwner, postId) { mutableStateOf(false) }
    var sendError by remember(draftOwner, postId) { mutableStateOf<String?>(null) }
    val sendScope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // IME收起后折叠面板；初次未弹出时不会误折叠。
    val imeVisible = WindowInsets.isImeVisible
    // 只在面板**打开的那个组合**里记住这份进度：面板移除后状态一起消失，
    // 下次点「写评论」重新挂载 → 进度从 0 重新升起（而不是停在上次的 1）。
    val panelMotion = motion ?: return
    var closing by remember(panelMotion) { mutableStateOf(false) }
    var keyboardWasShown by remember { mutableStateOf(false) }
    var closeAfterKeyboard by remember { mutableStateOf(false) }
    var inputMode by remember { mutableStateOf(CommentInputMode.Keyboard) }
    var mediaSource by remember(draftOwner, postId) { mutableStateOf<cn.tonglu.app.data.community.EmojiSource?>(null) }

    // 顺序刻意如此：先挂载面板（这一帧已经能画出来）→ 再请求焦点 → 最后才叫系统键盘。
    // 反过来（先要键盘）会在面板还没上屏时弹出，看上去像「白块先闪一下」。
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }

    val finishDismiss by rememberUpdatedState(onDismiss)
    fun dismiss() {
        if (closing) return
        closing = true
        focusManager.clearFocus(force = true)
        keyboard?.hide()
        sendScope.launch {
            panelMotion.to(0f)
            finishDismiss()
        }
    }

    // IME消失不代表退出编辑（硬件输入、输入法切换也会隐藏它）。
    // 只有明确返回请求才在IME下降沿折叠；遮罩与发送仍走dismiss。
    // 草稿保存在if(open)外，折叠后再次打开仍保留；关层只走统一onDismiss/arm出口。
    LaunchedEffect(imeVisible, inputMode, closeAfterKeyboard) {
        if (shouldCollapseComposer(keyboardWasShown, imeVisible, closeAfterKeyboard, inputMode == CommentInputMode.Emoji)) dismiss()
        else if (imeVisible && inputMode == CommentInputMode.Keyboard) keyboardWasShown = true
    }

    // 先让IME收起，下降沿自动关面板并arm；没有IME时直接走同一关闭出口。
    BackHandler(enabled = true) {
        if (closing) return@BackHandler
        if (inputMode == CommentInputMode.Emoji) dismiss()
        else when (composerBackAction(imeVisible = imeVisible)) {
            ComposerBackAction.HIDE_KEYBOARD -> { closeAfterKeyboard = true; keyboard?.hide() }
            ComposerBackAction.CLOSE_PANEL -> dismiss()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 遮罩：任务栏与顶栏都要盖住（点它可以收起面板）。
        Box(
            Modifier
                .fillMaxSize()
                .blurredScrim(.24f, underlay = scrimUnderlay) { panelMotion.scrim.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismiss() },
                ),
        )
        // 输入时采用同一材质的凝实档，保持文字清晰与单次IME避让。
        GlassBottomActionPanel(
            backdrop = backdrop, style = GlassPanelStyle.BottomInput,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = (maxHeight - 24.dp).coerceAtLeast(1.dp))
                .semantics { contentDescription = "评论输入面板" }
                .graphicsLayer { translationY = panelMotion.offsetPx(this) },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (target != null) {
                    Text(
                        "回复 ${target.author?.displayName ?: "同学"}",
                        color = accent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { if (it.text.length <= 2000) draft = it; sendError = null },
                        enabled = signedIn && !sending && !closing,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextPrimary),
                        cursorBrush = SolidColor(accent),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                        keyboardActions = KeyboardActions(),
                        decorationBox = { inner ->
                            Box {
                                if (draft.text.isEmpty()) Text(
                                    if (signedIn) "说点什么…（支持 Markdown / 公式）" else "登录后才能回复",
                                    color = AppColors.TextMuted, fontSize = 13.sp,
                                )
                                inner()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp, max = 132.dp)
                            .onFocusChanged { state ->
                                if (state.isFocused && inputMode == CommentInputMode.Emoji) {
                                    keyboardWasShown = false
                                    inputMode = CommentInputMode.Keyboard
                                }
                            }
                            .focusRequester(focus),
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        enabled = signedIn && draft.text.isNotBlank() && !sending && !closing,
                        onClick = {
                            val text = draft.text.trim()
                            if (text.isEmpty()) return@IconButton
                            sending = true
                            sendError = null
                            sendScope.launch {
                                try {
                                    if (cn.tonglu.app.ui.square.postImageUrls(text).isNotEmpty()) {
                                        cn.tonglu.app.data.community.assertEmojiSendPermission(emojiGateway, sessionId)
                                    }
                                    onSend(text) { error ->
                                        sending = false
                                        sendError = error
                                        if (error == null) {
                                            draft = TextFieldValue()
                                            dismiss()
                                        }
                                    }
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    sending = false
                                    throw e
                                } catch (e: Exception) {
                                    sending = false
                                    sendError = cn.tonglu.app.data.community.emojiError(e)
                                }
                            }
                        },
                    ) {
                        if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                        else Icon(
                            Icons.Outlined.Send, if (localPreview) "本地示例：仅模拟发送失败，不联网" else "发送回复",
                            tint = if (signedIn && draft.text.isNotBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                sendError?.let {
                    Text(it, color = AppColors.Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = signedIn && !sending && !closing, onClick = {
                        if (inputMode == CommentInputMode.Keyboard) {
                            inputMode = CommentInputMode.Emoji
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                        } else {
                            // 重置下降沿历史，避免键盘尚未重新升起时误折叠。
                            keyboardWasShown = false
                            inputMode = CommentInputMode.Keyboard
                            focus.requestFocus()
                            keyboard?.show()
                        }
                    }) { Icon(Icons.Outlined.EmojiEmotions, if (inputMode == CommentInputMode.Emoji) "切回键盘" else "选择emoji") }
                    TextButton(enabled = signedIn && !sending && !closing, onClick = {
                        draft = insertCommentTopic(draft)
                        sendError = null
                    }) { Text("#话题") }
                    Spacer(Modifier.weight(1f))
                    Text("${draft.text.length}/2000", color = AppColors.TextMuted, fontSize = 10.sp)
                }
                if (inputMode == CommentInputMode.Emoji && !imeVisible) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = !sending, onClick = { mediaSource = null }) { Text("文字表情", color = if (mediaSource == null) accent else AppColors.TextSecondary) }
                        listOf("官方" to cn.tonglu.app.data.community.EmojiSource.OFFICIAL,
                            "收藏" to cn.tonglu.app.data.community.EmojiSource.FAVORITES,
                            "我的" to cn.tonglu.app.data.community.EmojiSource.MINE).forEach { (title, source) ->
                            TextButton(enabled = !sending, onClick = { mediaSource = source }) { Text(title, color = if (mediaSource == source) accent else AppColors.TextSecondary) }
                        }
                    }
                    val selectedSource = mediaSource
                    if (selectedSource != null) {
                        cn.tonglu.app.ui.community.EmojiMediaPane(emojiGateway, sessionId, selectedSource, !sending, localPreview) { token ->
                            val next = insertCommentToken(draft, token)
                            if (next == draft) false else { draft = next; sendError = null; true }
                        }
                    } else {
                    Text("Unicode emoji · 点击插入光标位置", fontSize = 11.sp, color = AppColors.TextSecondary)
                    // 开源口径：只收**标准 Unicode 码位**，由系统 emoji 字体渲染 —— 零图片资产、
                    // 零许可负担（码位本身没有版权，字体归系统）。刻意**不**接百度等第三方贴图：
                    // 贴图有版权，热链第三方图片还踩「绝不热链第三方」红线。
                    // 🔴 数量必须够多：只有几行时面板下方会留一大块白区（用户实测反馈）。
                    val emojis = listOf(
                        // 常用表情
                        "😀", "😁", "😂", "🤣", "😊", "😍", "🥰", "😘", "😜", "🤪", "😎", "🤩",
                        "🥳", "😏", "😒", "😔", "🙃", "😬", "😳", "🥺", "😢", "😭", "😤", "😡",
                        "😱", "😴", "🤤", "🥱", "😪", "🤔", "🤗", "😷", "🤒", "🥶", "🥵", "🤯",
                        // 手势
                        "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤘", "🤙", "👋", "🤚", "🖐️", "✋",
                        "🖖", "👊", "✊", "🤛", "🤜", "👏", "🙌", "👐", "🤲", "🤝", "🙏", "✍️",
                        "💪",
                        // 爱心与符号
                        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "💔", "❣️", "💕", "💞",
                        "💓", "💗", "💖", "💘", "💝", "💟", "✨", "⭐", "🌟", "💫", "⚡", "🔥",
                        // 庆祝
                        "🎉", "🎊", "🎈", "🎁", "🎀", "🥂", "🍾", "🎯", "💯", "💥", "👀", "💬",
                        // 动物与自然
                        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮",
                        "🐷", "🐸", "🐵", "🐔", "🐧", "🐦", "🐤", "🦆", "🦉", "🦄", "🐝", "🦋",
                        "🐢", "🐙", "🌸", "🌹", "🌻", "🍀", "🌈", "🌙", "☀️", "🌊", "⛄", "🏔️",
                        // 食物
                        "🍎", "🍌", "🍉", "🍇", "🍓", "🍒", "🍑", "🥭", "🍍", "🥝", "🍅", "🥑",
                        "🌽", "🍞", "🧀", "🍗", "🍳", "🍔", "🍟", "🍕", "🍜", "🍰", "🎂", "🍪",
                        // 物品与出行
                        "☕", "🍵", "🥤", "📚", "📖", "✏️", "📝", "🎧", "🎤", "🎸", "🎮", "🎲",
                        "💼", "🎓", "📌", "💡", "📱", "💻", "⏰", "📸", "🚀", "✈️", "🚗", "🚲",
                    )
                    // 限高 + 竖向滚动：填满面板可用高度（≈6 行），再多滚 —— 不限高会顶出屏幕。
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 288.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 12.dp),
                    ) {
                        emojis.chunked(6).forEach { row ->
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { emoji ->
                                    TextButton(modifier = Modifier.size(48.dp), contentPadding = PaddingValues(0.dp), enabled = signedIn && !sending && !closing, onClick = { draft = insertCommentToken(draft, emoji); sendError = null }) {
                                        Text(emoji, fontSize = 24.sp)
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentBody(body: String, selectable: Boolean = true) {
    if (body.contains('$') || cn.tonglu.app.ui.square.postImageUrls(body).isNotEmpty()) {
        MarkdownBody(body, fontSizeSp = 14, showDocumentTitle = false)
    }
    else if (selectable) SelectionContainer { com.mikepenz.markdown.m3.Markdown(body, modifier = Modifier.fillMaxWidth()) }
    else com.mikepenz.markdown.m3.Markdown(body, modifier = Modifier.fillMaxWidth())
}

/**
 * 评论的溢出菜单（复制 / 举报 / 删除自己的）。
 *
 * 点赞**已经独立成玻璃胶囊**，不再摆在这里 —— 旧版是「点赞 + 溢出菜单」挤在一行右侧，
 * 点赞的数字挤在图标旁边，看着不像酷安那种「正文下面一排胶囊」。
 */
private fun Modifier.staffCommentLongPress(
    onStaffAction: ((PostCommentDto, StaffAction) -> Unit)?,
    open: () -> Unit,
): Modifier = if (onStaffAction == null) this else
    pointerInput(Unit) { detectTapGestures(onLongPress = { open() }) }
        .semantics { onLongClick("评论操作") { open(); true } }

@Composable
private fun HiddenStaffComment(
    comment: PostCommentDto,
    state: AppUiState,
    onAction: (PostCommentDto, String) -> Unit,
    onStaffAction: (PostCommentDto, StaffAction) -> Unit,
) {
    var menu by remember(comment.id) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).staffCommentLongPress(onStaffAction) { menu = true }) { CommentBody(comment.body, selectable = false) }
        CommentMenu(comment, state, onAction, menu, { menu = it }, onStaffAction, staffHidden = true)
    }
}

@Composable
private fun CommentMenu(
    comment: PostCommentDto, state: AppUiState, onAction: (PostCommentDto, String) -> Unit,
    menu: Boolean, setMenu: (Boolean) -> Unit,
    onStaffAction: ((PostCommentDto, StaffAction) -> Unit)?,
    staffHidden: Boolean = false,
) {
    Box {
        IconButton(onClick = { setMenu(true) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Outlined.MoreHoriz, "评论操作", Modifier.size(16.dp)) }
        PopupScrim(menu)
        DropdownMenu(menu, { setMenu(false) }) {
            DropdownMenuItem(text = { Text("复制文字") }, onClick = { setMenu(false); onAction(comment, "copy") })
            // 社团帖的操作沿用社团路由。公开已隐藏评论只保留员工处置及复制。
            val publicComment = state.activePostClubRef == null && !staffHidden
            if (publicComment && state.session?.userId == comment.author?.id) DropdownMenuItem(text = { Text("编辑自己的回复") }, onClick = { setMenu(false); onAction(comment, "edit") })
            if (publicComment && state.session != null) DropdownMenuItem(text = { Text("举报回复") }, onClick = { setMenu(false); onAction(comment, "report") })
            if (publicComment && state.session?.userId == comment.author?.id) DropdownMenuItem(text = { Text("删除自己的回复") }, onClick = { setMenu(false); onAction(comment, "delete") })
            if (onStaffAction != null) {
                val visibilityAction = if (comment.visible == false) StaffAction.Restore else StaffAction.Hide
                listOf(visibilityAction, StaffAction.Delete).forEach { action ->
                    DropdownMenuItem(
                        text = { Text(action.label, color = if (action == StaffAction.Delete) AppColors.Danger else AppColors.TextPrimary) },
                        onClick = { setMenu(false); onStaffAction(comment, action) },
                    )
                }
            }
        }
    }
}

/** 编辑自己的帖子：预填现标题/正文；保存中禁用按钮，失败内容留在框里。 */
@Composable
private fun EditPostDialog(post: PostDetailDto, onDismiss: () -> Unit, onSave: (title: String, body: String, done: (Boolean) -> Unit) -> Unit) {
    var title by remember { mutableStateOf(post.title ?: "") }
    var body by remember { mutableStateOf(post.body) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    OriginAlertDialog(
        onDismissRequest = { onDismiss() }, dismissEnabled = !saving,
        title = { Text("编辑帖子") },
        text = {
            Column {
                OutlinedTextField(title, { title = it; failed = false }, modifier = Modifier.fillMaxWidth(), label = { Text("标题") }, singleLine = true)
                OutlinedTextField(body, { body = it; failed = false }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("正文") }, minLines = 3, maxLines = 8)
                if (failed) Text("保存失败，内容已保留，可以再试一次", color = AppColors.Danger, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { saving = true; onSave(title.trim(), body) { ok ->
            saving = false
            if (ok) closeWith(onDismiss) else failed = true
        } }, enabled = !saving && body.isNotBlank()) { Text(if (saving) "保存中…" else "保存") } },
        dismissButton = { TextButton(onClick = this::dismiss, enabled = !saving) { Text("取消") } },
    )
}

/** 编辑自己的回复：同样预填、失败保留。 */
@Composable
private fun EditCommentDialog(comment: PostCommentDto, onDismiss: () -> Unit, onSave: (body: String, done: (Boolean) -> Unit) -> Unit) {
    var body by remember { mutableStateOf(comment.body) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    OriginAlertDialog(
        onDismissRequest = { onDismiss() }, dismissEnabled = !saving,
        title = { Text("编辑回复") },
        text = {
            Column {
                OutlinedTextField(body, { body = it; failed = false }, modifier = Modifier.fillMaxWidth(), label = { Text("回复内容") }, minLines = 2, maxLines = 8)
                if (failed) Text("保存失败，内容已保留，可以再试一次", color = AppColors.Danger, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { saving = true; onSave(body) { ok ->
            saving = false
            if (ok) closeWith(onDismiss) else failed = true
        } }, enabled = !saving && body.isNotBlank()) { Text(if (saving) "保存中…" else "保存") } },
        dismissButton = { TextButton(onClick = this::dismiss, enabled = !saving) { Text("取消") } },
    )
}

/**
 * ISO8601（服务端 Prisma 序列化出来的 `...Z`）→ 相对时间。
 *
 * 不用 `java.time.Instant`：minSdk 24，那条路要走 desugaring 才安全。
 * 两种 pattern 都试一遍是因为服务端不一定带毫秒。
 *
 * `internal`（原 private）：广场列表卡片现在也要显示时间 —— 同一套口径，
 * 不能列表说「3 分钟前」、详情说「3 分钟以前」。
 */
internal fun relativeIsoTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val millis = parseIso(iso) ?: return iso
    val diff = System.currentTimeMillis() - millis
    return when {
        diff < 0L -> "刚刚"
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        diff < 7 * 86_400_000L -> "${diff / 86_400_000L} 天前"
        else -> java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date(millis))
    }
}

private fun parseIso(iso: String): Long? {
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")
    for (pattern in patterns) {
        val parsed = runCatching {
            java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(iso)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}
