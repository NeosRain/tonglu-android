package cn.tonglu.app.ui.books

import android.net.Uri
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.media.DraftImageFiles
import cn.tonglu.app.ui.media.SelectedImage
import cn.tonglu.app.ui.media.SelectedImagePreview
import cn.tonglu.app.ui.media.moveSelectedImage
import cn.tonglu.app.ui.media.rememberImagePickerLauncher
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

private const val MAX_BOOK_PHOTOS = 6
private const val MAX_BOOK_COURSES = 3
private data class BookDraftPhoto(
    val uri: Uri, val media: BookPhoto? = null, val error: BookError? = null, val id: String = UUID.randomUUID().toString(),
    val pickerUri: Uri = uri,
)

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun BookPublish(
    repository: BooksRepository?,
    courses: List<String>,
    course: String?,
    onBack: () -> Unit,
    onCampus: () -> Unit,
    onSaved: (String?) -> Unit,
    onConflict: () -> Unit = {},
    editing: BookListing? = null,
    exampleBook: BookMetadata? = null,
    initialIsbn: String? = null,
    onBuyback: ((String, BookCondition) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val edit = editing != null
    val example = exampleBook != null
    val schools = LocalSchoolNavigation.current
    val schoolPicker = schools?.takeIf { !edit && !example && it.assignmentReady && it.assignment.school == null }
    val initialBook = editing?.book ?: exampleBook
    val operation = bookPageOperation()
    var isbn by remember { mutableStateOf((initialBook?.isbn ?: initialIsbn).orEmpty()) }
    var confirmedIsbn by remember { mutableStateOf(initialBook?.isbn) }
    var metadata by remember { mutableStateOf(initialBook) }
    var title by remember { mutableStateOf(initialBook?.title.orEmpty()) }
    var author by remember { mutableStateOf(initialBook?.author.orEmpty()) }
    var publisher by remember { mutableStateOf(initialBook?.publisher.orEmpty()) }
    var edition by remember { mutableStateOf(initialBook?.edition.orEmpty()) }
    var listPrice by remember { mutableStateOf(initialBook?.listPrice?.let(::formatBookYuan).orEmpty()) }
    var price by remember { mutableStateOf(editing?.price?.let(::formatBookYuan) ?: if (example) "18.5" else "") }
    var condition by remember { mutableStateOf(if (example) BookCondition.LIKE_NEW else BookCondition.GOOD) }
    var notes by remember { mutableStateOf(example) }
    var note by remember { mutableStateOf(editing?.note.orEmpty()) }
    var spot by remember { mutableStateOf(editing?.spot ?: if (example) "图书馆一楼大厅" else "") }
    var contact by remember { mutableStateOf(editing?.contact.orEmpty()) }
    var courseNames by remember { mutableStateOf(listOfNotNull(course)) }
    var customCourse by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(emptyList<BookDraftPhoto>()) }
    var previewImageId by remember { mutableStateOf<String?>(null) }
    val imageFiles = remember { DraftImageFiles(context.applicationContext, UUID.randomUUID().toString()) }
    DisposableEffect(imageFiles) { onDispose { imageFiles.prune(emptySet()) } }
    var scanning by remember { mutableStateOf(false) }

    val available = MAX_BOOK_PHOTOS - photos.size
    val photoPicker = rememberImagePickerLauncher(
        returnToEditor = true,
        maxImages = available,
        excludedImages = photos.map(BookDraftPhoto::pickerUri).toSet(),
        onOverflow = { operation.error = "最多添加 6 张照片，已保留前 6 张" },
    ) { result ->
        photos = photos + result.mapNotNull { image ->
            try {
                val uri = if (image.uri == image.source) image.source else imageFiles.keepPicked(image)
                BookDraftPhoto(uri, pickerUri = image.source)
            } catch (failure: IOException) {
                Log.w("BookPublish", "无法保存已编辑的照片（${failure.javaClass.simpleName}）")
                operation.error = "有照片保存失败，请重新选择"
                null
            }
        }
    }

    fun lookup(input: String) {
        val normalized = normalizeBookIsbn(input)
        if (normalized == null) {
            operation.error = "ISBN 格式或校验位不正确"
            return
        }
        scope.launch {
            operation.run(onCampus, {}, {
                if (repository != null) repository.lookup(normalized)
                else exampleBook?.takeIf { it.isbn == normalized }
            }) { book ->
                isbn = normalized
                confirmedIsbn = normalized
                metadata = book
                title = book?.title.orEmpty()
                author = book?.author.orEmpty()
                publisher = book?.publisher.orEmpty()
                edition = book?.edition.orEmpty()
                listPrice = book?.listPrice?.let(::formatBookYuan).orEmpty()
            }
        }
    }

    LaunchedEffect(initialIsbn) {
        if (initialIsbn != null) lookup(initialIsbn)
    }

    val priceCents = parseBookCents(price)?.takeIf { it <= MAX_BOOK_PRICE }
    val listPriceCents = parseBookCents(listPrice)
    val ready = confirmedIsbn != null
    val enabled = !operation.busy
    val readyProblem = when {
        !edit && !ready -> "请先扫描或输入 ISBN 并查找书目"
        !edit && title.isBlank() -> "请填写书名"
        price.isBlank() && contact.isBlank() -> "请填写交易价格和联系方式"
        price.isBlank() -> "请填写交易价格"
        priceCents == null -> "请输入有效的交易价格"
        contact.isBlank() -> "请填写联系方式"
        !edit && listPrice.isNotBlank() && listPriceCents == null -> "请修正书目定价或留空"
        else -> null
    }
    BooksPage(if (edit) "编辑二手书" else "发布二手书", { if (!operation.busy) onBack() }, example = example) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(BookSize.inset),
            verticalArrangement = Arrangement.spacedBy(BookSize.inset),
        ) {
            if (edit) BookSectionLabel("更新你的挂书。")
            if (!edit) BookSection {
                BookSectionLabel("书目信息")
                if (!ready) {
                    BookField("ISBN（必填）", isbn, { isbn = it; operation.error = null }, 40, enabled = enabled)
                    val scanOrigin = rememberLaunchSource("book-isbn-scan", 20.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(BookSize.small), itemVerticalAlignment = Alignment.CenterVertically) {
                        BookSecondaryButton("扫 ISBN", { scanOrigin.launch { scanning = true } },
                            enabled = enabled, modifier = Modifier.launchOrigin(scanOrigin))
                        BookActionButton(if (operation.busy) "查找中…" else "查找书目", { lookup(isbn) },
                            enabled = enabled && isbn.isNotBlank())
                    }
                } else {
                    Text("ISBN · $confirmedIsbn", color = BooksColors.secondary)
                    val book = metadata
                    if (book != null) {
                        BookIsbnSummary(book)
                    } else {
                        BookIsbnMissing()
                        BookField("书名（必填）", title, { title = it }, 200, enabled = enabled)
                        BookField("作者", author, { author = it }, 120, enabled = enabled)
                        BookField("出版社", publisher, { publisher = it }, 120, enabled = enabled)
                        BookField("版次", edition, { edition = it }, 60, enabled = enabled)
                        BookField("定价（元）", listPrice, { listPrice = it }, 16, enabled = enabled,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        if (listPrice.isNotBlank() && listPriceCents == null) BookErrorText("定价最多填写两位小数")
                    }
                    BookSecondaryButton("更换 ISBN", { confirmedIsbn = null; operation.error = null }, enabled = enabled)
                }
            }
            if (edit || ready) {
                BookSection {
                    if (edit) BookTitle(initialBook?.title.orEmpty())
                    val book = metadata
                    val buybackPrice = book?.buyback?.takeIf { it.accepting }?.prices?.get(condition)
                    if (!edit && !example && book != null && buybackPrice != null && onBuyback != null) {
                        BookSecondaryButton(
                            "平台立即收 ${formatBuybackPrice(buybackPrice)}（按所选成色）",
                            { onBuyback(book.isbn, condition) },
                            enabled = enabled,
                        )
                    }
                    BookField("交易价格（元，填 0 为免费）", price, { price = it }, 12, enabled = enabled,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    if (priceCents != null) BookPrice(priceCents, book?.listPrice ?: listPriceCents)
                    if (price.isNotBlank() && priceCents == null) BookErrorText("请输入 0–1000 元，最多两位小数")
                    if (!edit) {
                        Text("成色", color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
                        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
                            BookCondition.entries.forEach { choice ->
                                BookChip(
                                    bookConditionLabel(choice.name),
                                    onClick = { condition = choice },
                                    enabled = enabled,
                                    selected = condition == choice,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .toggleable(value = notes, enabled = enabled, role = Role.Switch, onValueChange = { notes = it }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("有笔记", Modifier.weight(1f))
                            Switch(checked = notes, onCheckedChange = null, enabled = enabled)
                        }
                    }
                }
                if (!edit) {
                    BookSection {
                        BookSectionLabel("照片（${photos.size}/$MAX_BOOK_PHOTOS）")
                        photos.forEachIndexed { index, photo ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
                                BookImage(photo.uri, "第 ${index + 1} 张照片", Modifier.size(56.dp)
                                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = "预览照片") {
                                        previewImageId = photo.id
                                    })
                                Column(Modifier.weight(1f)) {
                                    Text(if (photo.media != null) "已上传" else "照片 ${index + 1}", color = BooksColors.secondary)
                                    BookErrorText(photo.error?.message)
                                }
                                TextButton(enabled = enabled, onClick = { photos = photos.filterNot { it.uri == photo.uri } }) {
                                    Text("移除")
                                }
                            }
                        }
                        if (photos.isNotEmpty()) TextButton(enabled = enabled, onClick = { previewImageId = photos.first().id }) {
                            Text("预览")
                        }
                        if (available > 0) {
                            Surface(
                                onClick = photoPicker,
                                enabled = enabled,
                                modifier = Modifier.size(80.dp),
                                shape = RoundedCornerShape(BookSize.corner),
                                color = BooksColors.chip,
                                contentColor = if (enabled) BooksColors.ink else BooksColors.secondary,
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(BookSize.tight, Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Text("选照片", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    BookSection {
                        BookSectionLabel("课程（${courseNames.size}/$MAX_BOOK_COURSES）")
                        courseNames.forEach { name ->
                            TextButton(enabled = enabled, onClick = { courseNames = courseNames - name }) { Text("$name  ×") }
                        }
                        if (courseNames.size < MAX_BOOK_COURSES) {
                            val choices = courses.filterNot(courseNames::contains)
                            if (choices.isNotEmpty()) BookOptions(listOf("") + choices, "", { it.ifEmpty { "从我的课表选课" } }, enabled = enabled) {
                                if (it.isNotBlank()) courseNames = courseNames + it
                            }
                            BookField("也可手动填课程名", customCourse, { customCourse = it }, 100, enabled = enabled)
                            TextButton(enabled = enabled && customCourse.trim().isNotEmpty() && customCourse.trim() !in courseNames,
                                onClick = { courseNames = courseNames + customCourse.trim(); customCourse = "" }) { Text("添加课程") }
                        }
                    }
                }
                BookSection {
                    BookField("备注（500 字以内）", note, { note = it }, 500, multiline = true, enabled = enabled)
                    BookField("建议交易地点", spot, { spot = it }, 40, enabled = enabled)
                    BookField("联系方式（必填，仅预订买家可见）", contact, { contact = it }, 60, enabled = enabled)
                }
            }
            BookErrorText(operation.error)
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = BookSize.inset, vertical = BookSize.small), verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
            val problem = if (schoolPicker != null) BOOK_SCHOOL_REQUIRED else readyProblem
            if (problem == null && priceCents != null && !example) {
                Text(bookHandoffSummary(priceCents, spot), style = MaterialTheme.typography.titleSmall)
                Text("接受请求后买家才能看到你的联系方式。面交后再确认成交。",
                    color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
            }
            if (!operation.busy && problem != null) {
                Text(problem, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
            }
            BookActionButton(
                when {
                    example -> "发布（示例）"
                    schoolPicker != null -> "去选学校"
                    operation.busy && (edit || ready) -> "提交中…"
                    edit -> "保存"
                    else -> "发布"
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled && !example && (schoolPicker != null || readyProblem == null),
                onClick = {
                    if (schoolPicker != null) {
                        schoolPicker.changeOpen = true
                        return@BookActionButton
                    }
                    val repo = checkNotNull(repository) { "提交二手书需要登录" }
                    val cents = checkNotNull(priceCents) { "提交二手书需要有效价格" }
                    val targets = photos
                    scope.launch {
                        operation.run(onCampus, { if (edit) onConflict() }, {
                            if (editing != null) {
                                repo.call { updateBook(it, editing.id, UpdateBookListing(cents, note.trim(), spot.trim(), contact.trim())) }
                                null
                            } else {
                                var uploadFailure: BookError? = null
                                for (target in targets.filter { it.media == null }) {
                                    val updated = bookResult { repo.upload(context, target.uri) }.fold(
                                        onSuccess = { target.copy(media = it, error = null) },
                                        onFailure = {
                                            val error = it.toBookError()
                                            uploadFailure = error
                                            target.copy(error = error)
                                        },
                                    )
                                    photos = photos.map { if (it.uri == target.uri) updated else it }
                                    if (uploadFailure?.campusRequired == true) break
                                }
                                uploadFailure?.let {
                                    if (it.campusRequired) onCampus()
                                    throw IOException("有照片未上传成功，请查看照片提示后重试")
                                }
                                val input = CreateBookListing(
                                    isbn = checkNotNull(confirmedIsbn) { "发布二手书需要确认 ISBN" },
                                    title = title.trim().takeIf { metadata == null },
                                    author = author.bookOptional().takeIf { metadata == null },
                                    publisher = publisher.bookOptional().takeIf { metadata == null },
                                    edition = edition.bookOptional().takeIf { metadata == null },
                                    listPrice = listPriceCents.takeIf { metadata == null },
                                    price = cents, condition = condition, hasNotes = notes,
                                    photos = photos.mapNotNull { it.media?.id }, courseNames = courseNames,
                                    note = note.bookOptional(), spot = spot.bookOptional(), contact = contact.trim(),
                                )
                                repo.call { createBook(it, input) }.id
                            }
                        }, onSchool = {
                            schools?.let {
                                it.refresh++
                                it.changeOpen = true
                            }
                        }, onSuccess = onSaved)
                    }
                },
            )
        }
    }

    previewImageId?.let { id ->
        SelectedImagePreview(
            photos.map { SelectedImage(it.id, it.uri) }, id, imageFiles,
            onClose = { previewImageId = null },
            onRemove = { removed -> photos = photos.filterNot { it.id == removed } },
            onMove = { from, to -> photos = moveSelectedImage(photos, from, to) },
        ) { edited, uri ->
            photos = photos.map { if (it.id == edited) it.copy(uri = uri, media = null, error = null) else it }
        }
    }

    if (scanning) {
        OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); scanning = false }, dialog = true) { close ->
            BookIsbnScanner(close) { decoded ->
                isbn = decoded
                close()
                lookup(decoded)
            }
        }
    }
}
