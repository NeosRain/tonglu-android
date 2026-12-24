package cn.tonglu.app.ui

import cn.tonglu.app.data.school.defaultCommunityScope
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolFeatureAvailability
import cn.tonglu.app.data.school.SchoolRequestReceipt
import cn.tonglu.app.data.school.SubmitSchoolRequest
import cn.tonglu.app.data.school.usesLiaodongData
import cn.tonglu.app.data.school.hasCampusSites
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolFeaturePage
import cn.tonglu.app.ui.school.SchoolOverlays
import cn.tonglu.app.ui.school.SchoolRequestScreen
import cn.tonglu.app.ui.school.rememberSchoolNavigation

import cn.tonglu.app.ui.profile.AccountSettingsScreen
import cn.tonglu.app.ui.profile.MyLevelScreen
import cn.tonglu.app.ui.profile.NoticesScreen
import cn.tonglu.app.ui.profile.ProfileActivityKind
import cn.tonglu.app.ui.profile.ProfileActivityPage
import cn.tonglu.app.ui.profile.ProfileScreen
import cn.tonglu.app.ui.profile.ProfileSettingsScreen
import cn.tonglu.app.ui.profile.ProfileTopicHistory
import cn.tonglu.app.ui.profile.rememberProfileActivity
import cn.tonglu.app.ui.profile.ProfilePostTarget
import cn.tonglu.app.notify.IslandActivities
import cn.tonglu.app.notify.IslandOpenRequest
import cn.tonglu.app.notify.NotificationAskDialog
import cn.tonglu.app.notify.UpdateOpenRequest
import cn.tonglu.app.notify.notificationsGranted
import cn.tonglu.app.notify.shouldAskNotificationPermission
import cn.tonglu.app.data.update.AppUpdates
import cn.tonglu.app.notify.ClassReminder
import cn.tonglu.app.notify.DeadlineReminder
import cn.tonglu.app.data.books.BookTradeActivities
import cn.tonglu.app.data.books.CourierActivities
import cn.tonglu.app.ui.notifications.NotificationCenter
import cn.tonglu.app.ui.notifications.rememberNotificationInbox
import cn.tonglu.app.ui.profile.StaffReviewScreen
import cn.tonglu.app.data.canReviewCommunity
import cn.tonglu.app.R
import cn.tonglu.app.ui.community.rememberCommunityResource
import cn.tonglu.app.ui.profile.PublicProfileNavigation
import cn.tonglu.app.ui.home.HomeWidgetEditBar
import cn.tonglu.app.ui.home.HomeScreen
import cn.tonglu.app.ui.home.homeCommunityHighlights
import cn.tonglu.app.ui.learning.CourseNotesPicker
import cn.tonglu.app.ui.nav.MainTab
import cn.tonglu.app.ui.nav.mainPageKey
import cn.tonglu.app.ui.nav.restoreMainTab
import cn.tonglu.app.ui.nav.settleOnRelease
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.diary.DiaryOpenRequest
import cn.tonglu.app.data.diary.DiaryReminderKind
import cn.tonglu.app.data.diary.DiaryReminders
import cn.tonglu.app.data.diary.DiaryStore
import cn.tonglu.app.ui.diary.DiaryNavigation
import cn.tonglu.app.ui.diary.DiaryPage
import cn.tonglu.app.ui.diary.rememberDiaryState
import cn.tonglu.app.ui.learning.LearningScreen
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.ui.learning.CourseBankScreen
import cn.tonglu.app.ui.learning.CourseUpload
import cn.tonglu.app.ui.learning.QuizFloor
import cn.tonglu.app.ui.learning.QuizReturnAction
import cn.tonglu.app.ui.learning.quizReturnAction
import cn.tonglu.app.ui.learning.HomeFloorSheet
import cn.tonglu.app.ui.learning.HomeFloorState
import cn.tonglu.app.ui.learning.homeFloorPaper
import cn.tonglu.app.ui.map.CampusMapScreen
import cn.tonglu.app.ui.focus.PomodoroUi
import cn.tonglu.app.ui.tools.AllToolsScreen
import cn.tonglu.app.ui.classroom.ClassroomScreen
import cn.tonglu.app.ui.tools.CampusWebsitesScreen
import cn.tonglu.app.ui.tools.ToolDestination
import cn.tonglu.app.ui.tools.ToolEntry
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.geometry.Rect

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldDefaults
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.books.BooksRepository
import cn.tonglu.app.BuildConfig
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.CreateCourseRequest
import cn.tonglu.app.data.HomePromptStore
import cn.tonglu.app.data.ImportPromptStatus
import cn.tonglu.app.data.PersonalBackup
import cn.tonglu.app.data.listening.LearningPacks
import cn.tonglu.app.data.listening.ListeningLibrary
import cn.tonglu.app.data.listening.PackStage
import cn.tonglu.app.data.ScheduleBoard
import cn.tonglu.app.data.CampusServices
import cn.tonglu.app.data.AgriculturalBankPayment
import cn.tonglu.app.data.Holidays
import cn.tonglu.app.data.ScoreBoard
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.data.WeekSpec
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.ui.books.BooksAccess
import cn.tonglu.app.ui.books.BooksAction
import cn.tonglu.app.ui.books.BooksEntry
import cn.tonglu.app.ui.books.BooksHome
import cn.tonglu.app.ui.books.BooksHost
import cn.tonglu.app.ui.books.LocalBooksAccess
import cn.tonglu.app.ui.glass.MainTopBarHeight
import cn.tonglu.app.ui.glass.MainPageMaxWidth
import cn.tonglu.app.ui.glass.MainPageWidthScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import cn.tonglu.app.ui.glass.MainSearchBar
import cn.tonglu.app.ui.glass.MainSearchMode
import cn.tonglu.app.ui.glass.SearchScopeButton
import cn.tonglu.app.ui.glass.AppSurfaceCapsule
import cn.tonglu.app.ui.glass.appSurface
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import cn.tonglu.app.ui.glass.GlassBottomTokens
import cn.tonglu.app.ui.glass.LiquidBottomTabs
import cn.tonglu.app.ui.glass.LiquidBottomTab
import cn.tonglu.app.ui.glass.rememberBarAutoHide
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.LocalGlassScrimEnabled
import cn.tonglu.app.ui.glass.LocalScrimUnderlay
import cn.tonglu.app.ui.glass.LocalPopupScrimUnderlay
import cn.tonglu.app.ui.glass.ScrimUnderlay
import cn.tonglu.app.ui.glass.blurScrimUnderlay
import cn.tonglu.app.ui.glass.LocalMainTopBarScroll
import cn.tonglu.app.ui.glass.MainTopBarScroll
import cn.tonglu.app.ui.glass.NAVIGATION_GLASS_PREF_KEY
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.glass.canUseLiquidTabs
import cn.tonglu.app.ui.theme.ThemeCanvas
import cn.tonglu.app.ui.glass.darkNavigationBorder
import cn.tonglu.app.ui.glass.navigationTabSpring
import cn.tonglu.app.ui.glass.readNavigationGlassPreference
import cn.tonglu.app.ui.competition.CompetitionScreen
import cn.tonglu.app.ui.exam.ExamCalendarScreen
import cn.tonglu.app.ui.exam.ExamDetailSheet
import cn.tonglu.app.ui.exam.ExamLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import cn.tonglu.app.ui.home.mainBarSource
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberLiquidLayerBackdrop
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule

/** 保留全部主标签页，跨标签切换时避免重建目标页（`docs/regression/U5.md`）。 */
private const val BEYOND_PAGES = 3

// 下面这几个原来都是**写死的浅色**，深色主题一开就割裂（卡片黑了、页面底还是浅灰）。
// 现在统一转发到 AppColors 的语义色；`get()`（不是 `@Composable get()`）是刻意的 ——
// 读的是 Compose 状态，在 composable 里读会自动重组，但**非 composable 处也能读**（如 draw 回调）。
private val Canvas: Color get() = AppColors.Canvas
private val Accent: Color get() = AppColors.Accent
private val NavAccent: Color get() = AppColors.Accent
/** 删除类操作用色。跟「有未读」共用一个红，避免页面里出现两种红。 */
private val Danger: Color get() = AppColors.Danger
private val NavInactive: Color get() = AppColors.NavInactive
private val NavInk: Color get() = AppColors.TextPrimary
private val Muted: Color get() = AppColors.TextMuted

@Composable
internal fun TongluApp(
    viewModel: AppViewModel = viewModel(),
    diaryRequest: DiaryOpenRequest? = null,
    onDiaryRequestHandled: () -> Unit = {},
    onDiaryWriteVisible: (Boolean) -> Unit = {},
    /** App Links / `taimilin://` 带进来的帖子 id（已在 MainActivity 用 parsePostId 校验过）。 */
    postLinkId: String? = null,
    onPostLinkHandled: () -> Unit = {},
    updateRequest: UpdateOpenRequest? = null,
    onUpdateHandled: () -> Unit = {},
    islandRequest: IslandOpenRequest? = null,
    onIslandLinkHandled: () -> Unit = {},
    onStartupSettled: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settingsPrefs = remember { context.getSharedPreferences("tonglu_settings", android.content.Context.MODE_PRIVATE) }
    val timetableAppearance = remember(context) { cn.tonglu.app.ui.timetable.TimetableAppearanceState(context) }
    timetableAppearance.LoadPhoto()
    var glassNavSetting by remember { mutableStateOf(readNavigationGlassPreference(settingsPrefs::getBoolean)) }
    val wallpaperActive = ThemeCanvas.wallpaperActive
    val useGlassNav = remember(glassNavSetting, wallpaperActive) {
        canUseNavigationGlass(glassNavSetting, Build.VERSION.SDK_INT, wallpaperActive) { isRuntimeShaderSupported() }
    }
    val liquidTabsEnabled = remember(glassNavSetting, useGlassNav) {
        useGlassNav || canUseLiquidTabs(glassNavSetting, Build.VERSION.SDK_INT) { isRuntimeShaderSupported() }
    }
    val startupState by viewModel.state.collectAsStateWithLifecycle()
    val launchOwner by viewModel.launchOwner.collectAsStateWithLifecycle()
    val schoolIdentity by viewModel.identity.state.collectAsStateWithLifecycle()
    val schools = rememberSchoolNavigation(viewModel, startupState.session, schoolIdentity.campusIdentity, startupState.ready)
    val currentSchoolId = schools.school?.id
    LaunchedEffect(startupState.session?.sessionId, schools.assignmentReady, currentSchoolId) {
        if (startupState.session != null && schools.assignmentReady) withContext(Dispatchers.IO) {
            cn.tonglu.app.data.competition.CompetitionSubscriptionStore.get(context).selectSchool(currentSchoolId)
        }
    }
    val booksSession = startupState.session?.sessionId
    val booksRepository = remember(viewModel, booksSession) { booksSession?.let { BooksRepository(viewModel, it) } }
    var booksEntry by remember(booksSession) { mutableStateOf<BooksEntry?>(null) }
    var booksRevision by remember(booksSession) { mutableIntStateOf(0) }
    val booksAccess = remember(booksRepository, booksRevision) {
        BooksAccess(booksRepository, booksRevision) { booksEntry = it }
    }
    val startupOwner = if (!startupState.ready) null else
        startupState.session?.userId?.takeIf { it.isNotBlank() }
            ?: startupState.session?.username?.takeIf { it.isNotBlank() }
            ?: cn.tonglu.app.data.SessionStore.LOCAL_OWNER
    LaunchedEffect(startupOwner) {
        if (startupOwner != null) DiaryReminders.scheduleAsync(context)
    }
    LifecycleResumeEffect(startupOwner) {
        if (startupOwner != null) {
            IslandActivities.run { ClassReminder.refreshIsland(context) }
            IslandActivities.run { DeadlineReminder.refreshIsland(context) }
            IslandActivities.run { IslandActivities.refreshExam(context) }
        }
        onPauseOrDispose { }
    }
    LaunchedEffect(startupState.ready, booksSession) {
        if (startupState.ready) IslandActivities.guarded {
            BookTradeActivities.refresh(context, booksRepository)
            CourierActivities.refresh(context, booksRepository)
        }
    }
    val currentIdentity by rememberUpdatedState(schoolIdentity.campusIdentity)
    val currentSession by rememberUpdatedState(startupState.session)
    val publishGate = remember { PublishGate { publishBlock(currentSession, currentIdentity) } }
    val scrimUnderlay = remember { ScrimUnderlay() }
    cn.tonglu.app.ui.startup.LaunchAnimationHost(
        ready = startupState.ready, owner = launchOwner, onSettled = onStartupSettled,
    ) {
        CompositionLocalProvider(
            LocalGlassNavigationEnabled provides useGlassNav,
            LocalLiquidTabsEnabled provides liquidTabsEnabled,
        LocalMainHeaderFades provides remember { MainHeaderFades() },
            LocalGlassScrimEnabled provides (glassNavSetting && wallpaperActive),
            LocalScrimUnderlay provides scrimUnderlay,
            LocalBooksAccess provides booksAccess,
            LocalSchoolNavigation provides schools,
            LocalPublishGate provides publishGate,
            cn.tonglu.app.ui.timetable.LocalTimetableAppearance provides timetableAppearance,
        ) {
            PublicProfileNavigation(viewModel, startupState.session) {
                TongluAppContent(
                    viewModel, glassNavSetting, diaryRequest, onDiaryRequestHandled, onDiaryWriteVisible,
                    postLinkId = postLinkId,
                    onPostLinkHandled = onPostLinkHandled,
                    updateRequest = updateRequest,
                    onUpdateHandled = onUpdateHandled,
                    islandRequest = islandRequest,
                    onIslandLinkHandled = onIslandLinkHandled,
                    booksEntry = booksEntry,
                    onCloseBooks = { booksEntry = null },
                    onBooksChanged = { booksRevision++ },
                    onGlassNavChange = { enabled ->
                        glassNavSetting = enabled
                        settingsPrefs.edit().putBoolean(NAVIGATION_GLASS_PREF_KEY, enabled).apply()
                    },
                )
            }
        }
    }
    CompositionLocalProvider(LocalGlassScrimEnabled provides (glassNavSetting && wallpaperActive)) {
        cn.tonglu.app.ui.focus.PomodoroHost(startupOwner)
    }
}

@Composable
private fun TongluAppContent(
    viewModel: AppViewModel,
    glassNavSetting: Boolean,
    diaryRequest: DiaryOpenRequest?,
    onDiaryRequestHandled: () -> Unit,
    onDiaryWriteVisible: (Boolean) -> Unit,
    postLinkId: String?,
    onPostLinkHandled: () -> Unit,
    updateRequest: UpdateOpenRequest?,
    onUpdateHandled: () -> Unit,
    islandRequest: IslandOpenRequest?,
    onIslandLinkHandled: () -> Unit,
    booksEntry: BooksEntry?,
    onCloseBooks: () -> Unit,
    onBooksChanged: () -> Unit,
    onGlassNavChange: (Boolean) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notices = viewModel.notices
    val noticeState by notices.state.collectAsStateWithLifecycle()
    val staff = viewModel.staff
    val staffState by staff.state.collectAsStateWithLifecycle()
    val identityState by viewModel.identity.state.collectAsStateWithLifecycle()
    val schools = LocalSchoolNavigation.current
    val schedule = viewModel.schedule
    val booksAccess = LocalBooksAccess.current
    var showProfileSettings by rememberSaveable { mutableStateOf(false) }
    var fromUpdate by rememberSaveable { mutableStateOf(false) }
    if (updateRequest == null && !fromUpdate) cn.tonglu.app.ui.update.AppUpdateHost()
    if (updateRequest != null && state.session == null && !state.previewMode) {
        LaunchedEffect(updateRequest) { viewModel.enterPreview() }
    }
    var showTrustLevel by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.error, state.notice, state.session) {
        val message = state.error ?: state.notice
        if ((state.session != null || state.previewMode) && !message.isNullOrBlank()) {
            snackbar.showSnackbar(message)
            viewModel.dismissMessages()
        }
    }

    if (state.session == null && !state.previewMode) {
        ThemeSystemBars()
        LaunchedEffect(Unit) { onDiaryWriteVisible(false) }
        EmailLoginScreen(
            state,
            onSubmit = { form ->
                viewModel.authenticate(
                    username = form.identifier, password = form.password, displayName = form.displayName,
                    register = form.register, acceptedTerms = form.acceptedTerms,
                    emailCode = form.emailCode, newUsername = form.newUsername,
                )
            },
            onCheckUsername = viewModel::checkUsername,
            onPreview = viewModel::enterPreview,
            onCaptcha = viewModel::registrationCaptcha,
            onSlider = viewModel::registrationSlider,
            onSendCode = viewModel::sendRegistrationCode,
            onSendResetCode = viewModel::sendPasswordResetCode,
            onResetPassword = viewModel::resetPassword,
            // 返回键退回主界面 —— 少了这一步，BACK 会直接把 App 退到桌面（S57）
            onBack = viewModel::backFromLogin,
        )
        return
    }

    // 老用户的改名引导。放在这里（而不是登录页里）的原因：**它不阻塞登录** ——
    // 人已经进主界面了，关掉这个弹窗照样能用；下次登录/续期还会再弹，
    // 直到用户要么改名、要么明确点「保留当前用户名」。
    state.usernamePrompt?.let { prompt ->
        UsernamePromptDialog(
            state = prompt,
            onCheck = viewModel::checkUsernameAvailability,
            onSubmit = viewModel::submitUsername,
            onKeep = { viewModel.dismissUsernamePrompt(persist = true) },
            onDismiss = { viewModel.dismissUsernamePrompt(persist = false) },
        )
    }

    // 帖子深链（App Links / taimilin://）：
    // - postLinkId 来自 MainActivity，已在那边用 parsePostId 校验过；
    // - 真正打开仍走社区层现成的 `openPost + detailPostId`（和用户点卡片同一条路），
    //   这样登录引导、未登录预览、返回栈都沿用现有逻辑；
    // - 未登录时这段组合还没执行（上面已提前 return 到登录页），登录后 effect 再触发。
    var deepLinkPostId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(postLinkId) {
        val id = postLinkId ?: return@LaunchedEffect
        deepLinkPostId = id
        onPostLinkHandled()
    }
    val tabs = MainTab.entries
    // 登录页会拆掉主界面子树，从 ViewModel 恢复上次停留的标签。
    var selectedDestination by rememberSaveable { mutableStateOf(state.lastMainTab) }
    // 标签页固定，不要包 key(tabs)：枚举列表的哈希每次启动都变，进程重建后页内 rememberSaveable 全部对不上（issue #148）。
    val startTab = restoreMainTab(selectedDestination, communityAvailable = true)
    val mainPager = rememberPagerState(initialPage = tabs.indexOf(startTab), pageCount = { tabs.size })
    val selectedTab = mainPager.currentPage
    val currentTab = tabs[selectedTab]
    var communityLayerVisible by remember { mutableStateOf(false) }
    val communityInDetail = currentTab == MainTab.Community && communityLayerVisible
    val appGlass = currentTab != MainTab.Books
    var editingHomeWidgets by rememberSaveable { mutableStateOf(false) }
    var homeWidgetShopOpen by rememberSaveable { mutableStateOf(false) }
    val widgetFocus = androidx.compose.ui.platform.LocalFocusManager.current
    val setWidgetEditing: (Boolean) -> Unit = {
        if (it) widgetFocus.clearFocus()
        editingHomeWidgets = it
    }
    LaunchedEffect(currentTab) {
        if (currentTab != MainTab.Home) {
            editingHomeWidgets = false
            homeWidgetShopOpen = false
        }
    }
    var showGlobalSearch by remember(state.session?.sessionId) { mutableStateOf(false) }
    var timetableCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    var communitySearch by rememberSaveable { mutableStateOf("") }
    var toolsAiQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showCourseDialog by rememberSaveable { mutableStateOf(false) }
    var editingCourse by rememberSaveable(stateSaver = CourseDtoSaver) { mutableStateOf<CourseDto?>(null) }
    var courseSaving by remember { mutableStateOf(false) }
    var courseSaveError by remember { mutableStateOf<String?>(null) }
    var showPeriodEditor by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tabNavigator = remember(mainPager, scope) { MainTabNavigator(mainPager, scope) }
    fun selectMainTab(tab: MainTab) = tabNavigator.select(tabs.indexOf(tab))
    // 深链到达后把底栏切到「社区」：详情页是社区页内的一层，不切过去就看不见。
    LaunchedEffect(deepLinkPostId) {
        if (deepLinkPostId == null) return@LaunchedEffect
        selectMainTab(MainTab.Community)
    }
    val filledIcons = tabs.map { when (it) {
        MainTab.Home -> Icons.Filled.Home
        MainTab.Community -> Icons.Filled.Forum
        MainTab.Books -> Icons.Filled.MenuBook
        MainTab.Profile -> Icons.Filled.Person
    } }
    val tabTitles = tabs.map { it.title }
    val context = androidx.compose.ui.platform.LocalContext.current
    val diaryOwner = state.session?.userId?.takeIf { it.isNotBlank() }
        ?: state.session?.username?.takeIf { it.isNotBlank() } ?: SessionStore.LOCAL_OWNER
    val diaryStore = remember(diaryOwner) { DiaryStore.forOwner(context, diaryOwner) }
    val diary = rememberDiaryState(diaryStore, onSaved = { DiaryReminders.scheduleAsync(context) })
    val diaryData = diary.data
    var diaryRoutes by androidx.compose.runtime.key(diaryOwner) {
        rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    }
    var diaryWriteFocusRequest by rememberSaveable { mutableIntStateOf(0) }
    val diaryWriteVisible = diaryRoutes.any { DiaryPage.isWriteRoute(it) }
    LaunchedEffect(diaryWriteVisible) { onDiaryWriteVisible(diaryWriteVisible) }
    val openDiary: (String) -> Unit = { route ->
        if (route != diaryRoutes.lastOrNull()) diaryRoutes = ArrayList(diaryRoutes + route)
    }
    LaunchedEffect(diaryRequest, diaryOwner, diaryData, diary.error) {
        when (diaryRequest) {
            null -> return@LaunchedEffect
            DiaryOpenRequest.Write -> {
                if (diaryRoutes.lastOrNull()?.let { DiaryPage.isWriteRoute(it) } != true) openDiary(DiaryPage.WRITE.name)
                diaryWriteFocusRequest++
            }
            is DiaryOpenRequest.Reminder -> if (diaryRequest.owner == diaryOwner) {
                if (diaryData == null && diary.error == null) return@LaunchedEffect
                val route = when (diaryRequest.kind) {
                    DiaryReminderKind.SUMMARY -> DiaryPage.SUMMARY.name
                    DiaryReminderKind.SURVEY -> diaryData?.let { DiaryReminders.pendingSurveyWeek(it, diary.now) }
                        ?.let { DiaryPage.SURVEY.route(it) } ?: DiaryPage.HABITS.name
                }
                openDiary(route)
            }
        }
        onDiaryRequestHandled()
    }
    val settingsPrefs = remember { context.getSharedPreferences("tonglu_settings", android.content.Context.MODE_PRIVATE) }
    // 导入提示卡改成**设备级**状态（DataStore）。以前按 owner 存在 tonglu_settings 里，
    // 游客关掉之后登录，key 从 local 变成 userId，提示又冒出来了（plan/56 §2.2）。
    // 课表数据照样按 owner 隔离，这里只管「这张卡还看不看」。
    val homePromptStore = remember { HomePromptStore(context) }
    val importPromptStatus by homePromptStore.status.collectAsStateWithLifecycle(initialValue = null)
    // 读出来之前先不显示，避免启动闪一下；顺带把旧版按账号存过的「已关闭」迁过来。
    val scheduleState by schedule.state.collectAsStateWithLifecycle()
    LaunchedEffect(homePromptStore) { homePromptStore.ensureInitialized(settingsPrefs) }
    // null = 还没读出来 → 不显示
    val showImportPrompt = importPromptStatus == ImportPromptStatus.Unseen
    val dismissImportPrompt: () -> Unit = {
        scope.launch {
            // 写失败就如实说没记住 —— 卡片自己还在（显示与否由状态流决定），不会假装关掉了。
            if (!homePromptStore.dismiss()) {
                snackbar.showSnackbar("没记住这次关闭，请再点一次")
            }
        }
    }
    val courseColors = remember(scheduleState.courses) { buildCourseColors(scheduleState.courses) }
    val admissionYearKey = "admission_year@${state.session?.userId ?: state.session?.username ?: "local"}"
    var admissionYear by remember(admissionYearKey) { mutableIntStateOf(settingsPrefs.getInt(admissionYearKey, 0)) }
    // 预测性返回开关。默认开（OverlayMotion.enabled 的缺省值），关掉只是不要跟手，
    // 进出场动画照旧 —— 用户不想要跟手，不代表想看界面硬切。
    // remember 初始化只读取持久设置；syncFrom 会写全局 snapshot state，必须在组合提交后执行。
    var predictiveBackSetting by remember { mutableStateOf(OverlayMotion.enabled(context)) }
    LaunchedEffect(context) { predictiveBackSetting = OverlayMotion.syncFrom(context) }
    // 主题由 AppTheme 统一管理，个人页面使用三态选择器。
    // 课表/成绩云端同步开关。0.6.47 起**默认开启**（用户要求）—— 缺省值不在这一行，
    // 在 AppViewModel.profileSyncEnabled()：它按账号读，缺省 true，用户显式关掉才停。
    var profileSyncOn by remember(state.session?.userId) { mutableStateOf(schedule.profileSyncEnabled()) }
    // 「同步已默认开启」的一次性告知。设备级只弹一次 —— 用户知道之后再弹就是骚扰。
    var showSyncNotice by remember { mutableStateOf(false) }
    LaunchedEffect(state.session?.userId) {
        showSyncNotice = state.session != null &&
            !settingsPrefs.getBoolean("profile_sync_notice_shown", false)
    }
    val scheduleStore = remember(state.session) { cn.tonglu.app.data.ScheduleStore(context,
        state.session?.userId?.takeIf { it.isNotBlank() } ?: state.session?.username?.takeIf { it.isNotBlank() }
            ?: cn.tonglu.app.data.SessionStore.LOCAL_OWNER) }
    // 考试倒计时（`docs/plan/54`）：store 按身份分桶，换账号要重建（ExamStore.get 内部已处理）。
    val examStore = remember(state.session) { cn.tonglu.app.data.exam.ExamStore.get(context) }
    // 全局可观察状态的同步放 effect，避免冷启动重组读到尚未提交的 snapshot state。
    var examCountdown by remember { mutableStateOf(cn.tonglu.app.data.exam.ExamSettings.enabled(context)) }
    LaunchedEffect(context) { examCountdown = cn.tonglu.app.data.exam.ExamSettings.syncFrom(context) }
    var remindEnabled by remember { mutableStateOf(scheduleStore.remindEnabled) }
    var remindLead by remember { mutableIntStateOf(scheduleStore.remindLeadMinutes) }
    var askNotifications by remember { mutableStateOf(false) }
    fun askNotificationsIfNeeded(userInitiated: Boolean) {
        askNotifications = shouldAskNotificationPermission(
            granted = notificationsGranted(context),
            askedBefore = settingsPrefs.getBoolean("notification_asked", false),
            hasCourses = scheduleState.courses.isNotEmpty() && !state.previewMode,
            remindEnabled = remindEnabled,
            userInitiated = userInitiated,
        )
    }
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) ClassReminder.scheduleAllAsync(context)
        else scope.launch { snackbar.showSnackbar("没有通知权限，收不到课前提醒；可在系统设置里打开") }
    }
    LaunchedEffect(scheduleState.courses.isNotEmpty(), state.previewMode) { askNotificationsIfNeeded(userInitiated = false) }
    val useGlassNav = LocalGlassNavigationEnabled.current
    val liquidTabsEnabled = LocalLiquidTabsEnabled.current
    val darkGlassNav = useGlassNav && GlassTokens.DarkGlass
    if (!useGlassNav) {
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        LaunchedEffect(currentTab, communityInDetail) { focusManager.clearFocus() }
    }
    val statusBarTop = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val timetableAppearance = cn.tonglu.app.ui.timetable.LocalTimetableAppearance.current
    var timetableAppearanceOpen by rememberSaveable { mutableStateOf(false) }
    ThemeSystemBars(lightStatusIcons = if (timetableAppearanceOpen || useGlassNav || appGlass) AppTheme.darkState
        else AppColors.OnHeader == Color.White)
    val topBarScroll = remember(tabs) { List(tabs.size) { MainTopBarScroll() } }
    val imeInsets = WindowInsets.ime
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navigationImeVisible by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }
    // 各页在渐隐之前记录内容，导航从这些原始层取样；社区固定控件叠在信息流上。
    val homeBackdrop = rememberLiquidLayerBackdrop()
    val communityBackdrop = rememberLiquidLayerBackdrop()
    val communityHeaderBackdrop = rememberLiquidLayerBackdrop()
    val booksBackdrop = rememberLiquidLayerBackdrop()
    val booksHeaderBackdrop = rememberLiquidLayerBackdrop()
    val profileBackdrop = rememberLiquidLayerBackdrop()
    // 在 Pager 固定视口记录已经完成平移的页面。底栏不再依赖移动页的局部坐标。
    val viewportBackdrop = rememberLiquidLayerBackdrop()
    val communityLiquid = rememberCombinedBackdrop(communityBackdrop, communityHeaderBackdrop)
    val barAutoHide = rememberBarAutoHide()
    val glassTopInset = statusBarTop + MainTopBarHeight
    LaunchedEffect(currentTab) { barAutoHide.show() }
    val settledTab = tabs[mainPager.settledPage]
    var notificationsOpen by remember(state.session?.sessionId) { mutableStateOf(false) }
    val notificationInbox = rememberNotificationInbox(viewModel, state.session?.sessionId,
        settledTab != MainTab.Profile && !communityInDetail && !notificationsOpen)
    val openNotifications = {
        if (notificationInbox == null) viewModel.openLogin() else notificationsOpen = true
    }
    LaunchedEffect(settledTab) {
        selectedDestination = settledTab.name
        viewModel.rememberMainTab(settledTab.name)
    }
    // 跨天 / 跨周后重算当前教学周。放在这里而不是首页：首页在 Pager 里离屏两页就被销毁，
    // 靠它兜不住（用户在其他页待到周一再回首页，正好躲过刷新）。
    // refreshWeek() 内部值没变就不写状态，所以这只是每 30 秒一次日历运算，不是持续开销。
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            schedule.refreshWeek()
        }
    }
    // 国家考证年度表：开 App 顺带问一次服务端（#5b）。拉不到就用本地缓存 / 内置表，
    // 所以这里不需要处理失败，也不弹任何提示 —— 用户看到的始终是「有日期」。
    LaunchedEffect(Unit) {
        val appContext = context.applicationContext
        cn.tonglu.app.data.exam.ExamCalendarFeed.prime(appContext)
        viewModel.learning.syncExamCalendar()
    }
    // 校园官方入口：App 内「电脑版」浏览器（不甩给系统浏览器，否则会被学校系统按手机 UA 赶去企业微信）
    var browserUrl by remember(schools?.school?.id) { mutableStateOf<String?>(null) }
    var showFileTransfer by rememberSaveable { mutableStateOf(false) }
    var showNetdisk by rememberSaveable { mutableStateOf(false) }
    var browserTitle by remember { mutableStateOf("") }; var browserDesktop by remember { mutableStateOf(false) }
    var openingServiceId by remember { mutableStateOf<String?>(null) }
    var showBankInstall by remember { mutableStateOf(false) }
    if (showBankInstall && schools?.school.hasCampusSites()) OriginAlertDialog(
        onDismissRequest = { OverlayDismissGuard.arm(); showBankInstall = false }, title = { Text("需要中国农业银行 App") },
        text = { Text("安装或启用农行 App 后，再点击生活缴费。缴费页面需要国内网络。") },
        confirmButton = { TextButton(onClick = {
            closeWith {
                OverlayDismissGuard.arm(); showBankInstall = false
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(AgriculturalBankPayment.DOWNLOAD_URL))) }
            }
        }) { Text("农行官网下载") } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("关闭") } },
    )
    val openService: (cn.tonglu.app.data.CampusService) -> Unit = openService@ { service ->
        if (service.id == "localsend") { showFileTransfer = true; return@openService }
        if (service.id == "netdisk") { showNetdisk = true; return@openService }
        if (service.id == CampusServices.DIARY_PLANS) { openDiary(DiaryPage.WRITE.name); return@openService }
        if (service.id == CampusServices.DIARY_HABITS) { openDiary(DiaryPage.HABITS.name); return@openService }
        if (service.id == CampusServices.BOOKS) { booksAccess?.open(BooksEntry()); return@openService }
        val target = service.url ?: return@openService
        if (service.externalAppPackage == AgriculturalBankPayment.PACKAGE) {
            if (openingServiceId != null) return@openService
            if (context.packageManager.getLaunchIntentForPackage(AgriculturalBankPayment.PACKAGE) == null) {
                showBankInstall = true
                return@openService
            }
            LaunchOrigin.takeContainer()
            openingServiceId = service.id
            scope.launch {
                try {
                    val appLink = AgriculturalBankPayment.resolve()
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, appLink).setPackage(AgriculturalBankPayment.PACKAGE))
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    val message = when (error) {
                        is android.content.ActivityNotFoundException -> "农行 App 暂不支持此入口，请更新农行 App 后重试"
                        is java.io.IOException -> "缴费入口暂时无法连接，请使用国内网络后重试"
                        else -> "缴费入口暂不可用，请稍后重试"
                    }
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                } finally { openingServiceId = null }
            }
        } else {
            browserUrl = target
            browserTitle = service.name; browserDesktop = service.desktopMode
        }
    }
    val browserTarget = browserUrl

    /**
     * 关掉一个全屏层时的**统一出口**。
     *
     * 每次关闭都要先 [OverlayDismissGuard.arm]：顶栏是叠加层，全屏层收尾那一下的 UP
     * 会落到刚露出来的顶栏上，把搜索框 focus 起来、键盘弹出来 ——
     * 就是用户点名的「点返回时同时点到了搜索框」。
     *
     * **下面每一条返回路径都必须走它**（返回按钮、BackHandler、关闭后转去另一个页面的分支），
     * 漏掉哪条，那条路径就还漏。抽出来就是为了不漏 —— 别在某个分支里图省事直接改状态。
     */
    fun closeLayer(action: () -> Unit) {
        OverlayDismissGuard.arm()
        action()
    }


    // 教务课表导入（全屏 WebView 流程）
    var showScheduleImport by rememberSaveable { mutableStateOf(false) }
    val scheduleImportSession = remember { ScheduleImportSession() }
    var startScheduleWithFile by rememberSaveable { mutableStateOf(false) }
    var scheduleImportChildOpen by remember { mutableStateOf(false) }
    var showScores by rememberSaveable { mutableStateOf(false) }
    var showVerification by rememberSaveable { mutableStateOf(false) }
    var openVerificationChsi by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showVerification) {
        if (!showVerification) {
            openVerificationChsi = false
            if (schools?.assignmentReady == true) schools.refresh++
        }
    }
    var openVerificationEmail by rememberSaveable { mutableStateOf(false) }
    var showScoreImport by rememberSaveable { mutableStateOf(false) }
    var showExamCalendar by rememberSaveable { mutableStateOf(false) }
    var showCompetitions by rememberSaveable { mutableStateOf(false) }
    var linkedCompetition by rememberSaveable { mutableStateOf<String?>(null) }
    var timetableRequest by rememberSaveable { mutableIntStateOf(0) }
    var showClassroom by rememberSaveable { mutableStateOf(false) }
    var showCampusMap by rememberSaveable { mutableStateOf(false) }
    var campusMapOrigin by remember { mutableStateOf<ContainerOrigin?>(null) }
    val toolPreferences = rememberToolPreferences()
    var showAllTools by rememberSaveable { mutableStateOf(false) }
    var showCampusWebsites by rememberSaveable { mutableStateOf(false) }
    val openTimetable: () -> Unit = {
        showAllTools = false
        selectMainTab(MainTab.Home)
    }
    var learningTool by rememberSaveable { mutableStateOf<ToolDestination.Page?>(null) }
    var pulledQuizFloor by rememberSaveable { mutableStateOf(false) }
    val floorState = remember(diaryOwner) { HomeFloorState() }
    fun openQuizFloor(pulled: Boolean) {
        // 题库按学校分开：登录后先选学校才能进刷题室（issue #137）。
        if (state.session != null && schools?.needsSchool == true) {
            LaunchOrigin.takeContainer()
            floorState.heldFrame = null
            android.widget.Toast.makeText(context, "每个学校的题库不一样，请先选择学校", android.widget.Toast.LENGTH_SHORT).show()
            schools.sheetOpen = true
            return
        }
        if (!pulled) LaunchOrigin.takeContainer()
        pulledQuizFloor = pulled
        learningTool = ToolDestination.Page.Questions
    }
    var quizSchoolWaiting by remember { mutableStateOf(false) }
    val quizNeedsSchool = state.session != null && schools?.needsSchool == true
    val quizSchoolPickerOpen = schools?.let {
        it.sheetOpen || it.changeOpen || (it.needsSchool && !it.skipped)
    } == true
    val quizSchoolReady = state.session == null || schools?.assignmentReady == true
    LaunchedEffect(state.returnToQuizFloor, quizSchoolReady, quizNeedsSchool, quizSchoolPickerOpen) {
        if (!state.returnToQuizFloor || !quizSchoolReady) return@LaunchedEffect
        when (quizReturnAction(state.returnToQuizFloor, quizNeedsSchool, quizSchoolWaiting, quizSchoolPickerOpen)) {
            QuizReturnAction.None -> Unit
            QuizReturnAction.PickSchool -> {
                quizSchoolWaiting = true
                openQuizFloor(false)
            }
            QuizReturnAction.Open -> {
                quizSchoolWaiting = false
                if (viewModel.consumeReturnToQuizFloor()) openQuizFloor(false)
            }
            QuizReturnAction.Clear -> {
                quizSchoolWaiting = false
                viewModel.dismissReturnToQuizFloor()
            }
        }
    }
    var englishRoute by rememberSaveable { mutableStateOf<String?>(null) }
    var showCourseNotes by rememberSaveable { mutableStateOf(false) }
    var courseNotesFromStorage by rememberSaveable { mutableStateOf(false) }
    val openBookPublish: () -> Unit = {
        if (state.session == null) {
            LaunchOrigin.takeContainer()
            viewModel.openLogin()
        } else booksAccess?.open(BooksEntry(action = BooksAction.Publish))
    }
    var importBoth by rememberSaveable { mutableStateOf(false) }
    var jointScheduleSaved by rememberSaveable { mutableStateOf(false) }
    val openScheduleImport: () -> Unit = {
        importBoth = false
        jointScheduleSaved = false
        startScheduleWithFile = false
        if (!showScheduleImport || !scheduleImportSession.hidden) scheduleImportSession.reset()
        else scheduleImportSession.hidden = false
        showScheduleImport = true
    }
    var scanImport by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(schools?.requestScan) {
        if (schools?.requestScan == true) {
            schools.requestScan = false
            scanImport = true
            openScheduleImport()
        }
    }
    val openFileImport: () -> Unit = {
        openScheduleImport()
        startScheduleWithFile = true
    }
    var schoolFeaturePage by remember(state.session?.sessionId) { mutableStateOf<SchoolFeaturePage?>(null) }
    fun openSchoolFeature(feature: SchoolFeature, open: () -> Unit) {
        val school = schools?.school
        val access = schools?.access(feature) ?: SchoolFeatureAvailability.WAITING
        if (access == SchoolFeatureAvailability.WAITING) {
            LaunchOrigin.takeContainer()
            val error = schools?.assignmentError
            if (error != null) schools.refresh++
            scope.launch { snackbar.showSnackbar(error ?: "正在获取学校，请稍后再试") }
        } else if (school == null) {
            LaunchOrigin.takeContainer()
            schools?.sheetOpen = true
        } else if (!access.canOpen || feature != SchoolFeature.JW && !school.usesLiaodongData()) {
            LaunchOrigin.takeContainer()
            schoolFeaturePage = SchoolFeaturePage(school, feature, canRequest = !access.canOpen)
        } else open()
    }
    fun openToolDestination(entry: ToolEntry) {
        when (val destination = entry.destination) {
            is ToolDestination.Page -> when (destination) {
                ToolDestination.Page.AllTools -> showAllTools = true
                ToolDestination.Page.CampusWebsites -> showCampusWebsites = true
                ToolDestination.Page.Exams -> showExamCalendar = true
                ToolDestination.Page.Competitions -> showCompetitions = true
                ToolDestination.Page.EmptyClassroom -> showClassroom = true
                ToolDestination.Page.ScheduleImport -> openScheduleImport()
                ToolDestination.Page.Scores -> showScores = true
                ToolDestination.Page.CampusMap -> {
                    campusMapOrigin = LaunchOrigin.takeContainer()
                    campusMapOrigin?.let(LaunchOrigin::arm)
                    showCampusMap = true
                }
                ToolDestination.Page.Library, ToolDestination.Page.PersonalLibrary,
                ToolDestination.Page.ResumeReading, ToolDestination.Page.English -> learningTool = destination
                ToolDestination.Page.Questions -> openQuizFloor(false)
                ToolDestination.Page.StudyPlan -> {
                    englishRoute = "plan"
                    learningTool = ToolDestination.Page.English
                }
                ToolDestination.Page.CourseNotes -> showCourseNotes = true
                ToolDestination.Page.Timetable -> { LaunchOrigin.takeContainer(); openTimetable() }
                ToolDestination.Page.Pomodoro -> PomodoroUi.openFromTool()
            }
            is ToolDestination.Service -> {
                when (destination.service.id) {
                    "jw" -> openSchoolFeature(SchoolFeature.JW, open = openScheduleImport)
                    CampusServices.BOOKS -> {
                        LaunchOrigin.takeContainer()
                        showAllTools = false
                        selectMainTab(MainTab.Books)
                    }
                    else -> openService(destination.service)
                }
            }
        }
    }
    val openTool: (ToolEntry) -> Unit = { entry ->
        val feature = entry.destination.schoolFeature
        if (feature == null) openToolDestination(entry) else openSchoolFeature(feature) { openToolDestination(entry) }
    }
    // 「我的等级」与「我的消息」（docs/plan/66）。两个都是**登录后才可能出现**的全屏层 ——
    // 未登录时入口本身就不显示，所以这里不需要额外的守卫，但 load 仍要挡住未登录调用。
    var showMyLevel by rememberSaveable { mutableStateOf(false) }
    var showAccountSettings by rememberSaveable { mutableStateOf(false) }
    /** 管理员重置密码后的强制改密（登录 / 续期响应里的 mustChangePassword）。 */
    val mustChangePassword = state.session?.mustChangePassword == true
    LaunchedEffect(state.session?.sessionId, mustChangePassword) {
        if (mustChangePassword) showAccountSettings = true
    }
    /** PC 扫码登录（扫网页二维码 → 本页确认）。 */
    var showQrLogin by rememberSaveable { mutableStateOf(false) }
    val openQrLogin: () -> Unit = {
        if (state.session == null) viewModel.openLogin() else showQrLogin = true
    }
    var profileContent by remember(state.session?.sessionId) { mutableStateOf<ProfileCommunityContent?>(null) }
    var profilePost by remember(state.session?.sessionId) { mutableStateOf<ProfilePostTarget?>(null) }
    var homeFeaturedPostId by remember(state.session?.sessionId) { mutableStateOf<String?>(null) }
    var profileActivityRevision by remember(state.session?.sessionId) { mutableIntStateOf(0) }
    var profileActivityPage by rememberSaveable(state.session?.sessionId) { mutableStateOf<ProfileActivityKind?>(null) }
    var showTopicHistory by rememberSaveable { mutableStateOf(false) }
    var showLaboratory by rememberSaveable { mutableStateOf(false) }
    var laboratoryFocusId by rememberSaveable { mutableStateOf<String?>(null) }
    fun openCatalogTool(entry: ToolEntry) {
        if (toolPreferences.labLabel(entry) != null) {
            laboratoryFocusId = entry.id
            showLaboratory = true
        } else openTool(entry)
    }
    var labListeningMaterial by remember { mutableStateOf<String?>(null) }
    var showNotices by rememberSaveable { mutableStateOf(false) }
    val staffSessionId = state.session?.takeIf { it.canReviewCommunity }?.sessionId
    var staffReviewOpen by remember(staffSessionId) { mutableStateOf(false) }
    val profileActive = settledTab == MainTab.Profile
    val profileHistory = state.session?.let {
        rememberProfileActivity(viewModel, it, profileActive || profileActivityPage == ProfileActivityKind.History,
            ProfileActivityKind.History, profileActivityRevision + staffState.staffRevision)
    }
    LaunchedEffect(state.session?.sessionId, profileActive) {
        state.session?.sessionId?.let { staff.refreshStaffAccess(it) }
    }
    LaunchedEffect(staffSessionId, staffState.staffRevision, profileActive, staffReviewOpen) {
        if (profileActive) staffSessionId?.let { staff.refreshStaffCounts(it) }
    }
    /** 首页倒计时条目 → 详情弹窗（存 id 而不是对象：store 里的数据可能已经被改过） */
    var examDetailId by remember { mutableStateOf<String?>(null) }
    val openListeningMaterial: (String) -> Unit = {
        labListeningMaterial = it
        learningTool = ToolDestination.Page.English
    }

    var showCourseImport by remember(diaryOwner) { mutableStateOf(false) }
    var importedCourse by remember(diaryOwner) { mutableStateOf<String?>(null) }
    var openUpdate by remember { mutableStateOf(false) }
    LaunchedEffect(updateRequest) {
        val request = updateRequest ?: return@LaunchedEffect
        selectMainTab(MainTab.Profile)
        fromUpdate = true
        showProfileSettings = true
        openUpdate = true
        AppUpdates.restore(context)
        request.installSha?.let { AppUpdates.installRestored(context, it) }
        onUpdateHandled()
    }
    var courierLink by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(islandRequest, diaryOwner) {
        val request = islandRequest ?: return@LaunchedEffect
        if (request.owner == diaryOwner) {
            val link = request.link
            when (link.destination) {
                "course" -> { timetableCourseId = null; openTimetable(); timetableRequest++ }
                "exam" -> examDetailId = link.id
                "competition" -> { linkedCompetition = link.id; showCompetitions = true }
                "book", "book-contact" -> link.id?.let {
                    selectMainTab(MainTab.Books)
                    booksAccess?.open(BooksEntry(id = it, contactRequestId = link.requestId.takeIf { link.destination == "book-contact" }))
                }
                "courier" -> { selectMainTab(MainTab.Books); courierLink = link.id }
                "course-import" -> showCourseImport = true
                "pomodoro" -> PomodoroUi.openFromTool()
            }
        }
        onIslandLinkHandled()
    }
    val bookTradeScope = rememberCoroutineScope()
    LifecycleResumeEffect(currentTab, booksEntry, booksAccess) {
        val refresh = if (currentTab == MainTab.Books || booksEntry != null) bookTradeScope.launch {
            IslandActivities.guarded {
                BookTradeActivities.refresh(context, booksAccess?.repository)
                CourierActivities.refresh(context, booksAccess?.repository)
            }
        } else null
        onPauseOrDispose { refresh?.cancel() }
    }

    if (askNotifications && !showSyncNotice) {
        val answered = {
            askNotifications = false
            settingsPrefs.edit().putBoolean("notification_asked", true).apply()
        }
        NotificationAskDialog(
            onAllow = { answered(); requestNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS) },
            onLater = { OverlayDismissGuard.arm(); answered() },
        )
    }
    // 「课表成绩已默认开启同步」的一次性告知（0.6.47）。**放在所有全屏层的提前返回之后**
    // 才开始组合 —— 否则用户正走导入流程，这个弹窗会中途跳出来。
    if (showSyncNotice) OriginAlertDialog(
        onDismissRequest = {
            OverlayDismissGuard.arm()
            showSyncNotice = false
            settingsPrefs.edit().putBoolean("profile_sync_notice_shown", true).apply()
        },
        title = { Text("课表与成绩已默认开启同步") },
        text = { Text("为了换机不丢数据，课表、成绩和学期设置会跟随瓶盖校区账号保存在应用服务器，本机变更后自动上传。\n\n· 只同步这三样。校园登录信息（Cookie）只留在本机，从不上传；示例数据也不会上传。\n· 同一门课两边都改过时，保留本机记录。\n· 不想要的话，随时可以在「我的」里关掉。") },
        confirmButton = {
            TextButton(onClick = this::dismiss) { Text("知道了") }
        },
    )

    // 首页倒计时条目 → 详情。放在 Scaffold 之前：上面任意一个全屏层打开时它会提前 return，
    // 那时候不该再叠一层弹窗。
    val examEvents by examStore.events.collectAsState()
    examDetailId?.let { id ->
        val event = examEvents.firstOrNull { it.id == id }
        // 数据在打开期间被删了 —— 别留一个空弹窗。写状态不能在组合里直接做，
        // 走 LaunchedEffect（否则同一帧内反复重组）。
        LaunchedEffect(id, event) {
            if (event == null) {
                android.util.Log.w("TongluExam", "exam detail target missing: $id")
                examDetailId = null
            }
        }
        if (event != null) {
            ExamDetailSheet(
                event = event,
                onDismiss = { OverlayDismissGuard.arm(); examDetailId = null },
                onOpenStudy = { target ->
                    val route = ExamLink.resolve(target.subjectKey).route
                    OverlayDismissGuard.arm()
                    examDetailId = null
                    if (route != null) { englishRoute = route; learningTool = ToolDestination.Page.English }
                },
                onOpenLibrary = { OverlayDismissGuard.arm(); examDetailId = null; learningTool = ToolDestination.Page.Library },
                onTogglePin = { _, _ -> examStore.setPinned(id, false); examDetailId = null },
            )
        }
    }

    val courseEditor: @Composable () -> Unit = {
        if (showCourseDialog) CourseDialog(
            initial = editingCourse, saving = courseSaving, saveError = courseSaveError,
            onDismiss = { if (!courseSaving) closeLayer { showCourseDialog = false } },
            onSave = { course, onSaved ->
                if (!courseSaving) {
                    courseSaving = true
                    courseSaveError = null
                    val before = editingCourse
                    if (before == null) schedule.createCourse(course) { ok ->
                        courseSaving = false
                        if (ok) onSaved() else courseSaveError = "保存失败，请重试"
                    } else schedule.updateCourse(before, course) { ok, message ->
                        courseSaving = false
                        if (ok) onSaved() else courseSaveError = message
                    }
                }
            },
            onEditPeriods = { showPeriodEditor = true },
        )
    }
    val learningScreen: @Composable (ToolDestination.Page?, () -> Unit) -> Unit = { destination, close ->
        LearningScreen(
            search = if (destination == null) toolsAiQuery.orEmpty() else "",
            owner = state.session?.userId ?: state.session?.username ?: cn.tonglu.app.data.SessionStore.LOCAL_OWNER,
            signedIn = state.session != null,
            onAsk = viewModel.learning::askLearning,
            onTranslate = viewModel.learning::translateLearningBlocks,
            // 在线正文（服务端每天抓上游 README）与阅读数据的云端同步
            onSyncFeed = viewModel.learning::syncLearningFeed,
            onReadingChanged = viewModel.learning::scheduleReadingSync,
            // 作答记录（题库题 / 材料题）变动 → 同一套防抖推云端（T5）
            onPracticeChanged = viewModel.learning::schedulePracticeSync,
            // 学习线：阅读停留秒数（服务端按 300 秒 = 2 点、日上限 6 点截断）。
            // 累计在本机，攒到 flush 时机再发 —— 断网时不会白读。
            onReadingSeconds = { seconds ->
                viewModel.learning.recordLearning("read.seconds", seconds)
                viewModel.learning.flushLearnReport()
            },
            // 学习线：首次记住一个单词（服务端按 20 词 = 2 点、日上限 10 点截断）。
            // 只在「第一次记住」时 +1，复习答对不算 —— 判据在 EnglishRepository 里。
            onWordLearned = {
                viewModel.learning.recordLearning("words.learned", 1)
                viewModel.learning.flushLearnReport()
            },
            // 从考试详情「去备考」过来的：直接开英语中心的对应 route。
            // 用完上层清回 null，
            // 不清的话返回学习页会被立刻再拽进英语中心，出不去。
            openListeningMaterial = labListeningMaterial.takeIf { destination == ToolDestination.Page.English },
            onListeningMaterialOpened = { labListeningMaterial = null },
            examStudyRoute = englishRoute.takeIf { destination == ToolDestination.Page.English },
            onExamStudyRouteOpened = { englishRoute = null },
            onCloseLibrary = close.takeIf { destination == ToolDestination.Page.Library || destination == ToolDestination.Page.ResumeReading },
            onCloseEnglish = close.takeIf { destination == ToolDestination.Page.English },
            onClosePersonal = close.takeIf { destination == ToolDestination.Page.PersonalLibrary },
            onCloseAi = close.takeIf { destination == null },
            resumeReading = destination == ToolDestination.Page.ResumeReading,
        )
    }

    // 主内容：**永远组合、永远绘制** —— 全屏层就画在它上面（见函数末尾那一段说明）。
    // 这里是「两层联动」的下层那一半：`underlayParallax()` 读的是全屏层广播出来的
    // 跟手进度（OverlayMotion.dragProgress），让这一页随手指轻微反向让开 + 缩一点，
    // 观感上才是「上一层被推走、下一层被推上来」，而不是「上面那层独自飘走」。
    //
    // ⚠️ 它写在 `graphicsLayer { }` 的 lambda 里是有意的：那里只重跑位移，不触发重组。
    // 主标签页常驻，每帧不必重组。
    val scrimUnderlay = LocalScrimUnderlay.current
    val popupUnderlay = remember { ScrimUnderlay() }
    HomeFloorSheet(floorState)
    Scaffold(
        modifier = Modifier.homeFloorPaper(floorState).graphicsLayer { underlayParallax() }
            .blurScrimUnderlay(
                { maxOf(scrimUnderlay?.progress() ?: 0f, popupUnderlay.progress()) },
                tintProgress = popupUnderlay::progress,
            ),
        // 有壁纸时这一层必须让出透明：壁纸画在 MainActivity 的根层宿主里，
        // 这里再铺一层不透明 Canvas 会把壁纸整块盖住。
        containerColor = if (ThemeCanvas.wallpaperActive) Color.Transparent else Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        // 主内容内部的叠层不能把包含自己的 Scaffold 作为取样底层。
        CompositionLocalProvider(LocalScrimUnderlay provides null, LocalPopupScrimUnderlay provides popupUnderlay) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val windowWidth = maxWidth
            // Use the actual window: split-screen and landscape phones must not be treated as tablets by model name.
            val useRail = maxWidth >= 600.dp && maxHeight >= 480.dp
            val useLiquidTabs = !useRail && liquidTabsEnabled
            val liquidBackdrop = mainBarSource<Backdrop>(viewportBackdrop, communityLiquid,
                communityRail = useRail && currentTab == MainTab.Community)
            val railSpace = if (useRail) TabletRailWidth else 0.dp
            val bottomBarClearance = (GlassTokens.BarPanelHeightDp + GlassTokens.BarVerticalMarginDp).dp
            val bottomBarInsets = if (useLiquidTabs) WindowInsets.systemBars.union(WindowInsets.displayCutout) else WindowInsets.navigationBars
            val bottomBarInset = if (useRail) 0.dp else bottomBarClearance + bottomBarInsets.asPaddingValues().calculateBottomPadding()
            val bottomBarAlpha by animateFloatAsState(if (navigationImeVisible) 0f else 1f, tween(120), label = "navigation IME")
            // 键盘打开时停止放置导航，保留胶囊与取样层，收起后一起淡入。
            val bottomBarModifier = Modifier.align(Alignment.BottomCenter)
                .layout { measurable, constraints ->
                    val bar = measurable.measure(constraints)
                    layout(bar.width, bar.height) { if (!navigationImeVisible) bar.placeRelative(0, 0) }
                }
                .graphicsLayer { alpha = bottomBarAlpha }
            val openProfile = {
                if (state.session == null) viewModel.openLogin() else showAccountSettings = true
            }
            val homeScope: @Composable (Boolean) -> Unit = { enabled ->
                SearchScopeButton(
                    label = schools?.school?.name ?: "选择学校",
                    enabled = enabled,
                    onClick = { schools?.sheetOpen = true },
                    testTag = "HomeSchoolScope",
                )
            }
            val homeSearchReplacement: (@Composable (Modifier) -> Unit)? = if (editingHomeWidgets) {
                { modifier -> HomeWidgetEditBar({ setWidgetEditing(false) }, modifier) }
            } else null
            val homeSearchBar: @Composable (Modifier, Backdrop?, Dp) -> Unit =
                { modifier, backdrop, topInset ->
                    MainSearchBar(
                        backdrop = backdrop,
                        topInset = topInset,
                        modifier = modifier,
                        showAvatar = !useRail,
                        avatarName = state.session?.displayName,
                        avatarPath = state.session?.avatarUrl,
                        onAvatarClick = openProfile,
                        scope = homeScope,
                        searchMode = MainSearchMode.Open { showGlobalSearch = true },
                        searchHint = "搜课程、教室",
                        searchReplacement = homeSearchReplacement,
                        notificationCount = notificationInbox?.unread?.total ?: 0,
                        onOpenNotifications = openNotifications,
                    )
                }
            val mainSearchHeader: @Composable (MainTab, Dp) -> Unit = { tab, topInset ->
                if (tab == MainTab.Home) {
                    homeSearchBar(Modifier.mainHeaderFade(), null, topInset)
                } else {
                    MainSearchBar(
                        backdrop = null,
                        topInset = topInset,
                        modifier = Modifier.mainHeaderFade(),
                        showAvatar = !useRail,
                        avatarName = state.session?.displayName,
                        avatarPath = state.session?.avatarUrl,
                        onAvatarClick = openProfile,
                        scope = { enabled ->
                            SearchScopeButton(
                                label = schools?.school?.name ?: "选择学校",
                                enabled = enabled,
                                onClick = { schools?.sheetOpen = true },
                            )
                        },
                        searchMode = MainSearchMode.Open { showGlobalSearch = true },
                        searchHint = "搜帖子、话题",
                        notificationCount = notificationInbox?.unread?.total ?: 0,
                        onOpenNotifications = openNotifications,
                    )
                }
            }
            val barHiddenFraction = remember(barAutoHide) { { barAutoHide.hiddenFraction } }
            CompositionLocalProvider(LocalMainNavigationBottomPadding provides
                if (useRail) WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() + 20.dp else bottomBarInset + 12.dp,
                cn.tonglu.app.ui.glass.LocalBarHiddenFraction provides barHiddenFraction) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    // 底栏「上滑隐藏 / 下滑出现」：在内容之上拦一层滚动位移
                    .nestedScroll(barAutoHide.connection)
                    .padding(start = if (useGlassNav) 0.dp else railSpace)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                verticalArrangement = Arrangement.Top,
            ) {
                HorizontalPager(state = mainPager, modifier = Modifier.weight(1f).fillMaxWidth()
                    .settleOnRelease(mainPager)
                    .then(if (useLiquidTabs || useGlassNav) Modifier.layerBackdrop(viewportBackdrop) else Modifier),
                    userScrollEnabled = !communityInDetail && !editingHomeWidgets && !homeWidgetShopOpen,
                    beyondViewportPageCount = BEYOND_PAGES, key = { mainPageKey(tabs[it]) }) { page ->
                // 页内给侧栏让位，Pager 的视口仍铺到边缘，翻页时内容可以经过侧栏背后。
                val tab = tabs[page]
                val pageMaxWidth = if (tab == MainTab.Home) windowWidth else MainPageMaxWidth
                MainPageWidthScope(Modifier.fillMaxSize().graphicsLayer().padding(start = if (useGlassNav) railSpace else 0.dp),
                    contentMax = pageMaxWidth) {
                val glassHeader = liquidTabsEnabled
                // 状态栏随当前页移动，不能在翻页中途按选中索引突然切色。
                if (!glassHeader) {
                    val fill = mainStatusFill(tab, ThemeCanvas.wallpaperActive, AppColors.SurfaceOpaque)
                    Spacer(Modifier.fillMaxWidth().height(statusBarTop).mainHeaderFade().background(fill))
                }
                Box(Modifier.widthIn(max = pageMaxWidth).fillMaxSize()
                    .then(if (glassHeader) Modifier else Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                        // 顶栏会铺到限宽内容之外，这里只裁上下。
                        .drawWithContent { clipRect(left = -size.width, right = size.width * 2) { this@drawWithContent.drawContent() } })) {
                CompositionLocalProvider(LocalMainTopBarScroll provides topBarScroll[page].takeIf { darkGlassNav }) {
                when (tab) {
                    MainTab.Home -> Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize()) {
                        if (!glassHeader) {
                            if (homeWidgetShopOpen) Spacer(Modifier.height(MainHeaderRowHeight))
                            else mainSearchHeader(MainTab.Home, 0.dp)
                        }
                        var visited by remember { mutableStateOf(selectedTab == page) }
                        if (selectedTab == page && !visited) SideEffect { visited = true }
                        val highlights = if (visited || selectedTab == page) key(staffState.staffRevision, schools?.school?.id, schools?.assignmentReady) {
                            rememberCommunityResource("社区精选加载失败") {
                                homeCommunityHighlights(viewModel.apiOrNull().scopedCommunityFeed(
                                    "recommended", null, 0,
                                    defaultCommunityScope(schools?.school?.id).query.takeIf { schools?.assignmentReady == true },
                                    schools?.school?.id,
                                ))
                            }
                        } else null
                        Box(Modifier.weight(1f).fillMaxWidth().then(if (glassHeader) Modifier else Modifier.clipToBounds())) {
                        CompositionLocalProvider(
                            LocalCourseColors provides courseColors, LocalCourseScrimUnderlay provides scrimUnderlay,
                        ) { HomeScreen(
                        scheduleController = schedule,
                        busy = state.busy,
                        search = "",
                        topInset = if (glassHeader) glassTopInset else 0.dp,
                        safeTop = if (glassHeader) statusBarTop else 0.dp,
                        headerHidden = { if (editingHomeWidgets) 0f else barAutoHide.hiddenFraction },
                        backdrop = homeBackdrop.takeIf { glassHeader },
                        active = selectedTab == page,
                        onAdd = { editingCourse=null;courseSaveError=null;showCourseDialog = true },
                        onEditCourse = { editingCourse=it;courseSaveError=null;showCourseDialog=true },
                        courseEditor = courseEditor,
                        onDeleteCourse = schedule::deleteCourse,
                        onRescheduleCourse = schedule::rescheduleCourse,
                        onImport = openScheduleImport,
                        onFileImport = openFileImport,
                        onRequestJw = { openSchoolFeature(SchoolFeature.JW, open = openScheduleImport) },
                        showImportPrompt = showImportPrompt,
                        onDismissImportPrompt = dismissImportPrompt,
                        onFinishImportPrompt = { scope.launch { homePromptStore.complete() } },
                        onImportBoth = { openScheduleImport(); importBoth = true },
                        onSetTermStart = schedule::setTermStart,
                        onEditPeriods = { showPeriodEditor = true },
                        shortcuts = toolPreferences.shortcuts,
                        labEnabled = toolPreferences.labEnabled,
                        onOpenTool = openTool,
                        openingServiceId = openingServiceId,
                        onOpenScores = { openSchoolFeature(SchoolFeature.SCORE) { showScores = true } },
                        onTimetableAppearance = timetableAppearance?.let { { timetableAppearanceOpen = true } },
                        examStore = examStore,
                        quizOwner = diaryOwner,
                        quizHomeVisible = learningTool == null,
                        openQuizFloor = ::openQuizFloor,
                        floorState = floorState,
                        timetableRequest = timetableRequest,
                        timetableCourseId = timetableCourseId,
                        highlights = highlights,
                        onOpenPost = { homeFeaturedPostId = it.id },
                        onOpenCommunity = { selectMainTab(MainTab.Community) },
                        diaryData = diaryData,
                        diaryNow = diary.now,
                        onOpenDiary = openDiary,
                        editingWidgets = editingHomeWidgets,
                        onWidgetEditingChange = setWidgetEditing,
                        widgetShopOpen = homeWidgetShopOpen,
                        onWidgetShopChange = { if (it) widgetFocus.clearFocus(); homeWidgetShopOpen = it },
                    ) } } }
                        // 顶栏和首页一起翻页，避免压住相邻页面自己的搜索栏。
                        if (glassHeader && !homeWidgetShopOpen) homeSearchBar(
                            Modifier
                                .align(Alignment.TopCenter)
                                .mainHeaderFade()
                                .graphicsLayer {
                                    // 和底栏同一个开关：上滑一起收起，下滑一起出现。往上推出屏幕并淡出。
                                    val f = if (editingHomeWidgets) 0f else barAutoHide.hiddenFraction
                                    translationY = -glassTopInset.toPx() * f
                                    alpha = 1f - f
                                },
                            homeBackdrop,
                            statusBarTop,
                        )
                    }
                    MainTab.Community -> LaboratoryCommunityScreen(
                        state = state, viewModel = viewModel,
                        onClose = { selectMainTab(MainTab.Home) }, onOpenMaterial = openListeningMaterial,
                        topInset = if (glassHeader) statusBarTop else 0.dp,
                        mainSearch = communitySearch, visible = selectedTab == page,
                        mainHeader = { inset -> mainSearchHeader(MainTab.Community, inset) },
                        onMainSearchChange = { communitySearch = it },
                        openMainSearch = { showGlobalSearch = true },
                        showAvatar = !useRail,
                        avatarName = state.session?.displayName,
                        avatarPath = state.session?.avatarUrl,
                        onAvatarClick = openProfile,
                        showNotifications = true,
                        notificationCount = notificationInbox?.unread?.total ?: 0,
                        onOpenNotifications = openNotifications,
                        wideCommunity = useRail,
                        initialPostId = deepLinkPostId.takeIf { mainPager.settledPage == page },
                        onInitialPostOpened = { deepLinkPostId = null },
                        bottomBarInset = bottomBarInset,
                        onLayerVisibilityChanged = { communityLayerVisible = it },
                        mainBackdrop = communityBackdrop.takeIf { glassHeader },
                        mainHeaderBackdrop = communityHeaderBackdrop.takeIf { glassHeader },
                    )
                    MainTab.Books -> if (booksAccess != null) {
                        // Pager 会预组合邻页，首次打开二手书标签时才加载市场。
                        var visited by rememberSaveable { mutableStateOf(false) }
                        LaunchedEffect(currentTab) { if (currentTab == MainTab.Books) visited = true }
                        if (visited || currentTab == MainTab.Books) {
                            BooksHome(
                                booksAccess.repository, null, booksAccess.revision, onBack = null,
                                onLogin = viewModel::openLogin,
                                onPublish = openBookPublish,
                                onMine = { booksAccess.open(BooksEntry(action = BooksAction.Mine)) },
                                onDetail = { booksAccess.open(BooksEntry(id = it)) },
                                courierLink = courierLink,
                                onCourierOpened = { courierLink = null },
                                onWanted = { seed, course -> booksAccess.open(BooksEntry(action = BooksAction.Wanted(seed, course))) },
                                onBuyback = {
                                    if (booksAccess.repository == null) viewModel.openLogin()
                                    else booksAccess.open(BooksEntry(action = BooksAction.Buyback))
                                },
                                // 书市处理系统安全区，这里只预留应用底栏本身。
                                navigationBottomInset = if (useRail) 0.dp else bottomBarClearance,
                                backdrop = booksBackdrop.takeIf { glassHeader },
                                headerBackdrop = booksHeaderBackdrop.takeIf { glassHeader },
                                showAvatar = !useRail,
                                avatarName = state.session?.displayName,
                                avatarPath = state.session?.avatarUrl,
                                onAvatarClick = openProfile,
                                notificationCount = notificationInbox?.unread?.total ?: 0,
                                onOpenNotifications = openNotifications,
                            )
                        }
                    }
                    MainTab.Profile -> ProfileScreen(
                        state = state,
                        studentVerified = identityState.campusIdentity?.studentVerified == true,
                        staffUnread = staffState.staffCounts?.total ?: 0,
                        myLevel = noticeState.myLevel,
                        noticeUnread = noticeState.noticeUnread,
                        active = mainPager.settledPage == page,
                        history = profileHistory,
                        onOpenActivityPost = { profilePost = it },
                        onOpenHistory = { profileActivityPage = ProfileActivityKind.History },
                        onOpenMyBooks = booksAccess?.let { access ->
                            { access.open(BooksEntry(action = BooksAction.Mine)) }
                        },
                        onOpenTopicHistory = { showTopicHistory = true },
                        onLogin = viewModel::openLogin,
                        onOpenAccountSettings = { showAccountSettings = true },
                        onOpenMyLevel = { showMyLevel = true },
                        onLoadMyLevel = { notices.loadMyLevel() },
                        onOpenNotices = { showNotices = true },
                        onOpenSettings = { showProfileSettings = true },
                        onOpenQrLogin = openQrLogin,
                        onOpenMyPosts = { profileContent = ProfileCommunityContent.Posts },
                        onOpenFavorites = { profileContent = ProfileCommunityContent.Favorites },
                        onOpenLikes = { profileActivityPage = ProfileActivityKind.Likes },
                        onOpenScores = { showScores = true },
                        onCampusVerification = { showVerification = true },
                        onOpenStaffReview = if (staffSessionId != null) ({ staffReviewOpen = true }) else null,
                        topInset = if (glassHeader) statusBarTop else 0.dp,
                        backdrop = profileBackdrop.takeIf { glassHeader },
                    )
                }
                }
                }
                }
                }
            }
            val scrim = bottomBarScrim(ThemeCanvas.wallpaperActive, AppColors.CanvasOpaque)
            if (!useRail && !useLiquidTabs && !communityInDetail && !homeWidgetShopOpen && scrim.isNotEmpty()) {
                Spacer(bottomBarModifier.fillMaxWidth().height(navigationScrimHeight(bottomBarInset))
                    .drawBehind {
                        drawRect(Brush.verticalGradient(scrim, endY = NavigationFadeHeight.toPx()))
                    })
            }
            if (useLiquidTabs) {
                if (!communityInDetail && !homeWidgetShopOpen) GlassBottomBar(
                    tabs = tabTitles,
                    filledIcons = filledIcons,
                    outlinedIcons = filledIcons,
                    selectedTab = mainPager.targetPage,
                    onSelect = tabNavigator::select,
                    backdrop = liquidBackdrop,
                    hiddenFraction = { barAutoHide.hiddenFraction },
                    modifier = bottomBarModifier,
                )
            } else {
                if (!useRail && !communityInDetail && !homeWidgetShopOpen) CoolapkNavigationBar(
                    tabs = tabTitles,
                    filledIcons = filledIcons,
                    outlinedIcons = filledIcons,
                    selectedTab = if (GlassTokens.DarkGlass) mainPager.targetPage else selectedTab,
                    onSelect = tabNavigator::select,
                    modifier = bottomBarModifier,
                    material = bottomBarMaterial(currentTab, ThemeCanvas.wallpaperActive, AppColors.palette),
                )
            }
            if (useRail && !navigationImeVisible && !homeWidgetShopOpen) TabletNavigationRail(
                tabTitles, filledIcons, filledIcons, mainPager.targetPage,
                { if (!communityInDetail) tabNavigator.select(it) },
                liquidBackdrop,
                useGlassNav,
                Modifier.align(Alignment.TopStart),
                appGlass = appGlass,
                header = {
                    if (useGlassNav) TopBarAvatar(
                        name = state.session?.displayName,
                        path = state.session?.avatarUrl,
                        enabled = !OverlayDismissGuard.cooling() && !communityInDetail,
                        size = 40.dp,
                        onClick = { if (state.session == null) viewModel.openLogin() else showAccountSettings = true },
                    )
                },
            )
            }
        }
    }
    }

    if (showProfileSettings) {
        ProfileSettingsScreen(
            openUpdate = openUpdate,
            onUpdateOpened = { openUpdate = false },
            state = state,
            campusIdentity = identityState.campusIdentity,
            onChangeSchool = {
                if (state.session == null) viewModel.openLogin()
                else if (schools?.assignmentReady == true) schools.changeOpen = true
                else {
                    schools?.refresh = (schools?.refresh ?: 0) + 1
                    scope.launch { snackbar.showSnackbar(schools?.assignmentError ?: "正在加载我的学校") }
                }
            },
            schedule = schedule,
            onLogin = viewModel::openLogin,
            onClose = { closeLayer { showProfileSettings = false; fromUpdate = false } },
            onChangePassword = viewModel::changePassword,
            passwordRecovery = cn.tonglu.app.ui.profile.PasswordRecovery(identityState.campusIdentity?.email,
                viewModel::registrationCaptcha, viewModel::sendPasswordResetCode, viewModel::resetOwnPassword),
            onAcademicSync = schedule::syncAcademicNow,
            syncEnabled = profileSyncOn,
            onSyncEnabledChange = { enabled ->
                profileSyncOn = enabled
                schedule.setProfileSyncEnabled(enabled)
                scope.launch {
                    snackbar.showSnackbar(
                        if (enabled) "已开启课表与成绩同步，本机变更会自动上传"
                        else "已关闭同步。云端已保存的副本不会删除，需要时再打开即可",
                    )
                }
            },
            onLogout = { clearSchedule -> viewModel.logout(clearSchedule) },
            onClearSchedule = schedule::clearCourses,
            onCampusVerification = { showVerification = true },
            onOpenAccountSettings = { showAccountSettings = true },
            onOpenCourseNotes = { courseNotesFromStorage = true; showCourseNotes = true },
            onOpenTrustLevel = { showTrustLevel = true },
            onOpenLaboratory = { showLaboratory = true },
            onLocalDataRestored = schedule::reloadLocal,
            glassNav = glassNavSetting,
            onGlassNavChange = onGlassNavChange,
            predictiveBack = predictiveBackSetting,
            onPredictiveBackChange = { enabled ->
                predictiveBackSetting = enabled
                OverlayMotion.setEnabled(context, enabled)
            },
            examCountdown = examCountdown,
            onExamCountdownChange = { enabled ->
                examCountdown = enabled
                cn.tonglu.app.data.exam.ExamSettings.setEnabled(context, enabled)
            },
            ownerKey = state.session?.userId?.takeIf { it.isNotBlank() }
                ?: state.session?.username?.takeIf { it.isNotBlank() }
                ?: cn.tonglu.app.data.SessionStore.LOCAL_OWNER,
            remindEnabled = remindEnabled,
            onRemindEnabledChange = { enabled ->
                remindEnabled = enabled
                scheduleStore.remindEnabled = enabled
                if (enabled) askNotificationsIfNeeded(userInitiated = true)
                runCatching { ClassReminder.scheduleAllAsync(context) }
            },
            remindLead = remindLead,
            onRemindLeadChange = { lead ->
                remindLead = lead
                scheduleStore.remindLeadMinutes = lead
                runCatching { ClassReminder.scheduleAllAsync(context) }
            },
            onEditPeriods = { showPeriodEditor = true },
            onRestoreImportPrompt = {
                scope.launch {
                    val ok = homePromptStore.reset()
                    snackbar.showSnackbar(
                        if (ok) "首页会重新显示「开始使用」" else "没写成，请再点一次",
                    )
                }
            },
        )
    }

    val activityKind = profileActivityPage
    val activitySession = state.session
    if (activityKind != null && activitySession != null && profileHistory != null) {
        val activity = when (activityKind) {
            ProfileActivityKind.History -> profileHistory
            ProfileActivityKind.Likes -> rememberProfileActivity(viewModel, activitySession, true, activityKind,
                profileActivityRevision + staffState.staffRevision)
        }
        OverlayLayerHost(onClose = { closeLayer { profileActivityPage = null } }, backEnabled = !activity.deleting) { requestClose ->
            ProfileActivityPage(activityKind, activity, viewModel, activitySession.sessionId,
                onOpenPost = { profilePost = it }, onClose = requestClose)
        }
    }
    if (showTopicHistory) {
        ProfileTopicHistory(state, viewModel, openListeningMaterial, onClose = { closeLayer { showTopicHistory = false } })
    }

    if (showPeriodEditor) PeriodEditorDialog(
        onDismiss = { closeLayer { showPeriodEditor = false } },
        courses = scheduleState.courses,
        onSave = { slots ->
            scheduleStore.savePeriodTable(slots)
            closeLayer { showPeriodEditor = false }
            runCatching { ClassReminder.scheduleAllAsync(context) }
            scope.launch {
                snackbar.showSnackbar(if (slots == null) "已恢复教务默认作息" else "作息时间表已更新，课表与课前提醒同步生效")
            }
        },
    )
    // ============================================================
    //  全屏层（画在主内容之上）
    // ============================================================
    // ⚠️ 这些块以前是「if (showX) { 层(); return }」，写在主内容**前面**。
    // 那样主内容压根不会被组合，层底下什么都没有 —— 用户报的「无法显示上一页」
    // 就是这个结构造成的（docs/BUGS.md N5）。现在改成主内容的**后置兄弟**：
    // Compose 根节点本身就是 Box 语义，后写的画在上面，所以观感完全不变，
    // 但下层从此是真的画着东西的，跟手位移时能看见它。
    //
    // ⚠️ 由此带来的一条行为变化（有意为之，别当 bug 修）：主内容在层打开期间
    // **一直组合着**，所以上面那两个一次性弹窗（同步告知 / 考试详情）也会继续存在，
    // 它们是独立 Window，会画在全屏层上面。
    //
    // ⚠️ 别再把 return 加回来：一加回来下层就又空了，而且不会有任何编译错误。
    if (timetableAppearanceOpen && timetableAppearance != null) {
        CompositionLocalProvider(LocalCourseColors provides courseColors) {
            cn.tonglu.app.ui.timetable.TimetableAppearanceScreen(
                timetableAppearance, scheduleState.courses, scheduleState.termStart, scheduleState.currentWeek,
                onClose = { timetableAppearanceOpen = false },
            )
        }
    }
    if (showGlobalSearch) key(diaryOwner, schools?.school?.id) {
        OverlayLayerHost(onClose = { closeLayer { showGlobalSearch = false } }, fadeIfOriginMissing = true) { requestClose ->
            val sessionId = state.session?.sessionId
            GlobalSearchScreen(
                owner = diaryOwner, courses = scheduleState.courses, week = scheduleState.currentWeek,
                preferences = toolPreferences,
                classroomsEnabled = schools?.school.usesLiaodongData() && schools?.access(SchoolFeature.CLASSROOM)?.canOpen == true,
                remote = if (sessionId == null || state.previewMode || schools?.assignmentReady != true ||
                    schools.assignment.school == null || schools.school?.id != schools.assignment.school?.id) null
                    else { q -> viewModel.communityAuthorized(sessionId) { globalSearch(it, q) } },
                onClose = requestClose,
                onTool = { closeLayer { showGlobalSearch = false; openCatalogTool(it) } },
                onCourse = { closeLayer {
                    showGlobalSearch = false
                    timetableCourseId = it
                    openTimetable()
                    timetableRequest++
                } },
                onBook = { closeLayer { showGlobalSearch = false; booksAccess?.open(BooksEntry(id = it)) } },
                onPost = { closeLayer { showGlobalSearch = false; homeFeaturedPostId = it } },
            )
        }
    }
    if (showAllTools) {
        OverlayLayerHost(onClose = { closeLayer { showAllTools = false } },
            modifier = Modifier.homeFloorPaper(floorState)) { requestClose ->
            AllToolsScreen(toolPreferences, ::openCatalogTool, requestClose, openingServiceId,
                onAiSearch = { toolsAiQuery = it }, onLaboratory = { showLaboratory = true })
        }
    }
    if (showCampusWebsites && schools?.school.hasCampusSites()) {
        OverlayLayerHost(onClose = { closeLayer { showCampusWebsites = false } }) { requestClose ->
            CampusWebsitesScreen(toolPreferences, openTool, requestClose)
        }
    }
    if (showClassroom && schools?.school.usesLiaodongData() && schools?.access(SchoolFeature.CLASSROOM)?.canOpen == true) {
        OverlayLayerHost(onClose = { closeLayer { showClassroom = false } }) { requestClose ->
            ClassroomScreen(requestClose)
        }
    }
    val closeLearningTool: () -> Unit = { closeLayer { learningTool = null } }
    when (val destination = learningTool) {
        ToolDestination.Page.Questions -> key(diaryOwner) {
            QuizFloor(diaryOwner, examStore, pulledQuizFloor, floorState, viewModel.learning::schedulePracticeSync,
                close = closeLearningTool, onLogin = viewModel::openLoginFromQuizFloor)
        }
        ToolDestination.Page.Library, ToolDestination.Page.ResumeReading -> OverlayLayerHost(onClose = closeLearningTool) { requestClose ->
            learningScreen(destination, requestClose)
        }
        ToolDestination.Page.English, ToolDestination.Page.PersonalLibrary -> learningScreen(destination, closeLearningTool)
        else -> Unit
    }
    importedCourse?.let { course ->
        CourseBankScreen(diaryOwner, course, viewModel.learning::schedulePracticeSync) { importedCourse = null }
    }
    if (showCourseImport) {
        val store = remember(diaryOwner) { CourseBankStore(context, diaryOwner) }
        CourseUpload(store, "", null, close = { showCourseImport = false },
            onPracticeChanged = viewModel.learning::schedulePracticeSync, published = {
            showCourseImport = false
            importedCourse = it
        })
    }
    if (toolsAiQuery != null) learningScreen(null) { closeLayer { toolsAiQuery = null } }
    if (showCourseNotes) CourseNotesPicker(scheduleState.courses,
        onOpenTimetable = { closeLayer { showCourseNotes = false; courseNotesFromStorage = false; openTimetable() } },
        onClose = { closeLayer { showCourseNotes = false; courseNotesFromStorage = false } },
        backLabel = if (courseNotesFromStorage) "返回我的" else "返回学习页",
    )

    if (showFileTransfer) {
        // 文件互传自带 Dialog 和返回动画，不能再套不透明宿主挡住首页。
        LocalSendScreen(onClose = { closeLayer { showFileTransfer = false } })
    }

    if (showNetdisk) {
        NetdiskScreen(onClose = { closeLayer { showNetdisk = false } }, viewModel = viewModel)
    }
    if (showVerification) {
        // 认证是一个表单页，没有独立返回层级；返回统一交给宿主跟手关闭。
        OverlayLayerHost(
            onClose = { closeLayer { showVerification = false; openVerificationEmail = false } },
            backEnabled = true,
            dialog = showAccountSettings,
        ) { requestClose ->
            CampusVerificationScreen(state, viewModel,
                onBack = requestClose,
                onLogin = { closeLayer { showVerification = false; openVerificationEmail = false; viewModel.openLogin() } },
                openEmail = openVerificationEmail, openChsi = openVerificationChsi)
        }
    }
    if (showScheduleImport) {
        LaunchedEffect(scheduleImportSession.hidden, scheduleImportSession.saved, scheduleImportSession.metadataReady) {
            if (scheduleImportSession.hidden && scheduleImportSession.saved && scheduleImportSession.metadataReady) {
                schedule.reloadLocal()
                showScheduleImport = false
                importBoth = false
            }
        }
        OverlayLayerHost(
            dialog = scanImport,
            backEnabled = !scheduleImportChildOpen && !scheduleImportSession.hidden,
            hidden = scheduleImportSession.hidden,
            onClose = {
                closeLayer {
                    schedule.reloadLocal()
                    showScheduleImport = false
                    scanImport = false
                    if (importBoth && jointScheduleSaved) showScoreImport = true else importBoth = false
                }
            },
        ) { requestClose ->
            ScheduleImportScreen(
                onClose = requestClose,
                session = scheduleImportSession,
                onMetadata = { schedule.refreshImportedMetadata() },
                onFailure = { message ->
                    if (scheduleImportSession.hidden) scope.launch {
                        val result = snackbar.showSnackbar(
                            message = message,
                            actionLabel = "返回导入",
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) scheduleImportSession.hidden = false
                    }
                },
                onChildVisibilityChanged = { scheduleImportChildOpen = it },
                startWithFile = startScheduleWithFile,
                startWithScan = scanImport,
                // 连着导成绩时不跳走，关掉这层就会进成绩导入。
                onViewSchedule = if (importBoth) null else ({
                    closeLayer {
                        schedule.reloadLocal()
                        showScheduleImport = false
                        openTimetable()
                    }
                }),
                onSave = { courses, replace, done ->
                    schedule.importCourses(courses, replace) { ok, message ->
                        if (ok) {
                            jointScheduleSaved = true
                            runCatching { ClassReminder.scheduleAllAsync(context) }
                            scope.launch { snackbar.showSnackbar("课表已更新：$message") }
                        }
                        done(ok, message)
                    }
                },
                onSaveExternal = { data, replace, done ->
                    schedule.importCourses(data.courses, replace, data) { ok, message ->
                        // 通用导入只接课程，不把其他学校送进辽东学院的成绩登录流程。
                        if (ok) { jointScheduleSaved = false; importBoth = false }
                        done(ok, message)
                    }
                },
            )
        }
    }

    // 成绩：全屏查询页 / 全屏导入页（和课表共用同一条教务抓取链路）
    if (showScoreImport && schools?.school.usesLiaodongData() && schools?.access(SchoolFeature.SCORE)?.canOpen == true) {
        OverlayLayerHost(onClose = { closeLayer { showScoreImport = false; showScores = true; importBoth = false } }) { requestClose ->
            ScoreImportScreen(
                // 关闭后落到**成绩页**，不是原路退回学习页：用户要的就是「导入完直接看到结论」，
                // 退回学习页只看到一行摘要，还得再点一次才看到哪门没过。
                onClose = requestClose,
                onSave = { records, demo, done ->
                    schedule.saveScores(records, demo) { ok, message ->
                        // 导入成功标 Completed（不是 Dismissed）—— 失败绝不能误标，
                        // 否则用户下次不会被提示，还以为导入好了。
                        if (ok && !demo && importBoth && jointScheduleSaved) {
                            scope.launch { homePromptStore.complete() }
                        }
                        done(ok, message)
                    }
                },
            )
        }
    }
    if (showScores) {
        OverlayLayerHost(onClose = { closeLayer { showScores = false } }) { requestClose ->
            ScoreScreen(
                records = scheduleState.scores,
                lastImport = scheduleState.lastScoreImport,
                isDemo = scheduleState.scoreSource == "demo",
                // onImport 是「换到下一层」而不是「返回」，保持原样立刻切换；
                // 只有返回路径（onBack）走带退出动画的 requestClose。
                onImport = {
                    openSchoolFeature(SchoolFeature.SCORE) {
                        closeLayer { showScores = false; showScoreImport = true }
                    }
                },
                onClear = { schedule.clearScores() },
                admissionYear = admissionYear.takeIf { it > 0 },
                onAdmissionYearChange = { year ->
                    admissionYear = year ?: 0
                    settingsPrefs.edit().putInt(admissionYearKey, admissionYear).apply()
                },
                onBack = requestClose,
            )
        }
    }

    // 考试日历与竞赛共用学习页和工具页入口。
    if (showExamCalendar) {
        OverlayLayerHost(
            onClose = { closeLayer { showExamCalendar = false } },
            fadeIfOriginMissing = true,
        ) { requestClose ->
            ExamCalendarScreen(
                store = examStore,
                onClose = requestClose,
                // 「去备考」携带对应的英语中心路由。
                onOpenStudy = { event ->
                    val route = cn.tonglu.app.ui.exam.ExamLink.resolve(event.subjectKey).route
                    closeLayer {
                        showExamCalendar = false
                        if (route != null) { englishRoute = route; learningTool = ToolDestination.Page.English }
                    }
                },
                onOpenLibrary = {
                    closeLayer { showExamCalendar = false; learningTool = ToolDestination.Page.Library }
                },
            )
        }
    }

    // api 为 null（未配置服务器）时不进这一层 —— 里面每个请求都要它。
    viewModel.apiOrNull()?.let { api ->
        if (showCompetitions) {
            // 2026-10-06 修「按返回直接退桌面」：这层原先裸调用（Column 直排、不接返回键），
            // 返回 fall through 到 Activity 默认行为 = finish()。包进 OverlayLayerHost 后
            // 返回键 / 预测性返回 / 左滑跟手 / 进出场动画一次到位（与考试日历同一套）。
            OverlayLayerHost(onClose = { closeLayer { showCompetitions = false; linkedCompetition = null } }) { requestClose ->
                key(schools?.school?.id) {
                    CompetitionScreen(
                        api = api,
                        // 订阅要跟着账号走；未登录时页面只读（按钮显示「登录后可订阅」）。
                        bearer = state.session?.let { "Bearer ${it.token}" },
                        onClose = requestClose,
                        initialEventId = linkedCompetition,
                        // 「查看原公告」走 App 内浏览器 —— 同 CampusBrowserScreen 那条路，
                        // 不在外部浏览器里开（用户刚看的是校内赛事，跳出去容易断上下文）。
                        onOpenUrl = { url -> browserUrl = url; browserTitle = "竞赛公告"; browserDesktop = false },
                    )
                }
            }
        }
    }
    // 公告浏览器必须在竞赛层之上，关闭后仍回到原来的竞赛页。
    if (browserTarget != null) {
        CampusBrowserScreen(
            url = browserTarget, initialDesktopMode = browserDesktop,
            title = browserTitle,
            onClose = { closeLayer { browserUrl = null } },
        )
    }
    // 校园地图（2026-10-10）：放在浏览器后面，正常只它自己单独一层；
    // 用户点「原页」跳浏览器时，arm 一次后关地图 + 开浏览器，浏览器会盖在地图上。
    // 🔴 必须包 OverlayLayerHost：不包的话系统返回键会一路 finish 掉 Activity（S57 同款），
    // 而且没有退场动画、没有穿透守卫 —— 项目里其余全屏层全都走这一套。
    if (showCampusMap && schools?.school.usesLiaodongData() && schools?.access(SchoolFeature.MAP)?.canOpen == true) {
        OverlayLayerHost(onClose = { closeLayer { showCampusMap = false; campusMapOrigin = null } }) { requestClose ->
            CampusMapScreen(
                onClose = requestClose,
                onOpenUrl = { url, title ->
                    OverlayDismissGuard.arm()
                    showCampusMap = false
                    campusMapOrigin?.let(LaunchOrigin::arm)
                    campusMapOrigin = null
                    browserUrl = url
                    browserTitle = title
                    browserDesktop = false
                },
            )
        }
    }

    // 「我的等级」/「我的消息」（docs/plan/66）。放在最后，与其它全屏层同一个兄弟位置。
    //
    // 🔴 关层一律走 closeLayer：漏掉 OverlayDismissGuard.arm() 就会在关掉这一下的
    // 瞬间把点击穿透到刚露出来的顶栏（用户点名的「点返回时同时点到了搜索框」）。
    if (showAccountSettings || mustChangePassword) {
        AccountSettingsScreen(
            state = state,
            campusIdentity = identityState.campusIdentity,
            myLevel = noticeState.myLevel,
            onAvatar = viewModel::uploadAvatar,
            onSetDisplayName = viewModel::setDisplayName,
            onOpenMyLevel = { showMyLevel = true },
            onCampusVerification = { showVerification = true },
            onOpenCampusEmail = { openVerificationEmail = true; showVerification = true },
            onChangePassword = viewModel::changePassword,
            passwordRecovery = cn.tonglu.app.ui.profile.PasswordRecovery(identityState.campusIdentity?.email,
                viewModel::registrationCaptcha, viewModel::sendPasswordResetCode, viewModel::resetOwnPassword),
            onLogin = viewModel::openLogin,
            onClose = { closeLayer { showAccountSettings = false } },
            forcePasswordChange = mustChangePassword,
            onForcedBack = { viewModel.showNotice("请先设置新密码") },
        )
    }
    if (showMyLevel) {
        OverlayLayerHost(onClose = { closeLayer { showMyLevel = false } },
            dialog = showAccountSettings) { requestClose ->
            MyLevelScreen(
                load = notices::loadMyLevel,
                onToggleGrowth = notices::setGrowthOptOut,
                onClose = requestClose,
            )
        }
    }
    if (showTrustLevel) {
        OverlayLayerHost(onClose = { closeLayer { showTrustLevel = false } }) { requestClose ->
            cn.tonglu.app.ui.community.CommunityRulesPage(viewModel, state.session?.sessionId, requestClose, showTrustFirst = true)
        }
    }
    profileContent?.let { content ->
        LaboratoryCommunityScreen(
            state, viewModel, onClose = { profileContent = null }, onOpenMaterial = openListeningMaterial,
            profileContent = content,
        )
    }
    if (notificationsOpen && notificationInbox != null) {
        NotificationCenter(
            inbox = notificationInbox,
            onClose = { closeLayer { notificationsOpen = false } },
            onOpenPost = { post ->
                profilePost = ProfilePostTarget(post.id, post.clubId?.let { cn.tonglu.app.data.ClubPostRef(it, post.channelId) })
            },
        )
    }
    val standalonePost = profilePost ?: homeFeaturedPostId?.let { ProfilePostTarget(it, null) }
    standalonePost?.let { post -> key(post) {
        LaboratoryCommunityScreen(
            state, viewModel, onOpenMaterial = openListeningMaterial,
            onClose = {
                if (profilePost == null) homeFeaturedPostId = null
                else {
                    profilePost = null
                    profileActivityRevision++
                }
            },
            profileContent = ProfileCommunityContent.Detail, initialPostId = post.id, initialPostClubRef = post.club,
        )
    } }
    if (showLaboratory) {
        OverlayLayerHost(onClose = { closeLayer { showLaboratory = false; laboratoryFocusId = null } }) { requestClose ->
            LaboratoryScreen(toolPreferences, laboratoryFocusId, requestClose)
        }
    }
    if (staffReviewOpen && staffSessionId != null) {
        OverlayLayerHost(onClose = { closeLayer { staffReviewOpen = false } }) { requestClose ->
            StaffReviewScreen(
                viewModel, staffSessionId, staffState.staffRevision,
                canReviewCompetitions = state.session?.staffRole == "SUPER_ADMIN",
                onClose = requestClose,
            )
        }
    }
    if (showNotices) {
        OverlayLayerHost(onClose = { closeLayer { showNotices = false } }) { requestClose ->
            NoticesScreen(
                items = noticeState.notices,
                load = notices::loadNotices,
                markRead = notices::markNoticeRead,
                onClose = requestClose,
                onOpenBook = { booksAccess?.open(BooksEntry(id = it)) },
            )
        }
    }
    if (showQrLogin) {
        OverlayLayerHost(onClose = { closeLayer { showQrLogin = false } }) { requestClose ->
            cn.tonglu.app.ui.qrlogin.QrLoginScreen(
                viewModel = viewModel,
                onClose = requestClose,
            )
        }
    }

    if (booksEntry != null && booksAccess != null) {
        BooksHost(
            entry = booksEntry,
            access = booksAccess,
            state = state,
            campusIdentity = identityState.campusIdentity,
            schedule = schedule,
            onClose = { closeLayer(onCloseBooks) },
            onLogin = { closeLayer { onCloseBooks(); viewModel.openLogin() } },
            onChanged = onBooksChanged,
        ) { requestClose ->
            CampusVerificationScreen(state, viewModel, onBack = requestClose, onLogin = viewModel::openLogin)
        }
    }

    schoolFeaturePage?.let { page ->
        OverlayLayerHost(onClose = { closeLayer { schoolFeaturePage = null } }) { requestClose ->
            val submit: (suspend (SubmitSchoolRequest) -> SchoolRequestReceipt)? = state.session?.sessionId?.let { sessionId ->
                { request -> viewModel.communityAuthorized(sessionId) { submitSchoolRequest(page.school.id, it, request) } }
            }
            SchoolRequestScreen(page, requestClose, onLogin = { closeLayer { viewModel.openLogin() } }, onSubmit = submit)
        }
    }
    SchoolOverlays(viewModel, state.session?.sessionId, dialog = booksEntry?.course != null) {
        openVerificationChsi = true
        showVerification = true
    }

    LocalPublishGate.current?.let { gate -> PublishGateDialog(gate) { showVerification = true } }

    DiaryNavigation(diary, diaryRoutes, openDiary, writeFocusRequest = diaryWriteFocusRequest) { route ->
        if (diaryRoutes.lastOrNull() == route) closeLayer { diaryRoutes = ArrayList(diaryRoutes.dropLast(1)) }
    }

}

/** 顶栏头像直达个人资料，未登录时进入登录。 */
@Composable
internal fun TopBarAvatar(name: String?, path: String?, enabled: Boolean, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = if (name == null) "注册或登录" else "个人资料" },
        contentAlignment = Alignment.Center,
    ) {
        UserAvatar(name, path, Modifier.size(size - 4.dp))
    }
}

internal val LocalLiquidTabsEnabled = staticCompositionLocalOf { false }

private fun Modifier.navigationSlot(active: Boolean, isSelected: Boolean): Modifier =
    then(if (active) Modifier else Modifier.alpha(.38f)).semantics { selected = isSelected }

@Composable
internal fun CoolapkNavigationBar(
    tabs: List<String>,
    filledIcons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    outlinedIcons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    material: BottomBarMaterial = BottomBarMaterial(false, AppColors.SurfaceOpaque, AppColors.Divider),
    enabled: (Int) -> Boolean = { true },
    descriptions: List<String> = tabs,
) {
    val appGlass = material.appGlass
    val dark = GlassTokens.DarkGlass
    val shape = RoundedCornerShape(GlassBottomTokens.CornerDp.dp)
    val position = if (dark) {
        animateFloatAsState(selectedTab.toFloat(), navigationTabSpring(), label = "bottom-opaque-indicator")
    } else null
    Surface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = GlassTokens.BarSideMarginDp.dp, vertical = GlassTokens.BarVerticalMarginDp.dp)
            .widthIn(max = (tabs.size * GlassBottomTokens.NavigationSlotWidthDp + 8f).dp)
            .fillMaxWidth()
            .then(if (appGlass) Modifier.appSurface(AppSurfaceCapsule, backdrop = null)
                else if (material.outline != null) Modifier.border(.5.dp, material.outline, shape)
                else if (dark) Modifier.darkNavigationBorder(shape) else Modifier),
        color = material.fill,
        shape = shape,
        shadowElevation = if (appGlass || !ThemeCanvas.wallpaperActive) 0.dp else 4.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(GlassTokens.BarPanelHeightDp.dp)
                .then(if (position != null && !appGlass) Modifier.drawBehind {
                    val slotWidth = size.width / tabs.size
                    val index = if (layoutDirection == LayoutDirection.Ltr) position.value
                        else tabs.lastIndex - position.value
                    val inset = GlassTokens.BarCapsulePaddingVerticalDp.dp.toPx()
                    val horizontalInset = GlassTokens.BarCapsulePaddingHorizontalDp.dp.toPx()
                    val height = size.height - inset * 2f
                    drawRoundRect(
                        GlassTokens.DarkNavigationIndicator,
                        topLeft = Offset(index * slotWidth + horizontalInset, inset),
                        size = Size(slotWidth - horizontalInset * 2f, height),
                        cornerRadius = CornerRadius(height / 2f),
                    )
                } else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, title ->
                val active = enabled(index)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .navigationSlot(active, selectedTab == index)
                        .clickable(
                            enabled = active,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val selected = (position?.value?.roundToInt() ?: selectedTab) == index
                    val tint = if (!ThemeCanvas.wallpaperActive) {
                        if (selected) NavAccent else NavInactive
                    } else if (appGlass) {
                        if (selected) AppColors.TextPrimary else AppColors.TextSecondary
                    } else if (position != null) {
                        GlassTokens.darkNavigationTabTint(GlassTokens.AccentOnGlass, position.value, index)
                    } else if (selected) NavAccent else NavInactive
                    Icon(
                        if (selected) filledIcons[index] else outlinedIcons[index],
                        contentDescription = descriptions[index],
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        title,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlassBottomBar(
    tabs: List<String>,
    filledIcons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    outlinedIcons: List<androidx.compose.ui.graphics.vector.ImageVector>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    backdrop: com.kyant.backdrop.Backdrop,
    hiddenFraction: () -> Float,
    modifier: Modifier = Modifier,
    enabled: (Int) -> Boolean = { true },
    fixedSelection: Boolean = false,
    descriptions: List<String> = tabs,
) {
    LiquidBottomTabs(
        selectedTabIndex = { selectedTab },
        onTabSelected = onSelect,
        backdrop = backdrop,
        tabsCount = tabs.size,
        fixedSelection = fixedSelection,
        dragEnabled = tabs.indices.all(enabled),
        modifier = modifier
            .graphicsLayer {
                // 上滑隐藏 / 下滑出现：整条往下推出屏幕（面板高 + 上下外边距，再留点余量）。
                // 位移后触摸命中也跟着走，收起状态不会被"隔空点到"。
                val travel = GlassTokens.BarPanelHeightDp.dp.toPx() +
                    GlassTokens.BarVerticalMarginDp.dp.toPx() * 2f +
                    10f.dp.toPx()
                translationY = travel * hiddenFraction()
            }
            .widthIn(max = (tabs.size * GlassBottomTokens.NavigationSlotWidthDp + 8f + GlassTokens.BarSideMarginDp * 2f).dp)
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(
                // 外层按标签数限宽；这里仅保留离屏幕边缘的间距。
                horizontal = GlassTokens.BarSideMarginDp.dp,
                vertical = GlassTokens.BarVerticalMarginDp.dp,
            )
            .height(GlassTokens.BarPanelHeightDp.dp),
    ) { visualSelection, visualPosition ->
        val accent = GlassTokens.navigationGlassAccent(GlassTokens.AccentOnGlass, AppColors.TextPrimary)
        tabs.forEachIndexed { index, title ->
            val selected = (visualSelection ?: selectedTab) == index
            val active = enabled(index)
            LiquidBottomTab(index = index, onClick = { onSelect(index) }, enabled = active,
                modifier = Modifier.navigationSlot(active, selected)) {
                val tint = if (visualPosition != null) {
                    val animatedTint by remember(visualPosition, accent, index) {
                        derivedStateOf { GlassTokens.darkNavigationTabTint(accent, visualPosition(), index) }
                    }
                    animatedTint
                } else if (selected) accent else AppColors.TextPrimary
                Icon(
                    if (selected) filledIcons[index] else outlinedIcons[index],
                    contentDescription = descriptions[index],
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    title,
                    color = tint,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else null,
                )
            }
        }
    }
}

/**
 * 顶部搜索栏：酷安那种**平底灰方框**（无描边、10dp 圆角、36dp 高）。
 *
 * 演进过程：用 OutlinedTextField 最矮 56dp，加描边又高又重 → 换成 38dp 的透白胶囊，
 * 在玻璃顶栏上确实"现代"，但用户说太花哨、还是喜欢酷安那种朴素款 → 现在是方框。
 * 圆角刻意只给 10dp（不是 19dp 的全圆角），这是"方框"和"胶囊"观感的分水岭。
 *
 * [backdrop] 非空时走**玻璃方框**：照 skill 的 LiquidSearchBar 做（blur + 折射 + 常驻光影），
 * 但形状用 [RoundedCornerShape] 而不是 [Capsule] —— 用户要的就是"不要胶囊"。
 *
 * @param onGlass 顶栏是不是液态玻璃（影响底色通透度与是否走玻璃渲染）
 * @param backdrop 顶栏玻璃条的 backdrop；非空且 onGlass 时才画玻璃
 */
@Composable
internal fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onGlass: Boolean = false,
    backdrop: Backdrop? = null,
    /** 回车或点搜索图标时提交，例如全部工具里的 AI 检索。 */
    onSubmit: (() -> Unit)? = null,
    /**
     * 是否响应触摸。顶栏处于「返回穿透」冷却期时传 false（见 [OverlayDismissGuard]）。
     * 关掉的是**触摸**，不是显示 —— 搜索词和样式照常，只是这一小会儿点它没反应。
     */
    enabled: Boolean = true,
    hint: String = "搜索当前页面",
    headerColors: HeaderSearchColors? = null,
    appGlass: Boolean = false,
    focusOnOpen: Boolean = false,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    minHeight: Dp? = null,
) {
    // 聚焦时把占位文案收掉，否则光标会压在第一个字上
    var focused by remember { mutableStateOf(false) }
    // 搜索框跟随应用主题，外层顶栏负责磨砂。
    val dark = GlassTokens.DarkGlass
    val flat = if (dark) Color(0xFF2A2C31) else Color(0xFFF0F1F4)
    val shape = RoundedCornerShape(GlassTokens.SearchCornerDp.dp)
    val hintInk = headerColors?.ink ?: if (onGlass || appGlass) AppColors.TextSecondary else Muted
    val fieldFill: Modifier = if (appGlass) {
        Modifier.clip(shape).background(GlassTokens.SearchFieldFill)
    } else if (onGlass && backdrop != null) {
        // The outer bar supplies the frost; keep the field a quiet rounded inset.
        Modifier.clip(shape).background(AppColors.SurfaceGlass)
    } else {
        // 非玻璃模式：老老实实一块实色方框
        Modifier.clip(shape).background(headerColors?.fill ?: fieldColor(onGlass, flat))
    }
    val decor = fieldFill.border(1.dp, if (focused) AppColors.Accent else hintInk.copy(alpha = .30f), shape)
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(focusOnOpen) {
        if (focusOnOpen) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    val canSubmit = onSubmit != null
    val rowHeight = when {
        canSubmit -> 48.dp
        minHeight != null -> maxOf(GlassTokens.TopControlDp.dp, minHeight)
        else -> GlassTokens.TopControlDp.dp
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val controlHeight = GlassTokens.TopControlDp.dp
        // 点击区可以比看得见的框高：底框按主题控件高度居中画。
        val inset = rowHeight > controlHeight
        if (inset) Box(Modifier.matchParentSize().padding(vertical = (rowHeight - controlHeight) / 2).then(decor))
        Row(
            Modifier.then(if (inset) Modifier else decor)
                .fillMaxWidth().height(rowHeight)
                .padding(start = if (canSubmit) 1.dp else if (leading != null) 0.dp else 12.dp,
                    end = if (trailing != null) 2.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke(this)
            if (onClick != null) {
                Row(
                    Modifier.weight(1f).fillMaxHeight().testTag("MainSearchOpen")
                        .launchClickable("global-search", 20.dp, enabled, onClick),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Search, null, modifier = Modifier.size(18.dp), tint = hintInk)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(hint, color = hintInk, fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            } else {
                // 提交按钮有独立点击区，背景使用主题控件高度。
                Box(
                    if (onSubmit != null) Modifier.size(48.dp).clip(CircleShape)
                        .clickable(enabled = enabled, role = Role.Button, onClick = onSubmit)
                    else Modifier.size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = if (canSubmit) "搜索" else null,
                        modifier = Modifier.size(18.dp), tint = hintInk)
                }
                if (!canSubmit) Spacer(Modifier.width(6.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && !focused) {
                        Text(hint, color = hintInk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        // enabled=false → 这一小会儿点不进去、也拿不到焦点（返回穿透那一下落空）
                        enabled = enabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { focused = it.isFocused }
                            .semantics { if (value.isEmpty()) contentDescription = hint },
                        singleLine = true,
                        textStyle = TextStyle(color = headerColors?.ink ?: NavInk, fontSize = 13.sp),
                        cursorBrush = SolidColor(headerColors?.ink ?: if (onGlass) GlassTokens.AccentOnGlass else Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = {
                            onSubmit?.invoke(); focusManager.clearFocus()
                        }),
                    )
                }
                if (value.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    // 清除按钮：原来 16dp / 浅灰底 / 11dp 白叉，几乎看不见（用户点名）。加大加深。
                    Box(
                        Modifier
                            .size(GlassTokens.SearchClearSizeDp.dp)
                            .clip(CircleShape)
                            .then(if (headerColors == null && !appGlass) Modifier.background(
                                if (dark) Color(0xFF4A4E57) else Color(0xFF9AA1AC),
                            ) else Modifier)
                            .clickable(enabled = enabled) { onValueChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "清空",
                            modifier = Modifier.size(GlassTokens.SearchClearIconDp.dp),
                            tint = headerColors?.ink ?: if (appGlass) AppColors.TextSecondary else Color.White)
                    }
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
internal fun filledSearchFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = GlassTokens.SearchFieldFill,
    unfocusedContainerColor = GlassTokens.SearchFieldFill,
    disabledContainerColor = GlassTokens.SearchFieldFill,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)

/** 非玻璃模式下搜索框的实色底。抽出来只为让上面的分支读起来短一点。 */
private fun fieldColor(onGlass: Boolean, flat: Color): Color =
    if (onGlass) flat.copy(alpha = 0.94f) else flat

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseDialog(
    onDismiss: () -> Unit,
    onSave: (CreateCourseRequest, onSaved: () -> Unit) -> Unit,
    onEditPeriods: () -> Unit,
    initial: CourseDto?,
    saving: Boolean = false,
    saveError: String? = null,
) {
    if (initial == null) {
        var dirty by remember { mutableStateOf(false) }
        var discardRequest by remember { mutableIntStateOf(0) }
        OverlayLayerHost(
            onClose = onDismiss,
            dialog = true,
            backEnabled = !saving,
            // 保存中由 backEnabled 和返回键拦住；这里读 saving 会拿到旧值，保存成功后反而关不掉。
            beforeClose = {
                if (dirty) discardRequest++
                !dirty
            },
        ) { requestClose ->
            AddCourseScreen(
                slots = PeriodTable.slots(),
                saving = saving,
                saveError = saveError,
                onBack = requestClose,
                onEditPeriods = onEditPeriods,
                onSave = onSave,
                onDirtyChange = { dirty = it },
                discardRequest = discardRequest,
            )
        }
        return
    }
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var teacher by remember(initial.id) { mutableStateOf(initial.teacher.orEmpty()) }
    var location by remember(initial.id) { mutableStateOf(initial.location.orEmpty()) }
    var weekday by remember(initial.id) { mutableIntStateOf(initial.weekday) }
    var start by remember(initial.id) { mutableStateOf(initial.startPeriod.toString()) }
    var end by remember(initial.id) { mutableStateOf(initial.endPeriod.toString()) }
    var weekMode by remember(initial.id) { mutableStateOf(if (initial.weeks.isNotEmpty()) WeekSpec.CUSTOM else WeekSpec.EVERY) }
    var startWeek by remember(initial.id) { mutableStateOf(initial.startWeek.toString()) }
    var endWeek by remember(initial.id) { mutableStateOf(initial.endWeek.toString()) }
    var customWeeks by remember(initial.id) { mutableStateOf(initial.weeks.joinToString(",")) }
    val scroll = rememberScrollState()
    val nameRequester = remember { BringIntoViewRequester() }
    val periodRequester = remember { BringIntoViewRequester() }
    val weekRequester = remember { BringIntoViewRequester() }
    val saveErrorRequester = remember { BringIntoViewRequester() }
    var scrollTrigger by remember { mutableIntStateOf(0) }
    var scrollTarget by remember { mutableStateOf<BringIntoViewRequester?>(null) }

    val fromPeriod = start.toIntOrNull() ?: 1
    val toPeriod = end.toIntOrNull() ?: fromPeriod
    val fromWeek = startWeek.toIntOrNull() ?: 1
    val toWeek = endWeek.toIntOrNull() ?: fromWeek
    val nameError = if (name.isBlank()) "先写个课程名称" else null
    val periodError = periodRangeError(fromPeriod, toPeriod)
    val weekError = weekRangeError(weekMode, fromWeek, toWeek, customWeeks)
    val periodTime = if (periodError == null) PeriodTable.timeText(fromPeriod, toPeriod).ifBlank { "—" } else "—"
    val previewWeeks = WeekSpec.build(weekMode, fromWeek, toWeek, customWeeks)
    val weekPreview = when {
        weekMode == WeekSpec.CUSTOM && previewWeeks.isEmpty() -> "还没填周次，按 1-8,10,12-16 写"
        weekMode == WeekSpec.EVERY -> "$fromWeek-$toWeek 周 · 每周都上"
        else -> WeekSpec.describe(previewWeeks) + "，共 ${previewWeeks.size} 次课"
    }
    LaunchedEffect(scrollTrigger) {
        if (scrollTrigger > 0) scrollTarget?.bringIntoView()
    }
    LaunchedEffect(saveError) {
        if (saveError != null) saveErrorRequester.bringIntoView()
    }

    OriginAlertDialog(
        modifier = Modifier.imePadding(),
        shape = RoundedCornerShape(24.dp),
        containerColor = AppColors.SurfaceOpaque,
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextPrimary,
        onDismissRequest = { onDismiss() }, dismissEnabled = !saving,
        title = { Text("编辑课程") },
        text = {
            Column(
                Modifier.heightIn(max = 430.dp).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                MiuixTextField(name, { name = it.take(40) }, label = "课程名称", singleLine = true, modifier = Modifier.fillMaxWidth())
                nameError?.let {
                    Text(it, Modifier.bringIntoViewRequester(nameRequester), color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
                MiuixTextField(teacher, { teacher = it.take(20) }, label = "老师（可选）", singleLine = true, modifier = Modifier.fillMaxWidth())
                MiuixTextField(location, { location = it.take(30) }, label = "教室（可选）", singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("星期", color = Muted, style = MaterialTheme.typography.bodySmall)
                    (1..7).forEach { day ->
                        Surface(color = if (weekday == day) Accent else Canvas, shape = CircleShape, modifier = Modifier.clickable { weekday = day }) {
                            Text(
                                "${listOf("一", "二", "三", "四", "五", "六", "日")[day - 1]}",
                                color = if (weekday == day) Color.White else themeColor(Color.DarkGray, AppColors.TextSecondary),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(start, { start = it }, "开始节", Modifier.weight(1f))
                    NumberField(end, { end = it }, "结束节", Modifier.weight(1f))
                }
                periodError?.let {
                    Text(it, Modifier.bringIntoViewRequester(periodRequester), color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "上课时间 $periodTime（跟你的作息表走）",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("周次", color = Muted, style = MaterialTheme.typography.bodySmall)
                    WeekSpec.allModes.forEach { mode ->
                        Surface(
                            color = if (weekMode == mode) Accent else Canvas,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.clickable { weekMode = mode },
                        ) {
                            Text(
                                WeekSpec.modeLabel(mode),
                                color = if (weekMode == mode) Color.White else themeColor(Color.DarkGray, AppColors.TextSecondary),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                if (weekMode == WeekSpec.CUSTOM) {
                    MiuixTextField(
                        customWeeks,
                        { customWeeks = it.take(60) },
                        label = "具体周次，如 1-8,10,12-16",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    weekError?.let {
                        Text(it, Modifier.bringIntoViewRequester(weekRequester), color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(startWeek, { startWeek = it }, "开始周", Modifier.weight(1f))
                        NumberField(endWeek, { endWeek = it }, "结束周", Modifier.weight(1f))
                    }
                    weekError?.let {
                        Text(it, Modifier.bringIntoViewRequester(weekRequester), color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(weekPreview, color = Muted, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onEditPeriods, contentPadding = PaddingValues(0.dp)) {
                    Text(
                        "作息时间表 · 第 1 节 ${PeriodTable.slot(1)?.start ?: "--:--"} 起，点这里改上下课时间",
                        color = Accent,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                // 🔴 不能用写死的深红：深色主题下 `#C92A2A` 压在 `#1D2027` 的面板上只有约 2.6:1，
                //    正文级文字要 ≥4.5:1。`AppColors.Danger` 本来就分浅/深两套，用它。
                saveError?.let {
                    Text(it, Modifier.bringIntoViewRequester(saveErrorRequester), color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pair = buildCourseRequest(
                    name = name,
                    teacher = teacher,
                    location = location,
                    weekday = weekday,
                    startPeriod = fromPeriod,
                    endPeriod = toPeriod,
                    weekMode = weekMode,
                    startWeek = fromWeek,
                    endWeek = toWeek,
                    customWeeks = customWeeks,
                )
                val request = pair.first
                if (request == null) {
                    scrollTarget = when {
                        nameError != null -> nameRequester
                        periodError != null -> periodRequester
                        weekError != null -> weekRequester
                        else -> null
                    }
                    scrollTrigger++
                } else {
                    onSave(request) { closeWith(onDismiss) }
                }
            },enabled=!saving) { Text(if(saving) "保存中…" else "保存") }
        },
        dismissButton = { TextButton(onClick = this::dismiss,enabled=!saving) { Text("取消") } },
    )
}

internal fun periodRangeError(startPeriod: Int, endPeriod: Int): String? = when {
    startPeriod < 1 -> "开始节要从第 1 节起"
    endPeriod < startPeriod -> "结束节不能早于开始节"
    endPeriod > 30 -> "最多支持第 30 节，请检查作息设置"
    else -> null
}

internal fun weekRangeError(weekMode: String, startWeek: Int, endWeek: Int, customWeeks: String): String? {
    if (weekMode != WeekSpec.CUSTOM) {
        if (startWeek < 1) return "开始周要从第 1 周起"
        if (endWeek < startWeek) return "结束周不能早于开始周"
    }
    val weeks = WeekSpec.build(weekMode, startWeek, endWeek, customWeeks)
    if (weekMode == WeekSpec.CUSTOM && weeks.isEmpty()) return "自定义周次要写成 1-8,10,12-16 这样"
    if (weekMode != WeekSpec.EVERY && weeks.isEmpty()) return "这个周次区间里没有课，检查一下"
    return null
}

/**
 * 校验并组装课程请求：返回 (请求, null) 或 (null, 错误提示)。
 * 单双周、自定义周次、节次三处都可能填错，要一句话指出是哪儿。
 */
private fun buildCourseRequest(
    name: String,
    teacher: String,
    location: String,
    weekday: Int,
    startPeriod: Int,
    endPeriod: Int,
    weekMode: String,
    startWeek: Int,
    endWeek: Int,
    customWeeks: String,
): Pair<CreateCourseRequest?, String?> {
    if (name.isBlank()) return null to "先写个课程名称"
    periodRangeError(startPeriod, endPeriod)?.let { return null to it }
    weekRangeError(weekMode, startWeek, endWeek, customWeeks)?.let { return null to it }
    val weeks = WeekSpec.build(weekMode, startWeek, endWeek, customWeeks)
    return CreateCourseRequest(
        name = name.trim(),
        location = location.trim().ifBlank { null },
        teacher = teacher.trim().ifBlank { null },
        weekday = weekday,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        startWeek = weeks.firstOrNull() ?: startWeek,
        endWeek = weeks.lastOrNull() ?: endWeek,
        weeks = weeks,
    ) to null
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    MiuixTextField(value, onChange, modifier, label = label, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

private val CourseDtoSaver: androidx.compose.runtime.saveable.Saver<CourseDto?, Any> =
    listSaver<CourseDto?, Any>(
        save = { course ->
            if (course == null) emptyList()
            else listOf(
                course.id,
                course.name,
                course.teacher.orEmpty(),
                course.location.orEmpty(),
                course.weekday,
                course.startPeriod,
                course.endPeriod,
                course.startWeek,
                course.endWeek,
                ArrayList(course.weeks),
                course.color.orEmpty(),
                course.source.orEmpty(),
            )
        },
        restore = { values ->
            if (values.isEmpty()) null
            else CourseDto(
                id = values[0] as String,
                name = values[1] as String,
                teacher = (values[2] as String).ifBlank { null },
                location = (values[3] as String).ifBlank { null },
                weekday = values[4] as Int,
                startPeriod = values[5] as Int,
                endPeriod = values[6] as Int,
                startWeek = values[7] as Int,
                endWeek = values[8] as Int,
                weeks = (values[9] as List<*>).map { it as Int },
                color = (values[10] as String).ifBlank { null },
                source = (values[11] as String).ifBlank { null },
            )
        },
    )


private fun todayWeekday(): Int {
    val day = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    return if (day == Calendar.SUNDAY) 7 else day - 1
}

private fun todayLabel(): String {
    val calendar = Calendar.getInstance()
    val dayName = listOf("一", "二", "三", "四", "五", "六", "日")[todayWeekday() - 1]
    return "${calendar.get(Calendar.MONTH) + 1}月${calendar.get(Calendar.DAY_OF_MONTH)}日 · 星期$dayName"
}
