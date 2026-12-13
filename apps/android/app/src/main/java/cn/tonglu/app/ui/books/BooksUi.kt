package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
internal fun BooksTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compactTitle: Boolean = false,
    /** 替换标题文字，例如二手书首页的「二手书 | 快递员」双标签。 */
    titleContent: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    GlassTopBar(modifier.height(BookSize.bar).padding(horizontal = BookSize.gap),
        horizontalArrangement = Arrangement.spacedBy(BookSize.tight)) {
        if (onBack != null) BackButton(onClick = onBack)
        if (titleContent != null) titleContent() else Text(title, if (compactTitle) Modifier else Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
internal fun BookTag(label: String, modifier: Modifier = Modifier, highlighted: Boolean = false, maxLines: Int = 1) {
    val colors = BooksColors
    Text(label, modifier.background(if (highlighted) colors.accentSurface else colors.chip, CircleShape)
        .padding(horizontal = BookSize.small, vertical = BookSize.tagInset),
        color = if (highlighted) colors.accent else colors.secondary,
        style = MaterialTheme.typography.labelSmall, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun BookTitle(title: String, reserveLines: Boolean = false) {
    Text(title, style = MaterialTheme.typography.titleSmall,
        minLines = if (reserveLines) bookTitleMaxLines() else 1,
        maxLines = bookTitleMaxLines(), overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun BookPrice(price: Int, original: Int? = null, large: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BookSize.tight)) {
        Text(bookPriceLabel(price), color = BooksColors.price, fontWeight = FontWeight.Bold,
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium, maxLines = 1)
        if (original != null && original > 0) Text("¥${formatBookYuan(original)}", color = BooksColors.dim,
            style = MaterialTheme.typography.labelSmall, textDecoration = TextDecoration.LineThrough,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BookCover(book: BookMetadata?, poster: BookPoster, modifier: Modifier) {
    val url = book?.coverUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
    if (url == null) BookPosterCover(poster, modifier)
    else BookImage(url, null, modifier.aspectRatio(4f / 5f))
}

internal enum class BookCardLayout { Grid, Row, Detail }

@Composable
internal fun BookListingCard(
    listing: BookListing,
    poster: BookPoster,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    layout: BookCardLayout = BookCardLayout.Row,
    onClick: (() -> Unit)? = null,
) {
    val grid = layout == BookCardLayout.Grid
    val origin = rememberLaunchSource(listing.id, BookSize.corner, BooksColors.slip)
    val click = if (onClick == null) Modifier else Modifier.launchOrigin(origin).clickable { origin.launch(onClick) }
    val card = modifier.fillMaxWidth().appSurface().then(click)
    val info: @Composable (Modifier) -> Unit = { content ->
        Column(content, verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
            BookTitle(listing.book?.title ?: "已移除的二手书", reserveLines = grid)
            val summary = listOfNotNull(
                supporting, listing.status.label.takeUnless { grid && listing.status == BookListingStatus.ON_SALE },
                listing.book?.edition?.takeIf(String::isNotBlank), listing.seller?.displayName,
                listing.book?.courseTags.orEmpty().joinToString(" · ") { it.courseName }.takeIf(String::isNotBlank),
            ).joinToString(" · ")
            if (summary.isNotEmpty()) Text(summary, color = BooksColors.secondary,
                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!grid) listing.condition?.let { BookTag(bookConditionLabel(it.name), highlighted = true) }
            listing.locationLabel(LocalSchoolNavigation.current?.school?.id)?.let { BookTag(it, maxLines = 2) }
            if (listing.official) BookTag(stringResource(R.string.book_official), highlighted = true)
            listing.book?.let { BookPrice(listing.price, it.listPrice, large = layout == BookCardLayout.Detail) }
        }
    }
    if (grid) {
        Column(card) {
            Box(Modifier.fillMaxWidth().background(BooksColors.chip).padding(BookSize.small)) {
                BookCover(listing.book, poster, Modifier.align(Alignment.Center).widthIn(max = 260.dp).fillMaxWidth(.52f))
                listing.condition?.let { BookTag(bookConditionLabel(it.name), highlighted = true) }
            }
            info(Modifier.padding(BookSize.small))
        }
    } else {
        Row(card.padding(BookSize.gap), horizontalArrangement = Arrangement.spacedBy(BookSize.gap),
            verticalAlignment = Alignment.CenterVertically) {
            BookCover(listing.book, poster, Modifier.width(if (layout == BookCardLayout.Detail) 96.dp else 68.dp))
            info(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun BookEmptyState(
    title: String, hint: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().appSurface().padding(BookSize.inset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BookSize.gap, Alignment.CenterVertically)) {
        Icon(Icons.Outlined.MenuBook, null, Modifier.background(BooksColors.accentSurface, CircleShape)
            .padding(BookSize.inset).size(32.dp), tint = BooksColors.accent)
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(hint, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        BookActionButton(action, onClick)
    }
}

@Composable
internal fun BooksPage(
    title: String,
    onBack: (() -> Unit)?,
    example: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    BooksSkin {
        Column(Modifier.fillMaxSize().background(BooksColors.ground).safeDrawingPadding().imePadding()) {
            BooksTopBar(title, onBack, actions = actions)
            if (example) BookExampleMark()
            content()
        }
    }
}

@Composable
internal fun BookExampleMark() {
    Text("示例数据 · 界面预览", Modifier.padding(BookSize.inset, BookSize.tight), color = BooksColors.secondary,
        style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun BookActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = BooksColors
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
        shape = CircleShape, elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.pill, contentColor = palette.pillInk,
            disabledContainerColor = palette.chip,
            disabledContentColor = palette.ink.copy(alpha = .70f),
        ),
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
internal fun BookSecondaryButton(label: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    BookChip(label, onClick, modifier, enabled = enabled)
}

@Composable
internal fun <T> BookOptions(options: List<T>, selected: T, label: (T) -> String, enabled: Boolean = true, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        BookChip(label(selected), { expanded = true }, enabled = enabled)
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            options.forEach { value ->
                DropdownMenuItem(text = { Text(label(value)) }, onClick = { expanded = false; onSelect(value) })
            }
        }
    }
}

@Composable
internal fun BookField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    limit: Int,
    multiline: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val palette = BooksColors
    Column(verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
        Text(label, color = palette.secondary, style = MaterialTheme.typography.bodySmall)
        TextField(
            value = value, onValueChange = { if (it.length <= limit) onChange(it) },
            modifier = Modifier.fillMaxWidth(), singleLine = !multiline, minLines = if (multiline) 3 else 1,
            maxLines = if (multiline) 5 else 1, enabled = enabled, keyboardOptions = keyboardOptions,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = palette.ink, unfocusedIndicatorColor = palette.dim,
            ),
        )
    }
}

@Composable
internal fun BookSection(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().appSurface().padding(BookSize.gap),
        verticalArrangement = Arrangement.spacedBy(BookSize.small), content = content)
}

@Composable
internal fun BookImage(model: Any?, description: String?, modifier: Modifier, fit: ContentScale = ContentScale.Crop) {
    Box(modifier.clip(RoundedCornerShape(BookSize.coverCorner)).background(BooksColors.chip), contentAlignment = Alignment.Center) {
        if (model == null) Icon(Icons.Outlined.MenuBook, contentDescription = description, tint = BooksColors.secondary)
        else AsyncImage(model = model, contentDescription = description, modifier = Modifier.matchParentSize(), contentScale = fit)
    }
}

@Composable
internal fun BookErrorText(message: String?, onRetry: (() -> Unit)? = null) {
    if (message != null) {
        Text(message, color = BooksColors.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        if (onRetry != null) TextButton(onClick = onRetry) { Text("重试") }
    }
}

@Composable
internal fun BookLoading() {
    Box(Modifier.fillMaxWidth().padding(BookSize.inset), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = BooksColors.ink)
    }
}

@Composable
internal fun BookIsbnSummary(book: BookMetadata) {
    Row(horizontalArrangement = Arrangement.spacedBy(BookSize.gap), verticalAlignment = Alignment.CenterVertically) {
        BookCover(book, bookPoster(book.isbn, book.title, book.edition.orEmpty()), Modifier.width(60.dp))
        Column(Modifier.weight(1f)) {
            BookTitle(book.title)
            val description = listOfNotNull(book.author, book.publisher, book.edition)
                .filter(String::isNotBlank).joinToString(" · ")
            if (description.isNotEmpty()) Text(description, color = BooksColors.secondary)
            book.listPrice?.let { Text("定价 ¥${formatBookYuan(it)}", color = BooksColors.secondary) }
        }
    }
}

@Composable
internal fun BookIsbnMissing() {
    Text(stringResource(R.string.books_isbn_missing), color = BooksColors.secondary)
}

@Composable
internal fun BookIsbnResult(result: BookLoad<BookMetadata>, onRetry: () -> Unit) {
    val book = result.value
    when {
        book != null -> BookIsbnSummary(book)
        result.error != null -> BookErrorText(result.error.message, onRetry)
        result.loaded -> BookIsbnMissing()
        else -> BookLoading()
    }
}

internal data class BookLoad<T>(val value: T? = null, val error: BookError? = null, val loaded: Boolean = value != null)

@Composable
internal fun <T> bookLoad(vararg keys: Any?, load: suspend () -> T?): BookLoad<T> {
    var result by remember(*keys) { mutableStateOf(BookLoad<T>()) }
    LaunchedEffect(*keys) {
        result = bookResult(load).fold(
            onSuccess = { BookLoad(value = it, loaded = true) },
            onFailure = { BookLoad(error = it.toBookError()) },
        )
    }
    return result
}

internal class BookOperation {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)

    suspend fun <T> run(
        onCampus: () -> Unit,
        onConflict: (String) -> Unit,
        block: suspend () -> T,
        onSchool: (() -> Unit)? = null,
        onSuccess: (T) -> Unit,
    ) {
        if (busy) return
        busy = true
        error = null
        notice = null
        try {
            bookResult(block).onSuccess(onSuccess).onFailure {
                val failure = it.toBookError()
                error = failure.message
                if (failure.conflict) onConflict(failure.message)
                if (failure.campusRequired) onCampus()
                if (failure.schoolRequired) onSchool?.invoke()
            }
        } finally {
            busy = false
        }
    }
}

internal val LocalBookOperation = staticCompositionLocalOf<BookOperation?> { null }

@Composable
internal fun bookPageOperation(): BookOperation = LocalBookOperation.current ?: remember { BookOperation() }

@Composable
internal fun rememberBookMutation(
    operation: BookOperation,
    onCampus: () -> Unit,
    onConflict: (String) -> Unit = {},
): (suspend () -> Unit, () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    return { block, done ->
        scope.launch { operation.run(onCampus, onConflict, block) { done() } }
    }
}

internal fun String.bookOptional(): String? = trim().takeIf(String::isNotEmpty)
