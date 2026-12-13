package cn.tonglu.app.ui.learning

import cn.tonglu.app.ui.*
import androidx.activity.compose.BackHandler

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.topBarScrollPx
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.*
import kotlinx.coroutines.launch

@Composable
internal fun LearningScreen(
    search: String, owner: String, topInset: Dp = 0.dp,
    courses: List<cn.tonglu.app.data.CourseDto> = emptyList(),
    onOpenTimetable: () -> Unit = {},
    onClearSearch: () -> Unit = {},
    visible: Boolean = true,
    aiRequest: Int = 0, signedIn: Boolean = false,
    onAsk: suspend (String, List<LearningExcerpt>, String) -> LearningAnswer,
    onTranslate: suspend (String?, List<String>) -> LearningBlockTranslation,
    /** 拉一次在线正文。返回 true 表示本机正文变了，这里会重新读一遍目录。 */
    onSyncFeed: suspend () -> Boolean = { false },
    /** 进度 / 书签 / 笔记有变动。上层用它做防抖后上传云端。 */
    onReadingChanged: () -> Unit = {},
    /** 做题作答记录有变动（题库题 / 材料题都算）。上层用它做防抖后上传云端（T5）。 */
    onPracticeChanged: () -> Unit = {},
    /** 本次阅读停留秒数（plan/66 学习线）。只传秒数，不传读了哪篇。 */
    onReadingSeconds: (Int) -> Unit = {},
    /** 首次学会一个单词（plan/66 学习线 words.learned）。 */
    onWordLearned: () -> Unit = {},
    /** 把一条笔记发到讨论区（从「我的阅读 → 笔记」里点发布）。 */
    onPublishNote: ((title: String, body: String) -> Unit)? = null,
    /**
     * 从广场帖子的资料卡「加入学习」后直接打开某份精听材料（47 §3 P4）。
     * 值变化（非空）时进精听工作区；用完由上层清回 null —— 不清的话用户返回学习页
     * 会被立刻再拉进精听，出不去。
     */
    openListeningMaterial: String? = null,
    /** 上面那个 id 已被消费，请求上层清空。 */
    onListeningMaterialOpened: () -> Unit = {},
    /** 学习页的考试日历入口。 */
    onOpenExamCalendar: () -> Unit = {},
    onOpenCompetitions: () -> Unit = {},
    /**
     * 从考试详情「去备考」过来时，直接打开英语中心的哪个 route（"home"/"words"/"listening"）。
     * 与 openListeningMaterial 同一套路：非空即消费，用完立刻回调清空。
     */
    examStudyRoute: String? = null,
    /** 上面那个 route 已被消费，请求上层清空。 */
    onExamStudyRouteOpened: () -> Unit = {},
    /** 从全部工具直达时，关闭到来源页。 */
    onCloseLibrary: (() -> Unit)? = null,
    onCloseEnglish: (() -> Unit)? = null,
    onClosePersonal: (() -> Unit)? = null,
    onCloseAi: (() -> Unit)? = null,
    resumeReading: Boolean = false,
) {
    val context = LocalContext.current
    val store = remember(owner) { ReadingStore(context, owner) }
    var catalog by remember { mutableStateOf<LearningCatalog?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var libraryOpen by rememberSaveable(owner) { mutableStateOf(onCloseLibrary != null) }
    var personalOpen by rememberSaveable(owner) { mutableStateOf(onClosePersonal != null) }
    var courseNotesOpen by rememberSaveable(owner) { mutableStateOf(false) }
    if (courseNotesOpen) CourseNotesPicker(courses,
        onOpenTimetable = { courseNotesOpen = false; onOpenTimetable() },
        onClose = { courseNotesOpen = false })
    val homeListState = rememberLazyListState()
    var dialog by rememberSaveable(stateSaver = LearningDialogSaver) {
        mutableStateOf<LearningDialog>(when {
            onCloseEnglish != null -> LearningDialog.EnglishHub()
            onCloseAi != null -> LearningDialog.Ai()
            else -> LearningDialog.None
        })
    }
    // Every dismissal and replacement passes through this exit, including child layers.
    val closeDialog: (LearningDialog) -> Unit = { next ->
        OverlayDismissGuard.arm()
        val onClose = onCloseEnglish ?: onCloseAi
        if (next == LearningDialog.None && onClose != null) onClose() else dialog = next
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    /** 进入分类的路径（分类 id 栈）。空 = 目录根视图，显示学科列表。 */
    var focusPath by rememberSaveable { mutableStateOf(listOf<String>()) }
    // 换分类或标签时替换列表状态，避免旧目录的行参与新目录的布局。
    val destination = LibraryDestination(focusPath, tab)
    val libraryListState = key(destination) { rememberLazyListState() }
    /** 进度 / 书签 / 笔记变动后 +1，用来让卡片重算（这些数据不走 Compose 状态）。 */
    var libraryRevision by remember { mutableIntStateOf(0) }
    var favorites by remember(owner) { mutableStateOf(store.favorites) }
    var lastArticle by remember(owner) { mutableStateOf(store.lastArticle) }
    var handledAiRequest by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(aiRequest) { if (aiRequest > handledAiRequest) { handledAiRequest = aiRequest; dialog = LearningDialog.Ai() } }
    // 广场资料卡加入学习后过来：直接进精听工作区的那份材料。
    // 打开后立刻回调清空请求 —— 否则用户从精听返回学习页时又会被拽回去，等于卡住。
    LaunchedEffect(openListeningMaterial) {
        val id = openListeningMaterial ?: return@LaunchedEffect
        dialog = LearningDialog.EnglishHub(route = "listening", initialMaterialId = id)
        onListeningMaterialOpened()
    }
    // 考试详情「去备考」过来：直接落在英语中心的对应分页（四六级是同一个词库，用 words）。
    // 同样立刻回调清空 —— 不清的话从英语中心返回学习页又会被拽进去。
    LaunchedEffect(examStudyRoute) {
        val route = examStudyRoute ?: return@LaunchedEffect
        dialog = LearningDialog.EnglishHub(route = route)
        onExamStudyRouteOpened()
    }
    LaunchedEffect(reload) {
        loadError = false
        try {
            catalog = LearningRepository.load(context)
            // 先把内容显示出来（打包的正文 + 上次缓存的在线正文），再去问服务端有没有新版。
            // 有新版才重新读目录 —— 这一趟是网络请求，不能让首屏等它。
            if (onSyncFeed()) catalog = LearningRepository.load(context)
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
            loadError = true
        }
    }
    val data = catalog ?: LearningCatalog.Empty
    var libraryQuery by rememberSaveable { mutableStateOf("") }
    val catalogQuery = if (onCloseLibrary != null) libraryQuery else search
    // 目录结构变了（比如换了个目录）就退回根视图，免得停在一个不存在的分类上
    LaunchedEffect(data, focusPath) {
        if (focusPath.isNotEmpty() && data.sections.none { it.id == focusPath.last() }) focusPath = emptyList()
    }
    LaunchedEffect(catalogQuery) { libraryListState.scrollToItem(0) }
    val open: (LearningArticle) -> Unit = { article ->
        store.recordOpen(article); libraryRevision++
        dialog = LearningDialog.Reader(article.id, origin = LaunchOrigin.takeContainer())
        lastArticle = article.id; store.lastArticle = article.id
    }
    // 个人书架观察元数据，续读只取最后一章，避免学习主页加载全部书籍的正文。
    val personalRepository = remember(owner) { cn.tonglu.app.data.english.EnglishRepository(context) }
    val personalScope = rememberCoroutineScope()
    val myShelf by remember(owner) { personalRepository.observeMyShelf(owner) }.collectAsState(initial = emptyList())
    var personalLast by remember(owner, lastArticle) { mutableStateOf<LearningArticle?>(null) }
    LaunchedEffect(owner, lastArticle, myShelf.firstOrNull { it.id == lastArticle }?.addedAt) {
        personalLast = null
        if (lastArticle.startsWith("my-")) {
            try { personalLast = personalRepository.myArticle(lastArticle, owner)?.let(personalRepository::toLearningArticle) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (cause: Exception) { android.widget.Toast.makeText(context, cause.message ?: "个人续读记录读取失败", android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    val lastArticleObj = data.articles.firstOrNull { it.id == lastArticle } ?: personalLast
    var resumePending by rememberSaveable { mutableStateOf(resumeReading) }
    LaunchedEffect(lastArticleObj) {
        if (resumePending && lastArticleObj != null) {
            resumePending = false
            open(lastArticleObj)
        }
    }
    val browsing = libraryOpen || catalogQuery.isNotBlank()
    BindMainTopBarScroll { (if (browsing) libraryListState else homeListState).topBarScrollPx() }
    fun closeLibrary() {
        if (libraryQuery.isNotBlank()) libraryQuery = ""
        else if (catalogQuery.isNotBlank()) onClearSearch()
        else if (tab == 0 && focusPath.isNotEmpty()) focusPath = destination.jump(focusPath.lastIndex).path
        else if (onCloseLibrary != null) onCloseLibrary()
        else libraryOpen = false
    }
    val libraryHasHistory = (catalogQuery.isNotBlank() || (tab == 0 && focusPath.isNotEmpty()))
    BackHandler(enabled = visible && browsing && dialog == LearningDialog.None && !personalOpen &&
        (onCloseLibrary == null || libraryHasHistory)) { closeLibrary() }
    // 个人书架始终保留在阅读器下面。读完或返回只关闭正文，不跳进英语或重建书架。
    if (personalOpen) MyReadingScreen(
        owner = owner,
        onClose = { OverlayDismissGuard.arm(); if (onClosePersonal != null) onClosePersonal() else personalOpen = false },
        onOpen = open,
        onReadingHistory = { dialog = LearningDialog.Reading },
    )
    if (onCloseAi != null && catalog == null && !loadError) {
        cn.tonglu.app.ui.OverlayLayerHost(onClose = onCloseAi) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        return
    }
    val openTarget: (LearningDialog.Reader) -> Unit = { target ->
        val origin = LaunchOrigin.takeContainer()
        personalScope.launch {
            try {
                val article = data.articles.firstOrNull { it.id == target.articleId }
                    ?: personalRepository.myArticle(target.articleId, owner)?.let(personalRepository::toLearningArticle)
                    ?: error("文章不存在或不属于当前账号")
                closeDialog(target.copy(origin = origin))
                store.recordOpen(article); libraryRevision++
                lastArticle = article.id; store.lastArticle = article.id
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (cause: Exception) { android.widget.Toast.makeText(context, cause.message ?: "文章无法打开", android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    LearningDialogs(
        dialog = dialog,
        // 记录页只需要标题元数据；个人正文仍由阅读器按当前账号和章节单独读取。
        catalog = if (dialog == LearningDialog.Reading || dialog is LearningDialog.NoteEditor ||
            dialog is LearningDialog.DeleteReading || (dialog as? LearningDialog.Reader)?.parent == LearningDialog.Reading ||
            (dialog as? LearningDialog.Ai)?.reader?.parent == LearningDialog.Reading)
            data.copy(articles = data.articles + myShelf.map(personalRepository::toLearningArticle)) else data,
        store = store, favorites = favorites,
        lastArticle = lastArticleObj, search = search, owner = owner, signedIn = signedIn,
        onAsk = onAsk, onTranslate = onTranslate, onPublishNote = onPublishNote,
        onShow = { dialog = it }, onClose = closeDialog,
        onOpen = openTarget,
        onFavorite = { id, enabled -> store.favorite(id, enabled); favorites = store.favorites },
        onLibraryChanged = { libraryRevision++; lastArticle = store.lastArticle; onReadingChanged() },
        onPracticeChanged = onPracticeChanged,
        onReadingSeconds = onReadingSeconds,
        onWordLearned = onWordLearned,
    )
    if (onCloseEnglish != null || onClosePersonal != null || onCloseAi != null) return

    if (!browsing) {
        val recentProgress = lastArticleObj?.let { store.library.articleProgress(it.id) }
        LearningHome(
            listState = homeListState, topInset = topInset,
            personalCount = myShelf.map { it.documentId ?: it.id }.distinct().size,
            publicCount = catalog?.articles?.count(::isReadableMaterial),
            recent = lastArticleObj, progress = recentProgress?.score ?: 0f,
            finished = recentProgress?.finished == true,
            onPersonal = { personalOpen = true }, onLibrary = { libraryOpen = true },
            onContinue = { lastArticleObj?.let(open) },
            onEnglish = { dialog = LearningDialog.EnglishHub() },
            onFocus = { cn.tonglu.app.ui.focus.PomodoroUi.open() },
            onExams = onOpenExamCalendar, onCompetitions = onOpenCompetitions,
            onCourseNotes = { courseNotesOpen = true }, onOpenTimetable = onOpenTimetable,
        )
        return
    }
    LibraryPages(
        catalog = catalog, library = store.library, revision = libraryRevision, favorites = favorites,
        shelf = myShelf, listState = libraryListState,
        destination = if (onCloseLibrary == null && search.isNotBlank()) LibraryDestination() else destination,
        query = catalogQuery, onQuery = if (onCloseLibrary != null) { value -> libraryQuery = value } else null,
        topInset = topInset, loadError = loadError, onReload = { reload++ },
        resumeEmpty = resumePending && catalog != null && lastArticle.isBlank(),
        onNavigate = { tab = it.tab; focusPath = it.path }, onBack = ::closeLibrary,
        onPersonal = { personalOpen = true }, onHistory = { dialog = LearningDialog.Reading },
        onUpdates = { dialog = LearningDialog.Updates }, onGraph = { dialog = LearningDialog.Graph },
        onOpen = open, onResume = openTarget,
    )
}

/** All learning cards share the same frost/opacity when a wallpaper is enabled. */
internal fun learningCardColor(fallback: Color, tint: Color? = null): Color {
    if (!cn.tonglu.app.ui.theme.ThemeCanvas.wallpaperActive) return fallback
    val base = cn.tonglu.app.ui.AppColors.SurfaceOpaque
    val tinted = if (tint == null) base else androidx.compose.ui.graphics.lerp(base, tint, 0.05f)
    return cn.tonglu.app.ui.theme.ThemeCanvas.resolveCard(tinted, cn.tonglu.app.ui.AppTheme.darkState)
}
