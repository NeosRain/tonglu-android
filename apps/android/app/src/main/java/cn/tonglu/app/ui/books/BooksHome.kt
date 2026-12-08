package cn.tonglu.app.ui.books

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.HeaderSearchColors
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import kotlinx.coroutines.delay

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
) {
    var mine by rememberSaveable(course) { mutableStateOf(course == null) }
    var activeCourse by rememberSaveable(course) { mutableStateOf(course) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("new") }
    var condition by rememberSaveable { mutableStateOf<BookCondition?>(null) }
    var attempt by remember(mine, activeCourse, query, condition, sort, revision) { mutableIntStateOf(0) }
    var cursor by remember(mine, activeCourse, query, condition, sort, revision) { mutableStateOf<String?>(null) }
    var rows by remember(mine, activeCourse, query, condition, sort, revision) { mutableStateOf(examples.orEmpty()) }
    var nextCursor by remember(mine, activeCourse, query, condition, sort, revision) { mutableStateOf<String?>(null) }
    val load = if (repository == null) null else bookLoad(repository, mine, activeCourse, query, sort, condition, revision, cursor, attempt) {
        if (cursor == null && query.isNotBlank()) delay(300)
        repository.list(mine, activeCourse, query, condition, sort, cursor)
    }
    LaunchedEffect(load?.value) {
        load?.value?.let { page ->
            rows = if (cursor == null) page.items else (rows + page.items).distinctBy(BookListing::id)
            nextCursor = page.nextCursor
        }
    }

    val mineOrigin = rememberLaunchSource("books-mine", 20.dp)
    val hasBooksAccess = repository != null || examples != null
    BooksPage("二手书", onBack, example = examples != null, actions = {
        if (hasBooksAccess) {
            TextButton(onClick = { mineOrigin.launch(onMine) }, modifier = Modifier.launchOrigin(mineOrigin)) {
                Text("我的")
            }
        }
    }) {
        if (hasBooksAccess) {
            val palette = BooksColors
            SearchField(
                query, { if (it.length <= 200) query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                hint = "搜索书名、作者或 ISBN",
                headerColors = HeaderSearchColors(palette.chip, palette.ink),
            )
            BooksFilters(mine, { mine = it }, condition, { condition = it }, sort, { sort = it })
            activeCourse?.let { name ->
                BookChip("$name  ×", { activeCourse = null }, Modifier.padding(horizontal = 20.dp), selected = true)
            }
        }
        val posters = remember(rows) { distinctBookPosters(rows.map(BookListing::poster)) }
        val browse = query.isBlank() && condition == null && sort == "new"
        val courseCount = if (browse && (mine || activeCourse != null)) minOf(rows.size, 3) else 0
        val newCount = if (browse) minOf(rows.size - courseCount, 5) else 0
        val shelfEnd = courseCount + newCount
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val tileWidth = ((maxWidth - 20.dp) * .60f).coerceAtMost(252.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 10.dp, bottom = 88.dp),
            ) {
                if (browse) item {
                    BookStatement("校园里的旧书，\n等你翻开。", Modifier.padding(horizontal = 20.dp))
                }
                if (!hasBooksAccess) item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("登录瓶盖校区账号后可浏览校内二手书", color = BooksColors.secondary)
                        BookActionButton("去登录", onLogin)
                    }
                }
                if (onBuyback != null) item { BookBuybackEntry(onBuyback) }
                if (courseCount > 0) item {
                    BookShelf("你的课程要用", rows.take(courseCount), posters.take(courseCount), tileWidth, onDetail)
                }
                if (newCount > 0) item {
                    BookShelf("刚上架", rows.subList(courseCount, shelfEnd),
                        posters.subList(courseCount, shelfEnd), tileWidth, onDetail)
                }
                itemsIndexed(rows.drop(shelfEnd), key = { _, row -> row.id }) { index, listing ->
                    BookListingRow(listing, posters[shelfEnd + index], Modifier.padding(horizontal = 20.dp)) { onDetail(listing.id) }
                }
                when {
                    load?.error != null -> item {
                        Column(Modifier.padding(horizontal = 20.dp)) { BookErrorText(load.error.message) { attempt++ } }
                    }
                    load != null && load.value == null -> item { BookLoading() }
                    hasBooksAccess && rows.isEmpty() -> item {
                        val searchTerm = query.trim()
                        val wantedCourse = activeCourse
                        val wantedSeed = searchTerm.ifEmpty { wantedCourse.orEmpty() }
                        val wantedLabel = when {
                            searchTerm.isNotEmpty() -> "求购这本书"
                            wantedCourse != null -> "求购这门课的书"
                            else -> "去求购"
                        }
                        val origin = rememberLaunchSource("books-empty-wanted", 20.dp)
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (searchTerm.isEmpty() && wantedCourse == null) "这里暂时没有二手书" else "暂时没有符合条件的二手书",
                                color = BooksColors.secondary)
                            TextButton(
                                onClick = { origin.launch { onWanted(wantedSeed, wantedCourse) } },
                                modifier = Modifier.launchOrigin(origin),
                            ) {
                                Text(wantedLabel)
                            }
                        }
                    }
                    nextCursor != null -> item {
                        TextButton(onClick = { cursor = nextCursor }, modifier = Modifier.fillMaxWidth()) { Text("加载更多") }
                    }
                }
            }
            if (hasBooksAccess || onBack == null) BookPublishFab(Modifier.align(Alignment.BottomEnd), onPublish)
        }
    }
}

@Composable
private fun BookBuybackEntry(onClick: () -> Unit) {
    val origin = rememberLaunchSource("books-buyback", 16.dp, BooksColors.ground)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            .launchOrigin(origin).clickable(role = Role.Button) { origin.launch(onClick) }
            .heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("卖给平台", style = MaterialTheme.typography.titleMedium)
            Text("期末定点收书，当场微信到账", color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = BooksColors.secondary)
    }
}

@Composable
private fun BookPublishFab(modifier: Modifier, onPublish: () -> Unit) {
    val publishOrigin = rememberLaunchSource("books-publish", 18.dp, BooksColors.chip)
    BookChip(
        "发布", { publishOrigin.launch(onPublish) },
        modifier.padding(16.dp).launchOrigin(publishOrigin),
        trailing = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
    )
}

@Composable
private fun BooksFilters(
    mine: Boolean, onMine: (Boolean) -> Unit,
    condition: BookCondition?, onCondition: (BookCondition?) -> Unit,
    sort: String, onSort: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BookChip("全部", { onMine(false) }, selected = !mine)
            BookChip("我的课程", { onMine(true) }, selected = mine)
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

@Composable
private fun BookShelf(title: String, rows: List<BookListing>, posters: List<BookPoster>, tileWidth: Dp, onDetail: (String) -> Unit) {
    Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BookSectionLabel(title, Modifier.padding(horizontal = 20.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(rows, key = { _, row -> row.id }) { index, listing ->
                val poster = posters[index]
                val origin = rememberLaunchSource(listing.id, 16.dp, BooksColors.ground)
                Column(Modifier.width(tileWidth).clickable { origin.launch { onDetail(listing.id) } }) {
                    BookPosterCover(poster, listing.posterCaption(), Modifier.fillMaxWidth().launchOrigin(origin))
                    Spacer(Modifier.height(12.dp))
                    Text(listing.book?.title ?: "已移除的二手书", style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    val price = listing.book?.let { bookPriceLabel(listing.price) }
                    Text(listOfNotNull(price, listing.summary()).joinToString(" · "),
                        color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun BookListingRow(
    listing: BookListing,
    poster: BookPoster,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val origin = rememberLaunchSource(listing.id, 16.dp, BooksColors.ground)
    val click = if (onClick == null) Modifier else Modifier.launchOrigin(origin).clickable { origin.launch(onClick) }
    Row(
        modifier.fillMaxWidth().then(click).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookPosterCover(poster, listing.posterCaption(), Modifier.width(60.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(listing.book?.title ?: "已移除的二手书", style = MaterialTheme.typography.titleMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val summary = listing.summary(supporting)
            if (summary.isNotBlank()) Text(summary, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (listing.book != null) Text(bookPriceLabel(listing.price), color = BooksColors.secondary,
            style = MaterialTheme.typography.bodyMedium)
    }
}

private fun BookListing.summary(supporting: String? = null): String = listOfNotNull(
    supporting,
    status.label.takeUnless { status == BookListingStatus.ON_SALE },
    "平台自营".takeIf { official },
    condition?.label,
    book?.edition?.takeIf(String::isNotBlank),
    seller?.displayName,
    book?.courseTags.orEmpty().joinToString(" · ") { it.courseName }.takeIf(String::isNotBlank),
).joinToString(" · ")

internal fun bookPriceLabel(price: Int): String = if (price == 0) "赠送" else "¥${formatBookYuan(price)}"
