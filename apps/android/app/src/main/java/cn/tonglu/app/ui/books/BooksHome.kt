package cn.tonglu.app.ui.books

import cn.tonglu.app.ui.publishModifier
import cn.tonglu.app.ui.mainHeaderFade
import cn.tonglu.app.ui.glass.MainSearchBar
import cn.tonglu.app.ui.glass.MainSearchMode
import cn.tonglu.app.ui.glass.SearchScopeButton
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.HeaderSearchColors
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.glass.TopEdgeContentLayout
import cn.tonglu.app.ui.glass.topEdgeFade
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolLabel
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun BooksHome(
    repository: BooksMarketSource?,
    course: String?,
    revision: Int,
    onBack: (() -> Unit)?,
    onLogin: () -> Unit,
    onPublish: () -> Unit,
    onMine: () -> Unit,
    onDetail: (String) -> Unit,
    onWanted: (String, String?) -> Unit,
    examples: List<BookListing>? = null,
    onBuyback: (() -> Unit)? = null,
    /** 从通知进来时直接打开快递员的「我发的」(sent) 或「我接的」(taken)。 */
    courierLink: String? = null,
    onCourierOpened: () -> Unit = {},
    navigationBottomInset: Dp = 0.dp,
    onScan: (() -> Unit)? = null,
    backdrop: LayerBackdrop? = null,
    headerBackdrop: LayerBackdrop? = null,
    showAvatar: Boolean = true,
    avatarName: String? = null,
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
) {
    val schools = LocalSchoolNavigation.current
    val referenceSchoolId = schools?.school?.id
    val viewedSchoolId = schools?.viewed?.id
    val mainMarket = onBack == null && examples == null
    var courier by rememberSaveable { mutableStateOf(false) }
    var courierList by rememberSaveable { mutableStateOf(CourierList.Open) }
    LaunchedEffect(courierLink) {
        val link = courierLink ?: return@LaunchedEffect
        courierList = CourierList.entries.firstOrNull { it.key == link } ?: CourierList.Open
        courier = true
        onCourierOpened()
    }
    var selectedRange by rememberSaveable(repository) { mutableStateOf(DEFAULT_BOOK_RANGE) }
    val range = if (referenceSchoolId == null) DEFAULT_BOOK_RANGE else selectedRange
    var mine by rememberSaveable(course) { mutableStateOf(course == null) }
    var activeCourse by rememberSaveable(course) { mutableStateOf(course) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("new") }
    var condition by rememberSaveable { mutableStateOf<BookCondition?>(null) }
    var courseResults by rememberSaveable(course) { mutableStateOf(false) }
    var officialOnly by rememberSaveable { mutableStateOf(false) }
    val browse = activeCourse == null && !courseResults && !officialOnly &&
        query.isBlank() && condition == null && sort == "new"
    val loadMine = mine && !browse && !officialOnly
    val listKeys = arrayOf(repository, loadMine, activeCourse, query, condition, sort, revision, range, referenceSchoolId, viewedSchoolId)
    var attempt by remember(*listKeys) { mutableIntStateOf(0) }
    var cursor by remember(*listKeys) { mutableStateOf<String?>(null) }
    var rows by remember(*listKeys, examples) {
        mutableStateOf(examples.orEmpty())
    }
    var nextCursor by remember(*listKeys) {
        mutableStateOf<String?>(null)
    }
    val load = if (repository == null) null else bookLoad(*listKeys, cursor, attempt) {
        if (cursor == null && query.isNotBlank()) delay(300)
        repository.list(loadMine, activeCourse, query, condition, sort, cursor, range = range, schoolId = viewedSchoolId)
    }
    LaunchedEffect(load?.value) {
        load?.value?.let { page ->
            rows = if (cursor == null) page.items else (rows + page.items).distinctBy(BookListing::id)
            nextCursor = page.nextCursor
        }
    }

    var courseAttempt by remember { mutableIntStateOf(0) }
    val matches = if (repository == null) null else bookLoad(repository, revision, courseAttempt, range, referenceSchoolId, viewedSchoolId) {
        repository.list(myCourses = true, includeReserved = false, limit = 50, range = range, schoolId = viewedSchoolId)
    }
    val courseRows = matches?.value?.items ?: remember(examples) {
        examples.orEmpty().filter { it.book?.courseTags.orEmpty().isNotEmpty() }
    }
    val matchCount = courseRows.size.toString() + if (matches?.value?.nextCursor == null) "" else "+"
    var sessionAttempt by remember { mutableIntStateOf(0) }
    val sessions = if (repository != null && onBuyback != null) bookLoad(repository, revision, sessionAttempt) {
        repository.listBuybackSessions()
    } else null
    val upcoming = sessions?.value?.firstOrNull { it.remaining > 0 }
    val hasBooksAccess = repository != null || examples != null
    val scroll = key(referenceSchoolId) { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    val openCourses = {
        mine = true
        courseResults = true
        officialOnly = false
        scope.launch { scroll.scrollToItem(0) }
        Unit
    }
    val openOfficial = {
        mine = false
        officialOnly = true
        scope.launch { scroll.scrollToItem(0) }
        Unit
    }
    val openAll = {
        val wasOfficial = officialOnly
        mine = false
        officialOnly = false
        courseResults = false
        if (wasOfficial) scope.launch { scroll.scrollToItem(0) }
        Unit
    }
    val scanOrigin = rememberLaunchSource("books-scan-sell", 18.dp, BooksColors.chip)
    val scanAction = onScan ?: LocalBooksAccess.current?.let { access ->
        {
            if (repository == null) onLogin()
            else access.open(BooksEntry(action = BooksAction.Buyback, scanBuybackOnOpen = true))
        }
    }
    val openWanted = { onWanted(query.trim().ifEmpty { activeCourse.orEmpty() }, activeCourse) }
    val coursePreview = courseRows.take(4)
    val officialPreview = remember(rows, coursePreview) {
        (rows + coursePreview).distinctBy(BookListing::id)
            .filter { it.official && it.status == BookListingStatus.ON_SALE }.take(3)
    }
    val showHero = browse && (coursePreview.isNotEmpty() || upcoming != null || officialPreview.isNotEmpty())
    val visible = remember(rows, coursePreview, browse, officialOnly) {
        when {
            officialOnly -> rows.filter(BookListing::official)
            browse -> {
                val featuredIds = coursePreview.mapTo(mutableSetOf(), BookListing::id)
                rows.filterNot { it.id in featuredIds }
            }
            else -> rows
        }
    }
    val filters: @Composable (Modifier) -> Unit = { modifier ->
        val openCourier: (() -> Unit)? = if (mainMarket) ({ courier = true }) else null
        BooksFilters(mine, officialOnly, matchCount.takeIf { matches?.value != null || examples != null },
            openCourses, openAll, condition, { condition = it }, sort, { sort = it }, modifier,
            showFilters = hasBooksAccess, courier = openCourier)
    }
    val onQuery: (String) -> Unit = { if (it.length <= 200) query = it }
    val search: @Composable (Modifier) -> Unit = { modifier ->
        BooksSearch(query, onQuery, modifier)
    }
    val scan: @Composable () -> Unit = {
        if (scanAction != null) BookChip(
            stringResource(R.string.book_scan_sell), { scanOrigin.launch(scanAction) }, Modifier.launchOrigin(scanOrigin),
            leading = { Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(16.dp)) },
        )
    }
    val rangeSelector: @Composable (Boolean) -> Unit = { enabled ->
        BooksScopePicker(
            hasRange = repository != null && referenceSchoolId != null,
            range = range,
            schoolName = schools?.school?.name,
            enabled = enabled,
            onRange = { choice ->
                if (choice != range) {
                    selectedRange = choice
                    scope.launch { scroll.scrollToItem(0) }
                }
            },
            onChangeSchool = { schools?.sheetOpen = true },
        )
    }
    val rangeChips: @Composable (Dp) -> Unit = { gutter ->
        Row(Modifier.padding(horizontal = gutter).horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(BookSize.small), verticalAlignment = Alignment.CenterVertically) {
            if (repository != null && referenceSchoolId != null) BookRange.entries.forEach { choice ->
                BookChip(choice.label, selected = choice == range, onClick = {
                    if (choice != range) {
                        selectedRange = choice
                        scope.launch { scroll.scrollToItem(0) }
                    }
                })
            }
        }
    }
    val ticket: @Composable () -> Unit = {
        if (onBuyback != null) BookBuybackEntry(upcoming, sessions, { sessionAttempt++ }, onBuyback)
    }
    BooksSkin {
        val underlap = backdrop != null
        val topInset = if (underlap) WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() else 0.dp
        val insets = when {
            mainMarket && underlap -> WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            mainMarket -> WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            underlap -> WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            else -> WindowInsets.safeDrawing
        }
        val bottomInset = navigationBottomInset + if (mainMarket)
            WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding() else 0.dp
        BoxWithConstraints(Modifier.fillMaxSize().background(BooksColors.ground).windowInsetsPadding(insets).imePadding()) {
            val wide = maxWidth >= 840.dp && maxWidth > maxHeight - topInset
            val inlineFilters = wide && maxWidth >= 1080.dp
            val gutter = if (wide) BookSize.wideInset else BookSize.inset
            if (mainMarket && courier) {
                key(repository, referenceSchoolId) {
                    CourierHome(repository, courierList, { courierList = it }, onLogin, { courier = false }, topInset, bottomInset,
                        gutter, backdrop, headerBackdrop)
                }
                return@BoxWithConstraints
            }
            val publishAvailable = hasBooksAccess || onBack == null
            val columns = bookCoverColumns(maxWidth.value.toInt())
            val courses = if (browse) coursePreview else emptyList()
            val posters = remember(visible, columns) { distinctBookPosters(visible.map(BookListing::poster), columns) }
            val coursePosters = remember(courses, columns) { distinctBookPosters(courses.map(BookListing::poster), columns) }
            TopEdgeContentLayout(underlap, header = {
                val header = if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier
                if (mainMarket) {
                    MainSearchBar(
                        backdrop = backdrop,
                        topInset = topInset,
                        modifier = Modifier.mainHeaderFade().then(header),
                        showAvatar = showAvatar,
                        avatarName = avatarName,
                        avatarPath = avatarPath,
                        onAvatarClick = onAvatarClick,
                        showNotifications = true,
                        notificationCount = notificationCount,
                        onOpenNotifications = onOpenNotifications,
                        scope = rangeSelector,
                        searchMode = MainSearchMode.Edit(query, onQuery),
                        searchHint = "搜书名",
                        trailing = scanAction?.let { action ->
                            { enabled ->
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .launchOrigin(scanOrigin)
                                        .clickable(enabled = enabled, role = Role.Button) {
                                            scanOrigin.launch(action)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, stringResource(R.string.book_scan_sell),
                                        Modifier.size(20.dp), tint = BooksColors.ink)
                                }
                            }
                        },
                    )
                } else Column(Modifier.fillMaxWidth().padding(top = topInset).then(header)) {
                    BooksTopBar(stringResource(R.string.book_market_title), onBack, compactTitle = wide && hasBooksAccess) {
                        if (wide && hasBooksAccess) {
                            search(Modifier.weight(1f))
                            scan()
                            if (inlineFilters) filters(Modifier.widthIn(max = 390.dp))
                        }
                        if (repository != null) SchoolLabel()
                        if (publishAvailable) BookPublishAction(onPublish)
                    }
                    if (examples != null) BookExampleMark()
                    if (repository != null && referenceSchoolId != null) rangeChips(gutter)
                    if (wide && hasBooksAccess && !inlineFilters) filters(Modifier.padding(horizontal = gutter))
                }
            }) { headerHeight ->
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = scroll,
                        modifier = Modifier.fillMaxSize().topEdgeFade(headerHeight)
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop).background(BooksColors.ground) else Modifier),
                        contentPadding = PaddingValues(
                            top = headerHeight + BookSize.tight,
                            bottom = bottomInset + BookSize.wideInset + if (mainMarket) 64.dp else 0.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(BookSize.gap),
                    ) {
                        if (hasBooksAccess) item(key = "shortcuts") {
                            BooksShortcuts(onMine, openWanted, Modifier.padding(horizontal = gutter))
                        }
                        if ((mainMarket || !wide) && (hasBooksAccess || mainMarket)) item(key = "controls") {
                            Column {
                                if (!mainMarket) Row(Modifier.fillMaxWidth().padding(horizontal = gutter),
                                    horizontalArrangement = Arrangement.spacedBy(BookSize.small),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    search(Modifier.weight(1f))
                                    scan()
                                }
                                filters(Modifier.fillMaxWidth().padding(horizontal = gutter))
                            }
                        }
                        if (activeCourse != null || officialOnly) item(key = "active-filter") {
                            Row(Modifier.padding(horizontal = gutter)) {
                                activeCourse?.let { name ->
                                    BookChip("$name  ×", { activeCourse = null }, selected = true)
                                }
                                if (officialOnly) BookChip(stringResource(R.string.book_official_clear), openAll, selected = true)
                            }
                        }
                        if (!hasBooksAccess) item(key = "login") {
                            BookEmptyState("登录后浏览校内二手书", "使用瓶盖校区账号登录", "去登录", onLogin,
                                Modifier.padding(horizontal = gutter))
                        }
                        if (browse && matches?.error != null) item(key = "course-error") {
                            Column(Modifier.padding(horizontal = gutter)) {
                                BookErrorText(matches.error.message) { courseAttempt++ }
                            }
                        }
                        if (courses.isNotEmpty()) {
                            item(key = "course-heading") {
                                Row(Modifier.padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
                                    BookSectionLabel(stringResource(R.string.book_course_shelf), Modifier.weight(1f))
                                    TextButton(onClick = openCourses) { Text(stringResource(R.string.book_shelf_all)) }
                                }
                            }
                            bookGrid("course", courses, coursePosters, columns, gutter, onDetail)
                        }
                        if (browse && visible.isNotEmpty()) item(key = "recent") {
                            BookSectionLabel(stringResource(R.string.book_recent_shelf), Modifier.padding(horizontal = gutter))
                        }
                        bookGrid("listing", visible, posters, columns, gutter, onDetail)
                        when {
                            load?.error != null -> item(key = "load-error") {
                                Column(Modifier.padding(horizontal = gutter)) { BookErrorText(load.error.message) { attempt++ } }
                            }
                            load != null && load.value == null -> item(key = "loading") { BookLoading() }
                            nextCursor != null -> item(key = "more") {
                                Column(Modifier.fillMaxWidth().padding(horizontal = gutter)) {
                                    if (officialOnly && visible.isEmpty()) Text(
                                        stringResource(R.string.book_official_page_empty), color = BooksColors.secondary,
                                    )
                                    TextButton(onClick = { cursor = nextCursor }, modifier = Modifier.fillMaxWidth()) {
                                        Text("加载更多")
                                    }
                                }
                            }
                            hasBooksAccess && visible.isEmpty() && (!browse || rows.isEmpty() && coursePreview.isEmpty()) ->
                                item(key = "empty") {
                                    BookEmptyState(if (browse) "这里暂时没有二手书" else "暂时没有符合条件的二手书",
                                        "发布求购，有匹配的书上架时会通知你", "发布求购", openWanted,
                                        Modifier.padding(horizontal = gutter))
                                }
                        }
                        if (onBuyback != null) item(key = "buyback") {
                            Box(Modifier.padding(horizontal = gutter)) { ticket() }
                        }
                        if (showHero) item(key = "hero") {
                            BookHeroPager(coursePreview, matchCount, upcoming, officialPreview,
                                openCourses, onBuyback, openOfficial, Modifier.padding(horizontal = gutter), wide = wide)
                        }
                    }
                }
            }
            if (mainMarket && publishAvailable) cn.tonglu.app.ui.MainPublishButton("卖书", publishModifier(bottomInset), onPublish)
        }
    }
}

private fun LazyListScope.bookGrid(
    section: String, rows: List<BookListing>, posters: List<BookPoster>, columns: Int, gutter: Dp, onDetail: (String) -> Unit,
) {
    items((rows.size + columns - 1) / columns, key = { "$section-${rows[it * columns].id}" }) { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
            repeat(columns) { column ->
                val index = row * columns + column
                val listing = rows.getOrNull(index)
                if (listing == null) Spacer(Modifier.weight(1f))
                else key(listing.id) {
                    BookListingCard(listing, posters[index], Modifier.weight(1f), layout = BookCardLayout.Grid) { onDetail(listing.id) }
                }
            }
        }
    }
}

@Composable
private fun BooksSearch(
    query: String, onQuery: (String) -> Unit, modifier: Modifier, main: Boolean = false, enabled: Boolean = true,
) {
    val palette = BooksColors
    SearchField(query, onQuery, modifier,
        hint = if (main) "书名、作者或 ISBN" else stringResource(R.string.book_search_hint),
        enabled = enabled, appGlass = main, headerColors = HeaderSearchColors(palette.slip, palette.ink))
}

@Composable
private fun BooksFilters(
    mine: Boolean, official: Boolean, count: String?, onMine: () -> Unit, onAll: () -> Unit,
    condition: BookCondition?, onCondition: (BookCondition?) -> Unit,
    sort: String, onSort: (String) -> Unit, modifier: Modifier,
    showFilters: Boolean = true, courier: (() -> Unit)? = null,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(BookSize.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showFilters) {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
                BookChip(if (count == null) "我的课程" else stringResource(R.string.book_my_courses_count, count),
                    onMine, selected = mine && !official)
                BookChip("全部", onAll, selected = !mine && !official)
            }
            BookFilterMenu(condition?.let { bookConditionLabel(it.name) } ?: "全部成色", listOf(null) + BookCondition.entries,
                { it?.let { grade -> bookConditionLabel(grade.name) } ?: "全部成色" }, onCondition)
            BookFilterMenu(if (sort == "new") "最新上架" else "价格优先", listOf("new", "price"),
                { if (it == "new") "最新上架" else "价格从低到高" }, onSort)
        }
        if (courier != null) BookChip("快递员", courier)
    }
}

@Composable
private fun BooksScopePicker(
    hasRange: Boolean, range: BookRange, schoolName: String?, enabled: Boolean,
    onRange: (BookRange) -> Unit, onChangeSchool: () -> Unit,
) {
    if (!hasRange) {
        SearchScopeButton(
            label = schoolName ?: "选择学校",
            enabled = enabled,
            onClick = onChangeSchool,
            testTag = "BooksScopePicker",
        )
        return
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        SearchScopeButton(
            label = range.label,
            enabled = enabled,
            onClick = { expanded = true },
            testTag = "BooksScopePicker",
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BookRange.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    enabled = enabled,
                    onClick = {
                        expanded = false
                        onRange(option)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("换学校…") },
                enabled = enabled,
                onClick = {
                    expanded = false
                    onChangeSchool()
                },
            )
        }
    }
}

@Composable
private fun <T> BookFilterMenu(selectedLabel: String, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        BookChip(selectedLabel, { expanded = true },
            trailing = { Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp)) })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { item ->
                DropdownMenuItem(text = { Text(label(item)) }, onClick = { expanded = false; onSelect(item) })
            }
        }
    }
}
