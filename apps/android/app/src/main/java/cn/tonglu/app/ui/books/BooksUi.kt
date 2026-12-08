package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.*
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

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
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .padding(start = if (onBack == null) 20.dp else 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) BookBackButton(onBack)
                Text(title, Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp),
                    style = MaterialTheme.typography.titleMedium)
                actions()
            }
            if (example) BookExampleMark()
            content()
        }
    }
}

@Composable
internal fun BookExampleMark() {
    Text("示例数据 · 界面预览", Modifier.padding(20.dp, 4.dp), color = BooksColors.secondary,
        style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun BookBackButton(onBack: () -> Unit, fill: Color = BooksColors.slip) {
    val ink = BooksColors.ink
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
        Box(Modifier.size(38.dp).background(fill, CircleShape)
            .border(1.dp, ink.copy(alpha = .22f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", Modifier.size(19.dp), tint = ink)
        }
    }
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
        onClick = onClick, modifier = modifier.heightIn(min = 56.dp), enabled = enabled,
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
internal fun BookImage(model: Any?, description: String?, modifier: Modifier, fit: ContentScale = ContentScale.Crop) {
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(BooksColors.chip), contentAlignment = Alignment.Center) {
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
    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = BooksColors.ink)
    }
}

@Composable
internal fun BookIsbnSummary(book: BookMetadata) {
    Row(horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
        val cover = book.coverUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
        val coverSize = Modifier.width(60.dp)
        if (cover == null) {
            BookPosterCover(bookPoster(book.isbn, book.title, book.edition.orEmpty()), coverSize)
        } else {
            BookImage(cover, null, coverSize.aspectRatio(4f / 5f))
        }
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleMedium)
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
