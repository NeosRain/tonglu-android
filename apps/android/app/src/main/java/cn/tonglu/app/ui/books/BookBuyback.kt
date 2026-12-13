package cn.tonglu.app.ui.books

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun BookBuyback(
    repository: BooksRepository,
    initialIsbn: String?,
    initialCondition: BookCondition?,
    verifiedAction: (() -> Unit) -> Unit,
    onCampus: () -> Unit,
    onBack: () -> Unit,
    onPublish: (String) -> Unit,
    onBooked: () -> Unit,
    scanOnOpen: Boolean = false,
) {
    var isbn by remember { mutableStateOf(initialIsbn.orEmpty()) }
    var queriedIsbn by remember { mutableStateOf(initialIsbn) }
    var condition by remember { mutableStateOf(initialCondition) }
    var sessionId by remember { mutableStateOf<String?>(null) }
    var contact by remember { mutableStateOf<String?>(null) }
    var scanning by rememberSaveable { mutableStateOf(scanOnOpen) }
    var quoteAttempt by remember { mutableIntStateOf(0) }
    var lookupAttempt by remember { mutableIntStateOf(0) }
    var sessionsAttempt by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val operation = bookPageOperation()
    val enabled = !operation.busy
    val normalized = normalizeBookIsbn(isbn)
    val quote = queriedIsbn?.let { code ->
        bookLoad(repository, code, quoteAttempt) { repository.quoteBuyback(code) }
    }
    val catalog = queriedIsbn?.let { code ->
        bookLoad<BookMetadata>(repository, code, lookupAttempt) { repository.lookup(code) }
    }
    val result = quote?.value
    val bookTitle = catalog?.value?.title ?: result?.title
    val poster = queriedIsbn?.let { bookPoster(it, bookTitle.orEmpty(), condition = condition?.let { bookConditionLabel(it.name) }) }
    val chosenCondition = condition
    val chosenPrice = chosenCondition?.let { result?.takeIf { quote -> quote.accepting }?.prices?.get(it) }
    val sessions = if (chosenPrice != null) {
        bookLoad(repository, sessionsAttempt) { repository.listBuybackSessions() }
    } else null
    val session = sessions?.value?.firstOrNull { it.id == sessionId && it.remaining > 0 }
    val previousContact = if (session != null && contact == null) {
        bookLoad(repository) { repository.latestListingContact() }
    } else null
    val contactValue = contact ?: previousContact?.value.orEmpty()

    fun changeBook() {
        queriedIsbn = null
        condition = null
        sessionId = null
        operation.error = null
    }

    BooksPage("卖给平台", { if (enabled) onBack() }) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(BookSize.inset),
            verticalArrangement = Arrangement.spacedBy(BookSize.inset),
        ) {
            BookSectionLabel("把用完的书，卖给平台。")
            BookSection {
                if (queriedIsbn == null) {
                    BookField("ISBN（必填）", isbn, { isbn = it }, 40)
                    if (isbn.isNotBlank() && normalized == null) BookErrorText("ISBN 格式或校验位不正确")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
                        BookSecondaryButton("扫 ISBN", { scanning = true })
                        BookActionButton("查询收价", { queriedIsbn = normalized }, enabled = normalized != null)
                    }
                } else {
                    if (catalog?.value == null) Row(horizontalArrangement = Arrangement.spacedBy(BookSize.gap), verticalAlignment = Alignment.CenterVertically) {
                        if (poster != null) BookPosterCover(poster, Modifier.width(60.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
                            result?.title?.takeIf(String::isNotBlank)?.let { BookTitle(it) }
                            Text("ISBN · $queriedIsbn", color = BooksColors.secondary)
                        }
                    }
                    catalog?.let { BookIsbnResult(it) { lookupAttempt++ } }
                    BookSecondaryButton("更换 ISBN", ::changeBook, enabled = enabled)
                    when {
                        quote?.error != null -> BookErrorText(quote.error.message) { quoteAttempt++ }
                        result == null && (catalog?.loaded == true || catalog?.error != null) -> BookLoading()
                        result != null && !result.accepting -> {
                            Text(buybackUnavailableLabel(result.reason), color = BooksColors.ink, fontWeight = FontWeight.Medium)
                            BookActionButton("自己挂卖", { onPublish(result.isbn) })
                        }
                    }
                }
            }
            if (result?.accepting == true) {
                BookSection {
                    BookSectionLabel("选择成色")
                    Text("盗版、复印本、缺页或大面积涂写的书不收。到场验书后确认实收金额。",
                        color = BooksColors.secondary)
                    Column(Modifier.selectableGroup()) {
                        BookCondition.entries.forEach { grade ->
                            val price = result.prices?.get(grade)
                            BuybackChoice(
                                "${bookConditionLabel(grade.name)} · ${price?.let(::formatBuybackPrice) ?: "暂无收价"}",
                                buybackConditionDescription(grade),
                                selected = condition == grade,
                                enabled = enabled && price != null,
                            ) {
                                condition = grade
                                operation.error = null
                            }
                        }
                    }
                }
                if (sessions?.value?.isEmpty() == true) {
                    BookEmptyState("暂无开放场次", "稍后可再查询可预约的时间", "重新查询", { sessionsAttempt++ })
                } else if (sessions != null) BookSection {
                    BookSectionLabel("选择收书场次")
                    val open = sessions.value
                    when {
                        sessions.error != null -> BookErrorText(sessions.error.message) { sessionsAttempt++ }
                        open == null -> BookLoading()
                        else -> Column(Modifier.selectableGroup()) {
                            open.forEach { slot ->
                                BuybackChoice(
                                    bookSessionTime(slot.startsAt, slot.endsAt),
                                    "${slot.place} · 剩余 ${slot.remaining} 个名额",
                                    selected = session?.id == slot.id,
                                    enabled = enabled && slot.remaining > 0,
                                ) {
                                    sessionId = slot.id
                                    operation.error = null
                                }
                            }
                        }
                    }
                }
                if (session != null) BookSection {
                    BookField("联系方式（必填）", contactValue, { contact = it; operation.error = null }, 60, enabled = enabled)
                    if (previousContact?.error != null) Text("挂书联系方式加载失败，可以手动填写。", color = BooksColors.secondary)
                }
            }
            BookErrorText(operation.error)
        }
        if (result?.accepting == true && chosenCondition != null && chosenPrice != null && session != null) {
            BookActionButton(
                if (operation.busy) "提交中…" else "确认预约 · ${formatBuybackPrice(chosenPrice)}",
                onClick = {
                    verifiedAction {
                        scope.launch {
                            operation.run(onCampus, {
                                sessionId = null
                                quoteAttempt++
                                sessionsAttempt++
                            }, {
                                repository.bookBuyback(CreateBuybackOrder(result.isbn, chosenCondition, session.id, contactValue.trim()))
                            }) { onBooked() }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = BookSize.inset, vertical = BookSize.small),
                enabled = enabled && contactValue.isNotBlank(),
            )
        }
    }
    if (scanning) {
        OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); scanning = false }, dialog = true) { close ->
            BookIsbnScanner(close) { decoded ->
                isbn = decoded
                queriedIsbn = decoded
                close()
            }
        }
    }
}

@Composable
private fun BuybackChoice(
    title: String, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = BookSize.small),
        horizontalArrangement = Arrangement.spacedBy(BookSize.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f)) {
            BookTag(title, highlighted = selected, maxLines = 2)
            Text(description, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun buybackConditionDescription(condition: BookCondition): String = when (condition) {
    BookCondition.NEW -> "未使用，无折痕和笔记"
    BookCondition.LIKE_NEW -> "轻微翻阅，基本无磨损和笔记"
    BookCondition.GOOD -> "有少量笔记或折痕，内页完整"
    BookCondition.WORN -> "封面或书角明显磨损，内页完整可读"
}

internal fun bookSessionTime(startsAt: String, endsAt: String): String {
    val start = bookTimestampMillis(startsAt)?.let(::Date) ?: return "$startsAt – $endsAt"
    val end = bookTimestampMillis(endsAt)?.let(::Date) ?: return "$startsAt – $endsAt"
    val campusZone = TimeZone.getTimeZone("Asia/Shanghai")
    val day = SimpleDateFormat("yyyy年M月d日", Locale.CHINA).apply { timeZone = campusZone }
    val time = SimpleDateFormat("HH:mm", Locale.CHINA).apply { timeZone = campusZone }
    val startDay = day.format(start)
    val endDay = day.format(end)
    val endLabel = if (startDay == endDay) time.format(end) else "$endDay ${time.format(end)}"
    return "$startDay ${time.format(start)} – $endLabel"
}
