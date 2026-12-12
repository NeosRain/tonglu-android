package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
    repository: BooksRepository?,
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
    navigationBottomInset: Dp = 0.dp,
    onScan: (() -> Unit)? = null,
    backdrop: LayerBackdrop? = null,
    headerBackdrop: LayerBackdrop? = null,
) {
    val schools = LocalSchoolNavigation.current
    val referenceSchoolId = schools?.school?.id
    val viewedSchoolId = schools?.viewed?.id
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
    val mineOrigin = rememberLaunchSource("books-mine", 20.dp)
    val scanOrigin = rememberLaunchSource("books-scan-sell", 18.dp, BooksColors.chip)
    val wantedOrigin = rememberLaunchSource("books-wanted", 16.dp, BooksColors.slip)
    val scanAction = onScan ?: LocalBooksAccess.current?.let { access ->
        {
            if (repository == null) onLogin()
            else access.open(BooksEntry(action = BooksAction.Buyback, scanBuybackOnOpen = true))
        }
    }
    val openWanted = { wantedOrigin.launch { onWanted(query.trim().ifEmpty { activeCourse.orEmpty() }, activeCourse) } }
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
        BooksFilters(mine, officialOnly, matchCount.takeIf { matches?.value != null || examples != null },
            openCourses, openAll, condition, { condition = it }, sort, { sort = it }, modifier)
    }
    val search: @Composable (Modifier) -> Unit = { modifier ->
        BooksSearch(query, { if (it.length <= 200) query = it }, modifier)
    }
    val scan: @Composable () -> Unit = {
        if (scanAction != null) BookChip(
            stringResource(R.string.book_scan_sell), { scanOrigin.launch(scanAction) }, Modifier.launchOrigin(scanOrigin),
            leading = { Icon(Icons.Rounded.QrCodeScanner, null, Modifier.size(16.dp)) },
        )
    }
    val ticket: @Composable () -> Unit = {
        if (onBuyback != null) BookBuybackEntry(upcoming, sessions, { sessionAttempt++ }, onBuyback)
    }
    val wanted: @Composable () -> Unit = {
        if (hasBooksAccess) BookWantedCard(openWanted, Modifier.launchOrigin(wantedOrigin))
    }
    BooksSkin {
        val underlap = backdrop != null
        val topInset = if (underlap) WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() else 0.dp
        val insets = if (underlap) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            else WindowInsets.safeDrawing
        BoxWithConstraints(Modifier.fillMaxSize().background(BooksColors.ground).windowInsetsPadding(insets).imePadding()) {
            val wide = maxWidth >= 840.dp && maxWidth > maxHeight - topInset
            val inlineFilters = wide && maxWidth >= 1080.dp
            val gutter = if (wide) 24.dp else 16.dp
            val publishAvailable = hasBooksAccess || onBack == null
            val recentCount = if (browse) minOf(if (wide) 4 else 5, visible.size) else 0
            val posters = remember(visible) { distinctBookPosters(visible.map(BookListing::poster)) }
            val hero: @Composable (Modifier) -> Unit = { modifier ->
                if (showHero) BookHeroPager(coursePreview, matchCount, upcoming, officialPreview,
                    openCourses, onBuyback, openOfficial, modifier, wide = wide)
            }
            TopEdgeContentLayout(underlap, header = {
                Column(Modifier.fillMaxWidth().padding(top = topInset)
                    .then(if (headerBackdrop != null) Modifier.layerBackdrop(headerBackdrop) else Modifier)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = gutter),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (onBack != null) BookBackButton(onBack)
                        Text(stringResource(R.string.book_market_title),
                            modifier = if (wide && hasBooksAccess) Modifier else Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (wide && hasBooksAccess) {
                            search(Modifier.weight(1f))
                            scan()
                            if (inlineFilters) filters(Modifier.widthIn(max = 390.dp))
                        }
                        if (repository != null) SchoolLabel()
                        if (hasBooksAccess) TextButton(onClick = { mineOrigin.launch(onMine) },
                            modifier = Modifier.launchOrigin(mineOrigin)) { Text("我的") }
                        if (wide && publishAvailable) BookPublishPill(onPublish)
                    }
                    if (examples != null) BookExampleMark()
                    if (repository != null && referenceSchoolId != null) {
                        Row(
                            Modifier.padding(horizontal = gutter).horizontalScroll(rememberScrollState()).selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BookRange.entries.forEach { choice ->
                                BookChip(choice.label, selected = choice == range, onClick = {
                                    if (choice != range) {
                                        selectedRange = choice
                                        scope.launch { scroll.scrollToItem(0) }
                                    }
                                })
                            }
                        }
                    }
                    if (wide && hasBooksAccess && !inlineFilters) filters(Modifier.padding(horizontal = gutter))
                }
            }) { headerHeight ->
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = scroll,
                        modifier = Modifier.fillMaxSize().topEdgeFade(headerHeight)
                            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop).background(BooksColors.ground) else Modifier),
                        contentPadding = PaddingValues(
                            top = headerHeight + 4.dp, bottom = navigationBottomInset + if (wide || !publishAvailable) 24.dp else 88.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (wide && browse && (showHero || onBuyback != null || hasBooksAccess)) item(key = "showcase") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = gutter),
                                horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                if (showHero) hero(Modifier.weight(1.6f))
                                Column(
                                    Modifier.weight(1f).heightIn(min = if (showHero && onBuyback != null && hasBooksAccess) 276.dp else 0.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                ) {
                                    ticket()
                                    wanted()
                                }
                            }
                        }
                        if (!wide && showHero) item(key = "hero") { hero(Modifier.padding(horizontal = gutter)) }
                        if (!wide && hasBooksAccess) item(key = "controls") {
                            Column {
                                Row(Modifier.fillMaxWidth().padding(horizontal = gutter),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                            Column(Modifier.padding(gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("登录瓶盖校区账号后可浏览校内二手书", color = BooksColors.secondary)
                                BookActionButton("去登录", onLogin)
                            }
                        }
                        if (browse && matches?.error != null) item(key = "course-error") {
                            Column(Modifier.padding(horizontal = gutter)) {
                                BookErrorText(matches.error.message) { courseAttempt++ }
                            }
                        }
                        if (wide && browse && (coursePreview.isNotEmpty() || recentCount > 0)) item(key = "wide-shelves") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = gutter),
                                horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                if (coursePreview.isNotEmpty()) BookShelf(
                                    stringResource(R.string.book_course_shelf), coursePreview, onDetail,
                                    Modifier.weight(1.8f), courses = true, columns = 4, onMore = openCourses,
                                )
                                if (recentCount > 0) BookRecentPanel(
                                    visible.take(recentCount), posters.take(recentCount), onDetail, Modifier.weight(1f),
                                )
                            }
                        }
                        if (!wide && browse && coursePreview.isNotEmpty()) item(key = "courses") {
                            BookShelf(stringResource(R.string.book_course_shelf), coursePreview, onDetail,
                                courses = true, onMore = openCourses)
                        }
                        if (!wide || !browse) {
                            if (onBuyback != null) item(key = "buyback") {
                                Box(Modifier.padding(horizontal = gutter)) { ticket() }
                            }
                        }
                        if (!wide && recentCount > 0) item(key = "recent") {
                            BookShelf(stringResource(R.string.book_recent_shelf), visible.take(recentCount), onDetail)
                        }
                        itemsIndexed(visible.drop(recentCount), key = { _, row -> "listing-${row.id}" }) { index, listing ->
                            BookListingRow(listing, posters[recentCount + index], Modifier.padding(horizontal = gutter)) {
                                onDetail(listing.id)
                            }
                        }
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
                                    Text(if (browse) "这里暂时没有二手书" else "暂时没有符合条件的二手书",
                                        Modifier.padding(horizontal = gutter), color = BooksColors.secondary)
                                }
                        }
                        if (hasBooksAccess && (!wide || !browse)) item(key = "wanted") {
                            Box(Modifier.padding(horizontal = gutter)) { wanted() }
                        }
                    }
                    if (!wide && publishAvailable) BookPublishPill(
                        onPublish, Modifier.align(Alignment.BottomEnd)
                            .padding(end = gutter, bottom = 16.dp + navigationBottomInset),
                    )
                }
            }
        }
    }
}

@Composable
private fun BooksSearch(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val palette = BooksColors
    SearchField(query, onQuery, modifier,
        hint = stringResource(R.string.book_search_hint), headerColors = HeaderSearchColors(palette.slip, palette.ink))
}

@Composable
private fun BooksFilters(
    mine: Boolean, official: Boolean, count: String?, onMine: () -> Unit, onAll: () -> Unit,
    condition: BookCondition?, onCondition: (BookCondition?) -> Unit,
    sort: String, onSort: (String) -> Unit, modifier: Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BookChip(if (count == null) "我的课程" else stringResource(R.string.book_my_courses_count, count),
                onMine, selected = mine && !official)
            BookChip("全部", onAll, selected = !mine && !official)
        }
        BookFilterMenu(condition?.label ?: "全部成色", listOf(null) + BookCondition.entries,
            { it?.label ?: "全部成色" }, onCondition)
        BookFilterMenu(if (sort == "new") "最新上架" else "价格优先", listOf("new", "price"),
            { if (it == "new") "最新上架" else "价格从低到高" }, onSort)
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
