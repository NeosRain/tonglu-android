package cn.tonglu.app.ui.profile

import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.ai.aiAccountSummary
import cn.tonglu.app.ui.ai.AiAccountSettingsDialog
import cn.tonglu.app.ui.mainHeaderFade
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.MainTopBar
import cn.tonglu.app.ui.glass.MainTopBarAction
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import cn.tonglu.app.ui.LegalDocumentRows
import cn.tonglu.app.ui.PageGutter
import cn.tonglu.app.ui.components.SettingsActionRow
import cn.tonglu.app.ui.components.SettingsBlock
import cn.tonglu.app.ui.components.SettingsCardShape
import cn.tonglu.app.ui.components.SettingsGroup
import cn.tonglu.app.ui.components.SettingsRadioRow
import cn.tonglu.app.ui.components.SettingsRow
import cn.tonglu.app.ui.components.SettingsSwitchRow
import cn.tonglu.app.ui.components.SettingsTopBar
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.DarkTopBarBackground
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.topBarScrollPx
import cn.tonglu.app.ui.glass.topEdgeFade
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.ui.OverlayEnter
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.launchClickable
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberOverlayMotionImpl

import cn.tonglu.app.ui.LocalMainNavigationBottomPadding

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.MyLevelDto
import cn.tonglu.app.data.schedule.ScheduleController
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.PersonalBackup
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.noticeForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.ui.graphics.graphicsLayer
import top.yukonga.miuix.kmp.basic.Text

private val Canvas get() = AppColors.Canvas
private val Accent get() = AppColors.Accent
private val Muted get() = AppColors.TextMuted
private val Danger get() = AppColors.Danger

@Composable
internal fun ProfileIcon(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Surface(modifier.size(44.dp), shape = RoundedCornerShape(14.dp), color = color) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun ProfileCategoryPage(
    title: String, onClose: () -> Unit,
    foreground: (@Composable () -> Unit)? = null,
    onDismissForeground: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val motion = rememberOverlayMotionImpl(
        onClose = { OverlayDismissGuard.arm(); onClose() },
        predictive = OverlayMotion.enabledState, selfDrag = true, container = false, takePending = false,
    )
    // Android 14 起预测返回由窗口的 overlayMotion 优先接收，和普通返回共用子页出口。
    val childBack = if (foreground != null) requireNotNull(onDismissForeground) else null
    Dialog(onDismissRequest = { childBack?.invoke() ?: motion.requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().overlayMotion(motion, fade = false, containerColor = AppColors.CanvasOpaque,
            enter = OverlayEnter.Right, onBack = childBack),
            color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
            val dark = GlassTokens.DarkGlass
            val safeTop = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
            val insets = if (dark) WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                else WindowInsets.safeDrawing
            val topInset = if (dark) safeTop.asPaddingValues().calculateTopPadding() + 56.dp else 0.dp
            val listState = rememberLazyListState()
            val header: @Composable () -> Unit = {
                SettingsTopBar(title, onBack = { motion.requestClose() })
            }
            Box(Modifier.fillMaxSize().windowInsetsPadding(insets),
                contentAlignment = Alignment.TopCenter) {
                val backdrop = if (dark && LocalGlassNavigationEnabled.current) rememberLayerBackdrop() else null
                Box(Modifier.fillMaxSize().then(if (backdrop != null)
                    Modifier.topEdgeFade(topInset).layerBackdrop(backdrop).background(AppColors.CanvasOpaque) else Modifier),
                    contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                        if (!dark) header()
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                            state = listState,
                            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = topInset + 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            content()
                        }
                    }
                }
                if (dark) Box(Modifier.fillMaxWidth()) {
                    DarkTopBarBackground(backdrop, { listState.topBarScrollPx() }, Modifier.matchParentSize())
                    Box(Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxWidth()
                        .windowInsetsPadding(safeTop)) { header() }
                }
            }
        }
        if (foreground != null) cn.tonglu.app.ui.TimetableAppearanceInDialogWindow(foreground)
    }
}

internal fun profileBarProgress(scrollPx: Int, coverPx: Int): Float {
    val start = coverPx * 3f / 5f
    return ((scrollPx - start) / (coverPx - start)).coerceIn(0f, 1f)
}

@Composable
internal fun ProfileScreen(
    state: AppUiState,
    studentVerified: Boolean,
    staffUnread: Int,
    myLevel: MyLevelDto?,
    noticeUnread: Int,
    active: Boolean,
    history: ProfileActivityState?,
    onOpenActivityPost: (ProfilePostTarget) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMyBooks: (() -> Unit)?,
    onOpenTopicHistory: () -> Unit,
    onLogin: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onOpenMyLevel: () -> Unit,
    onLoadMyLevel: suspend () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQrLogin: () -> Unit,
    onOpenMyPosts: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLikes: () -> Unit,
    onOpenScores: () -> Unit,
    onCampusVerification: () -> Unit,
    onOpenStaffReview: (() -> Unit)?,
    topInset: Dp = 0.dp,
    backdrop: LayerBackdrop? = null,
) {
    val session = state.session
    val ownProfile = LocalOwnPublicProfile.current
    LaunchedEffect(active, ownProfile) {
        if (active && ownProfile != null) ownProfile.attempt++
    }
    LaunchedEffect(session?.sessionId) {
        if (session != null && myLevel == null) onLoadMyLevel()
    }
    val scroll = rememberScrollState()
    BindMainTopBarScroll { scroll.value.toFloat() }
    val density = LocalDensity.current
    var coverPx by remember(density) { mutableIntStateOf(with(density) { 250.dp.roundToPx() }) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 访客或短历史也能把整张封面滑出视口。
        val minHeight = maxHeight + with(density) { coverPx.toDp() }
        Column(Modifier.fillMaxSize()
            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
            .verticalScroll(scroll).heightIn(min = minHeight)
            .padding(bottom = LocalMainNavigationBottomPadding.current)) {
            ProfileHeader(state, studentVerified, onLogin = onLogin, onEdit = onOpenAccountSettings,
                myLevel = myLevel, onOpenMyLevel = onOpenMyLevel, coverInset = topInset,
                onCoverHeight = { coverPx = it })
            Column(Modifier.padding(horizontal = ProfileCardGutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProfileShortcutGrid(buildList {
                    if (session != null) {
                        add(ProfileShortcut("我的帖子", Icons.AutoMirrored.Rounded.Article, ProfileTint.Posts.color, onOpen = onOpenMyPosts))
                        add(ProfileShortcut("收藏", Icons.Rounded.BookmarkBorder, ProfileTint.Favorites.color, onOpen = onOpenFavorites))
                        add(ProfileShortcut("点赞", Icons.Rounded.FavoriteBorder, ProfileTint.Likes.color, onOpen = onOpenLikes))
                    }
                    add(ProfileShortcut("成绩", Icons.Rounded.Assessment, ProfileTint.Scores.color, onOpen = onOpenScores))
                    if (session != null) {
                        add(ProfileShortcut("校园认证", Icons.Rounded.VerifiedUser, ProfileTint.Campus.color, onOpen = onCampusVerification))
                        onOpenStaffReview?.let {
                            add(ProfileShortcut("审核中心", Icons.Rounded.Gavel, ProfileTint.Review.color,
                                unread = staffUnread, onOpen = it))
                        }
                        add(ProfileShortcut(stringResource(R.string.profile_browsing_history), Icons.Rounded.History,
                            ProfileTint.History.color, onOpen = onOpenHistory))
                        if (onOpenMyBooks != null) {
                            add(ProfileShortcut(stringResource(R.string.profile_my_books), Icons.AutoMirrored.Rounded.MenuBook,
                                ProfileTint.Books.color, onOpen = onOpenMyBooks))
                        }
                    }
                })
                if (history != null) ProfileHistoryCard(history, onOpenHistory, onOpenActivityPost)
                ProfileGroup(glass = true) { ProfileHistoryLink(stringResource(R.string.topic_history_title), onOpenTopicHistory) }
            }
        }
        val target by remember(scroll, density) { derivedStateOf { profileBarProgress(scroll.value, coverPx) } }
        val progress by animateFloatAsState(target, tween(120), label = "profile-bar")
        val foreground = lerp(Color.White, AppColors.TextPrimary, progress)
        val circle = Color.White.copy(alpha = .28f * (1f - progress))
        MainTopBar(backdrop, topInset, Modifier.mainHeaderFade(), progress = progress, actions = {
            if (session != null) {
                ProfileToolbarAction("扫一扫登录电脑", Icons.Rounded.QrCodeScanner, foreground, circle, onOpen = onOpenQrLogin)
            }
            ProfileToolbarAction("我的消息", Icons.Rounded.Notifications, foreground, circle,
                unread = noticeUnread.takeIf { session != null } ?: 0,
                onOpen = if (session != null) onOpenNotices else onLogin)
            ProfileToolbarAction("设置", Icons.Rounded.Settings, foreground, circle, onOpen = onOpenSettings)
        }) {
            Row(Modifier.weight(1f).graphicsLayer { alpha = progress }, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (progress > 0f) {
                    UserAvatar(session?.displayName, session?.avatarUrl, Modifier.size(30.dp))
                    Text(session?.displayName ?: "你好，同学", fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = AppColors.TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ProfileToolbarAction(
    label: String, icon: ImageVector, tint: Color, circle: Color, unread: Int = 0, onOpen: () -> Unit,
) {
    val origin = rememberLaunchSource(label, 20.dp)
    MainTopBarAction(Modifier.background(circle).launchOrigin(origin)
        .clickable(enabled = !OverlayDismissGuard.cooling(), role = Role.Button) { origin.launch(onOpen) }) {
        BadgedBox(badge = { ProfileUnreadBadge(unread) }) {
            Icon(icon, if (unread > 0) "$label，$unread 条未读" else label, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ProfileUnreadBadge(count: Int) {
    if (count > 0) {
        Badge(containerColor = AppColors.Danger, contentColor = AppColors.OnAccent) {
            Text(if (count > 99) "99+" else count.toString(), color = AppColors.OnAccent,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

private data class ProfileShortcut(
    val label: String, val icon: ImageVector, val color: Color, val unread: Int = 0, val onOpen: () -> Unit,
)

@Composable
private fun ProfileShortcutGrid(shortcuts: List<ProfileShortcut>) {
    ProfileGroup(glass = true) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            shortcuts.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { shortcut ->
                        Column(Modifier.weight(1f).launchClickable(shortcut.label, 14.dp, onClick = shortcut.onOpen)
                            .heightIn(min = 48.dp).padding(horizontal = 2.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            BadgedBox(badge = { ProfileUnreadBadge(shortcut.unread) }) {
                                // 快捷格保留 beta.38 原样：灰底+彩色图标（issue #047）。
                                Box(Modifier.size(44.dp).background(AppColors.ChipIdle, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(shortcut.icon, contentDescription = null, tint = shortcut.color,
                                        modifier = Modifier.size(24.dp))
                                }
                            }
                            Text(shortcut.label, color = AppColors.TextPrimary, style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.Center)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ProfileSettingsScreen(
    openUpdate: Boolean,
    onUpdateOpened: () -> Unit,
    state: AppUiState,
    campusIdentity: CampusIdentityDto?,
    onChangeSchool: () -> Unit,
    schedule: ScheduleController,
    onLogin: () -> Unit,
    onClose: () -> Unit,
    onChangePassword: suspend (String, String, String) -> Unit,
    passwordRecovery: PasswordRecovery,
    onAcademicSync: () -> Unit,
    /** 课表/成绩是否跟随账号同步。0.6.47 起缺省 true（用户要求默认开启）。 */
    syncEnabled: Boolean,
    onSyncEnabledChange: (Boolean) -> Unit,
    onLogout: (Boolean) -> Unit,
    onClearSchedule: () -> Unit,
    onCampusVerification: () -> Unit,
    /** 账号设置页（改昵称/换头像、看等级与校园身份）。点头像进来。 */
    onOpenAccountSettings: () -> Unit,
    onOpenCourseNotes: () -> Unit,
    onOpenTrustLevel: () -> Unit,
    onOpenLaboratory: () -> Unit,
    /** 备份导入写回本机之后重新读一遍课表/成绩/学期，否则界面还是旧数据。 */
    onLocalDataRestored: () -> Unit,
    glassNav: Boolean,
    onGlassNavChange: (Boolean) -> Unit,
    /** 预测性返回（从左边缘往右拖时界面跟手走）。关掉只是不要跟手，进出场动画仍在。 */
    predictiveBack: Boolean,
    onPredictiveBackChange: (Boolean) -> Unit,
    /** 首页考试倒计时开关（`docs/plan/54` M2）。关掉后首页不留任何入口，但**不清数据**。 */
    examCountdown: Boolean,
    onExamCountdownChange: (Boolean) -> Unit,
    /** 当前身份键（导出/恢复按它分桶；游客也能导出自己的本机数据）。 */
    ownerKey: String,
    remindEnabled: Boolean,
    onRemindEnabledChange: (Boolean) -> Unit,
    remindLead: Int,
    onRemindLeadChange: (Int) -> Unit,
    onEditPeriods: () -> Unit,
    /**
     * 「恢复导入提示」：把首页那张「从教务导入」提示卡调回可见。
     * 关闭提示是设备级持久化的，用户点过叉之后别处再没有入口能找回它 ——
     * 所以显式给一个（plan/56 §2.2 只认这一条路，不随登录/换号重置）。
     */
    onRestoreImportPrompt: () -> Unit,
) {
    val scheduleState by schedule.state.collectAsStateWithLifecycle()
    var showFeedback by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val nav = rememberSaveable(saver = SettingsNavigation.Saver) { SettingsNavigation() }
    LaunchedEffect(openUpdate) {
        if (openUpdate) {
            nav.close()
            nav.open("应用更新")
            onUpdateOpened()
        }
    }
    var choosingLead by remember { mutableStateOf(false) }
    val session = state.session
    var showPasswordChange by remember(session?.sessionId) { mutableStateOf(false) }
    var passwordOrigin by remember { mutableStateOf<ContainerOrigin?>(null) }
    var passwordChanged by remember(session?.sessionId) { mutableStateOf(false) }
    // 这个 Composable 是独立函数（不在外层那个 scope 的作用域里），导出/导入要用自己的。
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val aiStore = remember { AiAccountStore(context) }
    var aiSummary by remember { mutableStateOf(aiAccountSummary(aiStore.load())) }
    val timetableAppearance = cn.tonglu.app.ui.timetable.LocalTimetableAppearance.current
    val timetableAppearancePage: (@Composable () -> Unit)? = if (nav.timetableAppearance && timetableAppearance != null) {
        {
            val courseColors = remember(scheduleState.courses) { cn.tonglu.app.ui.buildCourseColors(scheduleState.courses) }
            androidx.compose.runtime.CompositionLocalProvider(cn.tonglu.app.ui.LocalCourseColors provides courseColors) {
                cn.tonglu.app.ui.timetable.TimetableAppearanceScreen(
                    timetableAppearance, scheduleState.courses, scheduleState.termStart, scheduleState.currentWeek,
                    onClose = nav::closeTimetableAppearance,
                )
            }
        }
    } else null
    // 从系统选图返回时，外观设置的懒列表项可能已经重建。
    val wallpaperPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) cn.tonglu.app.ui.theme.ThemeWallpaper.save(context, uri)
    }
    var exactAlarmAllowed by remember { mutableStateOf(true) }
    LaunchedEffect(context) {
        exactAlarmAllowed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            cn.tonglu.app.notify.ClassReminder.canScheduleExact(context)
        }
    }
    // 退出登录：**默认不勾选**「同时删除本机课表与成绩」。
    // 🔴 A30 事故（2026-10-10）：这里原本默认 true，一次「没看清就点确认」直接清掉了
    // 本机 20 门课 / 61 条成绩（云端快照完好才没造成永久损失）。
    // 规划 §3.5 明确：普通退出不默认删除本地学业数据，**删除必须由用户明确选择**。
    // 所以默认 false —— 少删一次只是多留一份数据，误删一次就得重新登录拉回。
    var confirmLogout by remember { mutableStateOf(false) }
    var clearScheduleOnLogout by remember { mutableStateOf(false) }
    var confirmClearSchedule by remember { mutableStateOf(false) }
    var confirmAcademicSync by remember { mutableStateOf(false) }

    // ---------------------------------------------------------- 个人数据导出 / 恢复（B6）
    //
    // 设计要点（docs/plan/56 §3.3「我的/备份」）：
    //  1. 导出走系统文件选择器（SAF），App 不申请任何存储权限 —— 文件放哪由用户决定；
    //  2. **白名单**：只带课表 / 成绩 / 阅读 / 作答 / 计划；Cookie、AI Key、登录令牌
    //     明确不带，且在界面上写清楚（用户才敢把它存网盘）；
    //  3. 导入**不覆盖**：本机已有数据就不动（见 PersonalBackup 的保守策略）。
    var backupNotice by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<PersonalBackup.Parsed?>(null) }

    val backupExporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val schedule = cn.tonglu.app.data.ScheduleStore(context, ownerKey)
                    val gson = com.google.gson.Gson()
                    val coursesJson = org.json.JSONArray(gson.toJson(schedule.loadCourses()))
                    val scoresJson = org.json.JSONArray(
                        gson.toJson(cn.tonglu.app.data.ScoreStore(context, ownerKey).load()),
                    )
                    val snap = PersonalBackup.snapshot(
                        context, ownerKey,
                        courses = coursesJson,
                        scores = scoresJson,
                        termStart = schedule.termStart,
                    )
                    val text = PersonalBackup.encode(
                        snap,
                        exportedAt = java.time.Instant.now().toString(),
                        appVersion = cn.tonglu.app.BuildConfig.VERSION_NAME,
                    )
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } ?: throw java.io.IOException("无法创建文件")
                    true
                }.getOrElse { false }
            }
            backupNotice = if (ok) "已导出。文件里没有学校登录信息和 AI 密钥。"
            else "导出失败，请重新选择位置。"
        }
    }

    val backupImporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: return@runCatching null
                    PersonalBackup.decode(text)
                }.getOrNull()
            }
            if (parsed == null) backupNotice = "这个文件读不懂，可能不是瓶盖校区导出的备份。"
            else pendingRestore = parsed
        }
    }
    val motion = rememberOverlayMotionImpl(onClose, OverlayMotion.enabledState,
        selfDrag = false, container = false, takePending = false)
    Surface(Modifier.fillMaxSize().overlayMotion(motion, fade = false, enter = OverlayEnter.Right),
        color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
        ProfileListPage("设置", motion::requestClose) {
            item(key = "account") {
                SettingsGroup("账号") {
                    SettingsRow("账号与数据", session?.let { "已登录 @${it.username}" } ?: "未登录",
                        Icons.Rounded.ManageAccounts, ProfileTint.Account.color) { nav.open("账号与数据") }
                    SettingsRow("校园认证", session?.let { campusIdentity?.summary() ?: "认证状态待查询" },
                        Icons.Rounded.VerifiedUser, ProfileTint.Campus.color, onClick = onCampusVerification)
                    SettingsRow("更换学校", icon = Icons.Rounded.School, tint = ProfileTint.School.color, onClick = onChangeSchool)
                    SettingsRow("信任等级", "当前等级和晋升条件",
                        Icons.Rounded.WorkspacePremium, ProfileTint.Trust.color, onClick = onOpenTrustLevel)
                }
            }
            item(key = "general") {
                SettingsGroup("通用") {
                    SettingsRow("课表与提醒", if (remindEnabled) "提前 $remindLead 分钟提醒" else "课前提醒已关闭",
                        Icons.Rounded.EventNote, ProfileTint.Timetable.color) { nav.open("课表与提醒") }
                    SettingsRow("通知", "状态栏里的实时活动",
                        Icons.Rounded.Notifications, ProfileTint.Notifications.color) { nav.open("通知") }
                    SettingsRow(SettingsNavigation.APPEARANCE, "主题、背景和动画",
                        Icons.Rounded.Palette, ProfileTint.Appearance.color) { nav.open(SettingsNavigation.APPEARANCE) }
                    SettingsRow("我的 AI", aiSummary,
                        Icons.Rounded.AutoAwesome, ProfileTint.Appearance.color) { nav.open("我的 AI") }
                    SettingsRow("存储空间", "已下载的模型、词书和缓存",
                        Icons.Rounded.Storage, ProfileTint.Storage.color) { nav.open("存储空间") }
                    SettingsRow("实验室", "还在测试的功能",
                        Icons.Rounded.Science, ProfileTint.Lab.color, onClick = onOpenLaboratory)
                }
            }
            item(key = "about") {
                SettingsGroup("关于", footer = "本应用由学生自主开发，与任何学校及教育部门无隶属关系。") {
                    SettingsRow("应用更新", "当前版本 ${cn.tonglu.app.BuildConfig.VERSION_NAME}",
                        Icons.Rounded.SystemUpdate, ProfileTint.Update.color) { nav.open("应用更新") }
                    SettingsRow("反馈与建议", icon = Icons.Rounded.Feedback, tint = ProfileTint.Feedback.color) { showFeedback = true }
                    LegalDocumentRows()
                }
            }
        }
    }

    nav.page?.let { page ->
        if (page == "我的 AI") {
            AiAccountSettingsDialog(aiStore, aiStore.load(),
                onSaved = { aiSummary = aiAccountSummary(it) },
                onDismiss = nav::close)
            return@let
        }
        if (page == "存储空间") {
            StorageSpaceScreen(
                onClose = nav::close,
                onOpenNotes = { nav.close(); onOpenCourseNotes() },
            )
            return@let
        }
        ProfileCategoryPage(page, onClose = nav::close,
            foreground = timetableAppearancePage, onDismissForeground = nav::closeTimetableAppearance) {
            when (page) {
                "通知" -> item {
                    var settings by remember { mutableStateOf(cn.tonglu.app.notify.IslandSettings.read(context)) }
                    fun update(value: cn.tonglu.app.notify.IslandSettings) { settings = value; value.save(context) }
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        SettingsGroup("状态栏") {
                            SettingsSwitchRow("实时活动", "在状态栏显示正在进行的课程、计时和交易，部分手机支持",
                                checked = settings.enabled) { update(settings.copy(enabled = it)) }
                        }
                        if (settings.enabled) SettingsGroup("显示哪些活动") {
                            cn.tonglu.app.notify.IslandScene.entries.forEach { scene ->
                                if (scene == cn.tonglu.app.notify.IslandScene.AppUpdate &&
                                    !cn.tonglu.app.data.update.allowsInAppUpdates()) return@forEach
                                SettingsSwitchRow(scene.label, checked = settings.allows(scene)) { checked ->
                                    update(settings.copy(disabled = if (checked) settings.disabled - scene else settings.disabled + scene))
                                }
                            }
                        }
                    }
                }
                "课表与提醒" -> {
                    item {
                        // 关掉考试倒计时只是首页不显示，已加入的备考一条都不删。
                        SettingsGroup("首页") {
                            SettingsSwitchRow("考试倒计时", "关掉后考试仍保留在考试日历",
                                checked = examCountdown, onCheckedChange = onExamCountdownChange)
                            SettingsRow("重新显示「开始使用」", onClick = onRestoreImportPrompt)
                        }
                    }
                    item {
                        val empty = scheduleState.courses.isEmpty()
                        SettingsGroup("课表") {
                            SettingsRow("作息时间表", (if (PeriodTable.isCustom()) "已自定义 · " else "") +
                                "共 ${PeriodTable.maxPeriod()} 节，第一节 ${PeriodTable.slot(1)?.start ?: "--:--"}", onClick = onEditPeriods)
                            SettingsRow("清空课表", if (empty) "本机没有课表" else "删除本机全部课程",
                                danger = !empty, enabled = !empty) { confirmClearSchedule = true }
                        }
                    }
                    item {
                        SettingsGroup("上课提醒") {
                            SettingsSwitchRow("课前提醒", checked = remindEnabled, onCheckedChange = onRemindEnabledChange)
                            if (remindEnabled && !exactAlarmAllowed) SettingsRow("允许准时提醒",
                                "系统还没允许「闹钟和提醒」，通知可能晚几分钟") {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                data = android.net.Uri.parse("package:${context.packageName}")
                                            },
                                        )
                                    }.onFailure {
                                        android.widget.Toast.makeText(context, "无法打开授权页，请在系统设置中允许闹钟和提醒。",
                                            android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            if (remindEnabled) SettingsRow("提前时间", value = "$remindLead 分钟") { choosingLead = true }
                            SettingsRow("发送测试通知") {
                                runCatching {
                                    cn.tonglu.app.notify.ClassReminder.show(
                                        context,
                                        cn.tonglu.app.notify.ClassAlarm(
                                            fireAt = System.currentTimeMillis(),
                                            courseName = "高等数学（测试）",
                                            location = "文萃楼 402",
                                            teacher = null,
                                            startText = "18:00",
                                            endText = "19:40",
                                            leadMinutes = 20,
                                        ),
                                    )
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "测试通知发送失败，请检查系统通知权限。",
                                        android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                }
                SettingsNavigation.APPEARANCE -> {
                    item { cn.tonglu.app.ui.theme.AppearancePreview() }
                    item {
                        SettingsGroup("主题") {
                            SettingsBlock { ThemeModePicker() }
                            SettingsBlock { cn.tonglu.app.ui.theme.AccentPicker() }
                            SettingsBlock { cn.tonglu.app.ui.theme.ProfileCoverPicker() }
                        }
                    }
                    item {
                        SettingsGroup("背景") {
                            SettingsBlock { cn.tonglu.app.ui.theme.WallpaperSettings { wallpaperPicker.launch("image/*") } }
                            SettingsRow("课表外观", "课表的背景、颜色和格子", onClick = nav::openTimetableAppearance)
                        }
                    }
                    item {
                        SettingsGroup("动画与效果") {
                            SettingsSwitchRow("液态玻璃界面", "顶栏、底栏和弹窗使用玻璃效果，部分手机支持",
                                checked = glassNav, onCheckedChange = onGlassNavChange)
                            SettingsSwitchRow("跟手返回", "从屏幕左边缘往右拖时，页面跟着手指走",
                                checked = predictiveBack, onCheckedChange = onPredictiveBackChange)
                            cn.tonglu.app.ui.startup.StartupSettingsRows(
                                session?.userId?.takeIf { it.isNotBlank() }
                                    ?: session?.username?.takeIf { it.isNotBlank() }
                                    ?: cn.tonglu.app.data.SessionStore.LOCAL_OWNER,
                            )
                        }
                    }
                }
                "账号与数据" -> {
                    if (session != null) item {
                        val source = rememberLaunchSource("change-password", 20.dp, AppColors.SurfaceOpaque)
                        SettingsGroup("账号") {
                            SettingsRow("个人资料", "头像、昵称和邮箱", launchKey = "account-settings", onClick = onOpenAccountSettings)
                            Box(Modifier.launchOrigin(source)) {
                                SettingsRow("修改密码", if (passwordChanged) "密码已修改，其他设备已退出登录" else null) {
                                    passwordOrigin = source.capture()
                                    passwordChanged = false
                                    showPasswordChange = true
                                }
                            }
                        }
                    }
                    if (session != null) item {
                        val syncStatus = scheduleState.academicSyncStatus.takeIf {
                            scheduleState.academicSyncSessionId == session.sessionId
                        }
                        SettingsGroup("同步", footer = "只同步课表、成绩和学期设置，学校的登录信息不会上传。") {
                            SettingsSwitchRow("课表与成绩同步", "换手机时自动恢复",
                                checked = syncEnabled, onCheckedChange = onSyncEnabledChange)
                            // 关着同步时不能点：要同步就先开开关，语义才唯一。
                            SettingsRow("立即同步", when {
                                !syncEnabled -> "先打开上面的开关"
                                state.busy -> "正在同步…"
                                else -> syncStatus ?: "这次登录后还没有同步过"
                            }, enabled = !state.busy && syncEnabled) { confirmAcademicSync = true }
                        }
                    }
                    item {
                        SettingsGroup("备份", footer = backupNotice ?: "备份里没有学校登录信息、AI 密钥和账号登录状态。") {
                            SettingsRow("导出备份", "课表、成绩、阅读、做题和计划") {
                                backupExporter.launch("tonglu-backup-${java.time.LocalDate.now()}.json")
                            }
                            SettingsRow("导入备份", "只补本机没有的数据，不会覆盖") {
                                backupImporter.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        }
                    }
                    item {
                        SettingsGroup {
                            if (state.session == null) SettingsActionRow("登录 / 注册", onClick = onLogin)
                            else SettingsActionRow("退出登录", danger = true) { confirmLogout = true }
                        }
                    }
                }
                "应用更新" -> item { cn.tonglu.app.ui.update.UpdateSettingsCard() }
            }
        }
    }

    if (choosingLead) OriginAlertDialog(
        onDismissRequest = { OverlayDismissGuard.arm(); choosingLead = false },
        title = { Text("提前多久提醒") },
        text = {
            Column {
                listOf(5, 10, 15, 20, 30, 45).forEach { lead ->
                    SettingsRadioRow("$lead 分钟", selected = remindLead == lead) {
                        closeWith { OverlayDismissGuard.arm(); choosingLead = false; onRemindLeadChange(lead) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )

    // 确认框及反馈层在分类窗口之后创建，保持在全屏子页上方。
    if (session != null && showPasswordChange) ChangePasswordDialog(
        origin = passwordOrigin,
        onChangePassword = { old, new -> onChangePassword(session.sessionId, old, new) },
        onSuccess = { passwordChanged = true },
        recovery = passwordRecovery,
        onClose = { showPasswordChange = false; passwordOrigin = null },
    )
    if (showFeedback) FeedbackDialog(onClose = { OverlayDismissGuard.arm(); showFeedback = false })
    if (confirmAcademicSync) OriginAlertDialog(onDismissRequest = { OverlayDismissGuard.arm(); confirmAcademicSync = false },
        title = { Text("立即同步课表与成绩") },
        text = { Text("会把本机和云端的记录合并。同一门课两边都改过时，保留本机的。") },
        confirmButton = { TextButton(onClick = { closeWith { OverlayDismissGuard.arm(); confirmAcademicSync = false; onAcademicSync() } }) { Text("开始同步") } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } })

    // 清空课表：不可撤销，问一次
    // 导入备份：先让用户看清「这份文件带了哪几类」，再执行（不覆盖本机）
    pendingRestore?.let { parsed ->
        val sections = parsed.presentSections()
        OriginAlertDialog(
            onDismissRequest = { OverlayDismissGuard.arm(); pendingRestore = null },
            title = { Text("导入这份备份？") },
            text = {
                Column {
                    Text(
                        if (sections.isEmpty()) "这份文件里没有可导入的数据。"
                        else "文件里带有：${sections.joinToString("、")}。",
                    )
                    Text(
                        "只补本机没有的数据，不会覆盖现有记录。",
                        color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = sections.isNotEmpty(),
                    onClick = {
                        closeWith {
                            OverlayDismissGuard.arm()
                            pendingRestore = null
                            scope.launch {
                                val results = withContext(Dispatchers.IO) {
                                    // 备份声明了几类就恢复几类 —— 以前只做作答与计划，
                                    // 界面却写着「文件里带有：课表、成绩…」，点了等于什么都没导入。
                                    PersonalBackup.restoreAll(context, ownerKey, parsed)
                                }
                                // 课表/成绩/学期写回本机后要重新读一遍，否则界面还是旧数据
                                onLocalDataRestored()
                                val restored = results.filter { it.outcome == PersonalBackup.RestoreOutcome.RESTORED }
                                val skipped = results.filter { it.outcome == PersonalBackup.RestoreOutcome.SKIPPED_NON_EMPTY }
                                // 坏段必须单独点出来：只报「已导入 X」会让用户以为整份都进来了，
                                // 而 FINDINGS #4 要求「不得无提示丢失」。
                                val failed = results.filter { it.outcome == PersonalBackup.RestoreOutcome.INVALID }
                                backupNotice = listOf(
                                    if (restored.isNotEmpty())
                                        "已导入：" + restored.joinToString("、") { "${it.section} ${it.count} 条" }
                                    else "",
                                    if (skipped.isNotEmpty())
                                        (if (restored.isNotEmpty()) "（" else "") +
                                            skipped.joinToString("、") { it.section } +
                                            (if (restored.isNotEmpty()) "）" else "") + "本机已有，未动"
                                    else "",
                                    if (failed.isNotEmpty())
                                        failed.joinToString("、") { it.section } + "这一段读不出来，没有导入"
                                    else "",
                                ).filter { it.isNotBlank() }.joinToString("；")
                                    .ifBlank { "这份文件里没有可导入的数据。" }
                            }
                        }
                    },
                ) { Text("导入") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
        )
    }

    if (confirmClearSchedule) {
        OriginAlertDialog(
            onDismissRequest = { OverlayDismissGuard.arm(); confirmClearSchedule = false },
            title = { Text("清空本机课表？") },
            text = {
                Column {
                    Text("将删除本机全部 ${scheduleState.courses.size} 门课程，不影响教务系统。此操作不可撤销。")
                    Text(
                        "导入记录与上课提醒会一起清掉。",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        OverlayDismissGuard.arm()
                        confirmClearSchedule = false
                        onClearSchedule()
                    }
                }) { Text("清空", color = Danger) }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
        )
    }

    // 退出登录：默认**不**删课表（A30）—— 删除必须由用户明确勾选
    if (confirmLogout) {
        OriginAlertDialog(
            onDismissRequest = { OverlayDismissGuard.arm(); confirmLogout = false },
            title = { Text("退出登录？") },
            text = {
                Column {
                    Text("退出后需要重新登录才能同步账号数据。")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clickable { clearScheduleOnLogout = !clearScheduleOnLogout },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = clearScheduleOnLogout,
                            onCheckedChange = { clearScheduleOnLogout = it },
                        )
                        Column(Modifier.padding(start = 4.dp)) {
                            Text("同时删除本机全部课表与成绩", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "换账号时建议勾选，免得下一位同学看到上一个人的数据",
                                color = Muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    if (!clearScheduleOnLogout) {
                        Text(
                            "不勾选则保留，下次登录同一账号可以直接用。",
                            color = Muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        OverlayDismissGuard.arm()
                        confirmLogout = false
                        onLogout(clearScheduleOnLogout)
                    }
                }) { Text("退出登录") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
        )
    }
}

/** A single neutral grouped surface, with no inherited brown/grey card tint. */
@Composable
internal fun ProfileCard(
    modifier: Modifier = Modifier,
    insideMargin: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = SettingsCardShape,
        color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
        Column(Modifier.padding(insideMargin), content = content)
    }
}
