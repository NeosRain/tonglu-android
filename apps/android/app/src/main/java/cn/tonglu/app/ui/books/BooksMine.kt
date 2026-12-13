package cn.tonglu.app.ui.books

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import java.math.BigDecimal

private enum class MineTab(val label: String) {
    LISTINGS("我发布的"), REQUESTS("我想要的"), WANTED("我的求购"), BUYBACK("我的收书单"),
}

@Composable
internal fun BooksMine(
    repository: BooksRepository?,
    revision: Int,
    onBack: () -> Unit,
    onDetail: (String) -> Unit,
    onWanted: () -> Unit,
    onPublish: () -> Unit,
    onChanged: () -> Unit,
    examples: List<BookListing>? = null,
    showBuyback: Boolean = false,
) {
    var tab by rememberSaveable { mutableStateOf(if (showBuyback) MineTab.BUYBACK else MineTab.LISTINGS) }
    val tabScroll = rememberLazyListState()
    LaunchedEffect(tab) { tabScroll.scrollToItem(tab.ordinal) }
    var attempt by remember(tab) { mutableIntStateOf(0) }
    var remove by remember { mutableStateOf<BookWanted?>(null) }
    var cancelOrder by remember { mutableStateOf<BuybackOrder?>(null) }
    val operation = bookPageOperation()
    val mutate = rememberBookMutation(operation, {})
    val cancelBuyback = rememberBookMutation(operation, {}, onConflict = { attempt++ })
    val listings = if (tab == MineTab.LISTINGS && repository != null) bookLoad(repository, revision, attempt) {
        repository.call { myBookListings(it) }
    } else BookLoad(value = examples.orEmpty())
    val requests = if (tab == MineTab.REQUESTS && repository != null) bookLoad(repository, revision, attempt) {
        repository.call { myBookRequests(it) }
    } else BookLoad(value = emptyList<BookRequest>())
    val wanted = if (tab == MineTab.WANTED && repository != null) bookLoad(repository, revision, attempt) {
        repository.call { myBookWanted(it) }
    } else BookLoad(value = emptyList<BookWanted>())
    val buyback = if (tab == MineTab.BUYBACK && repository != null) bookLoad(repository, revision, attempt) {
        repository.listBuybackOrders()
    } else BookLoad(value = emptyList<BuybackOrder>())
    val error = listings.error ?: requests.error ?: wanted.error ?: buyback.error
    val listingPosters = remember(listings.value) { distinctBookPosters(listings.value.orEmpty().map(BookListing::poster)) }
    val requestPosters = remember(requests.value) {
        distinctBookPosters(requests.value.orEmpty().map { checkNotNull(it.listing) { "我的购书请求缺少上架记录" }.poster() })
    }
    val wantedOrigin = rememberLaunchSource("book-add-wanted", 20.dp)
    BooksPage("我的二手书", onBack, example = examples != null, actions = {
        if (tab == MineTab.WANTED) TextButton(onClick = { wantedOrigin.launch(onWanted) },
            modifier = Modifier.launchOrigin(wantedOrigin)) { Text("发求购") }
    }) {
        LazyRow(Modifier.fillMaxWidth().selectableGroup(), state = tabScroll,
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(MineTab.entries.filter { it != MineTab.BUYBACK || repository != null }) { item ->
                BookChip(item.label, { tab = item; operation.error = null }, selected = tab == item, enabled = !operation.busy)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (error != null) {
                item { BookErrorText(error.message) { attempt++ } }
            } else if (listings.value == null || requests.value == null || wanted.value == null || buyback.value == null) {
                item { BookLoading() }
            } else when (tab) {
                MineTab.LISTINGS -> {
                    listingEmptyState(listings.value.size)?.let { empty ->
                        item {
                            Column(Modifier.fillParentMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                                Text(empty.message, style = MaterialTheme.typography.bodyMedium, color = BooksColors.secondary)
                                BookActionButton(empty.action, onPublish)
                            }
                        }
                    }
                    itemsIndexed(listings.value, key = { _, listing -> listing.id }) { index, listing ->
                        BookListingRow(listing, listingPosters[index], onClick = { onDetail(listing.id) })
                    }
                }
                MineTab.REQUESTS -> {
                    if (requests.value.isEmpty()) item { BookStatement("还没有发出购书请求") }
                    itemsIndexed(requests.value, key = { _, request -> request.id }) { index, request ->
                        val listing = checkNotNull(request.listing) { "我的购书请求缺少上架记录" }
                        val canOpen = when (listing.status) {
                            BookListingStatus.ON_SALE, BookListingStatus.RESERVED -> true
                            BookListingStatus.SOLD -> request.status == BookRequestStatus.DONE
                            else -> false
                        }
                        BookListingRow(listing, requestPosters[index], supporting = request.status.label,
                            onClick = if (canOpen) ({ onDetail(listing.id) }) else null)
                    }
                }
                MineTab.WANTED -> {
                    if (wanted.value.isEmpty()) item { BookStatement("还没有求购记录") }
                    items(wanted.value, key = BookWanted::id) { row ->
                        BookSection {
                            row.keyword?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                            row.isbn?.let { Text("ISBN · $it", color = BooksColors.secondary) }
                            TextButton(enabled = !operation.busy, onClick = { remove = row }) { Text("删除求购") }
                        }
                    }
                    operation.error?.let { item { BookErrorText(it) } }
                }
                MineTab.BUYBACK -> {
                    val orders = buyback.value
                    operation.error?.let { item { BookErrorText(it) } }
                    if (orders.isEmpty()) {
                        item { BookStatement("还没有收书预约") }
                    } else {
                        val now = System.currentTimeMillis()
                        val next = orders.asSequence().filter { it.status == BuybackOrderStatus.BOOKED }
                            .mapNotNull { order ->
                                bookTimestampMillis(order.session.startsAt)?.takeIf { it > now }?.let { order to it }
                            }.minByOrNull { it.second }?.first
                        val paid = orders.filter { it.status == BuybackOrderStatus.PAID }
                        val paidAmounts = paid.mapNotNull(BuybackOrder::finalPrice)
                        val received = if (paidAmounts.size != paid.size) "—" else
                            BigDecimal.valueOf(paidAmounts.sumOf(Int::toLong), 2).stripTrailingZeros().toPlainString()
                        val history = orders.filterNot { it.id == next?.id }
                        val posters = distinctBookPosters((listOfNotNull(next) + history).map {
                            bookPoster(it.isbn, it.title, condition = it.condition.label)
                        })
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                                BookStatement("你的收书记录。")
                                BookFigureTrio(listOf(paid.size.toString() to "已卖出", received to "实收（元）",
                                    orders.count { it.status == BuybackOrderStatus.BOOKED }.toString() to "待送达"))
                            }
                        }
                        if (next != null) item(key = next.id) {
                            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                BookSectionLabel("下一场收书")
                                BuybackTicket(next, posters.first())
                                BookSecondaryButton("取消预约", { cancelOrder = next }, enabled = !operation.busy)
                            }
                        }
                        if (history.isNotEmpty()) item {
                            BookSectionLabel(if (next == null) "预约记录" else "其他预约", Modifier.padding(top = 20.dp))
                        }
                        itemsIndexed(history, key = { _, order -> order.id }) { index, order ->
                            BuybackOrderRow(order, posters[index + if (next == null) 0 else 1], operation.busy) { cancelOrder = order }
                        }
                    }
                }
            }
        }
    }
    if (remove != null) BooksSkin {
        OriginAlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("删除求购？") },
            text = { Text("删除后，这条求购将不再发送匹配通知。") },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        val row = checkNotNull(remove) { "删除求购需要选中一条记录" }
                        val repo = checkNotNull(repository) { "删除求购需要登录" }
                        remove = null
                        mutate({ repo.call { deleteBookWanted(it, row.id) } }, onChanged)
                    }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("保留") } },
        )
    }
    val order = cancelOrder
    if (order != null && repository != null) BooksSkin {
        OriginAlertDialog(
            onDismissRequest = { cancelOrder = null },
            title = { Text("取消收书预约？") },
            text = { Text("取消后，这个场次的名额将释放。") },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        cancelOrder = null
                        cancelBuyback({ repository.cancelBuyback(order.id) }) { attempt++ }
                    }
                }) { Text("取消预约") }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("保留预约") } },
        )
    }
}

@Composable
private fun BuybackTicket(order: BuybackOrder, poster: BookPoster) {
    val session = order.session
    val tearWidth = 84.dp
    BookSlip(tearWidth) {
        Row(Modifier.weight(1f).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BookPosterCover(poster, Modifier.width(60.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(order.title, style = MaterialTheme.typography.titleMedium)
                Text(bookSessionTime(session.startsAt, session.endsAt), color = BooksColors.secondary,
                    style = MaterialTheme.typography.bodySmall)
                Text(session.place, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
                Text("${order.status.label} · ${order.condition.label}", style = MaterialTheme.typography.labelSmall)
                order.rejectReason?.takeIf(String::isNotBlank)?.let { Text("拒收原因 · $it", color = BooksColors.secondary) }
            }
        }
        Column(Modifier.width(tearWidth).padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("预估", color = BooksColors.moss, style = MaterialTheme.typography.labelSmall)
            Text(formatBuybackPrice(order.quotedPrice), style = MaterialTheme.typography.headlineSmall)
            order.finalPrice?.let { Text("实收 ${formatBuybackPrice(it)}", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun BuybackOrderRow(order: BuybackOrder, poster: BookPoster, busy: Boolean, onCancel: () -> Unit) {
    val session = order.session
    val canCancel = order.status == BuybackOrderStatus.BOOKED &&
        bookTimestampMillis(session.startsAt)?.let { it > System.currentTimeMillis() } == true
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        BookPosterCover(poster, Modifier.width(60.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(order.title, style = MaterialTheme.typography.titleMedium)
            val received = order.finalPrice?.let { " · 实收 ${formatBuybackPrice(it)}" }.orEmpty()
            Text("${order.status.label} · 预估 ${formatBuybackPrice(order.quotedPrice)}$received", color = BooksColors.secondary,
                style = MaterialTheme.typography.bodySmall)
            Text("${bookSessionTime(session.startsAt, session.endsAt)} · ${session.place}",
                color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
            order.rejectReason?.takeIf(String::isNotBlank)?.let { Text("拒收原因 · $it", color = BooksColors.secondary) }
            if (canCancel) BookSecondaryButton("取消预约", onCancel, enabled = !busy)
        }
    }
}

@Composable
internal fun BookWantedForm(
    repository: BooksRepository,
    seed: String,
    course: String?,
    onBack: () -> Unit,
    onCampus: () -> Unit,
    onSaved: () -> Unit,
) {
    val initialIsbn = normalizeBookIsbn(seed)
    var isbn by remember { mutableStateOf(initialIsbn.orEmpty()) }
    var keyword by remember { mutableStateOf(if (initialIsbn == null) seed.take(100) else "") }
    var scanning by remember { mutableStateOf(false) }
    var scannedIsbn by remember { mutableStateOf<String?>(null) }
    var lookupAttempt by remember { mutableIntStateOf(0) }
    val catalog = scannedIsbn?.let { code ->
        bookLoad<BookMetadata>(repository, code, lookupAttempt) { repository.lookup(code) }
    }
    val operation = bookPageOperation()
    val mutate = rememberBookMutation(operation, onCampus)
    val normalized = normalizeBookIsbn(isbn)
    val enabled = keyword.isNotBlank() || normalized != null
    BooksPage("发布求购", { if (!operation.busy) onBack() }) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BookSection {
                BookStatement("你在找哪本书？")
                course?.let { Text("课程 · $it", fontWeight = FontWeight.Medium) }
                Text("填写 ISBN 或书名关键词，匹配到新上架的书时会收到站内消息。", color = BooksColors.secondary)
                BookField("ISBN", isbn, {
                    isbn = it
                    if (normalizeBookIsbn(it) != scannedIsbn) scannedIsbn = null
                }, 40, enabled = !operation.busy)
                if (isbn.isNotBlank() && normalized == null) BookErrorText("ISBN 格式或校验位不正确")
                BookSecondaryButton("扫 ISBN", { scanning = true }, enabled = !operation.busy)
                catalog?.let { BookIsbnResult(it) { lookupAttempt++ } }
                BookField("书名关键词", keyword, { keyword = it }, 100, enabled = !operation.busy)
            }
            BookErrorText(operation.error)
        }
        BookActionButton(
            if (operation.busy) "提交中…" else "发布求购",
            onClick = {
                mutate({ repository.call { createBookWanted(it, CreateBookWanted(normalized, keyword.bookOptional())) } }, onSaved)
            },
            enabled = !operation.busy && enabled && (isbn.isBlank() || normalized != null),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
        )
    }
    if (scanning) {
        OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); scanning = false }, dialog = true) { close ->
            BookIsbnScanner(close) { decoded ->
                isbn = decoded
                scannedIsbn = decoded
                lookupAttempt++
                close()
            }
        }
    }
}
