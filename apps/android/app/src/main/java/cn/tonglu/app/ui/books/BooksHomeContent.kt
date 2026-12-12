package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import cn.tonglu.app.ui.school.LocalSchoolNavigation

@Composable
internal fun BookPublishPill(onPublish: () -> Unit, modifier: Modifier = Modifier) {
    val palette = BooksColors
    val origin = rememberLaunchSource("books-publish", 24.dp, palette.pill)
    Button(
        onClick = { origin.launch(onPublish) },
        modifier = modifier.heightIn(min = 48.dp).launchOrigin(origin),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = palette.pill, contentColor = palette.pillInk),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
    ) {
        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.book_publish_action), fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun BookBuybackEntry(
    session: BuybackSession?,
    sessions: BookLoad<List<BuybackSession>>?,
    onRetry: () -> Unit,
    onClick: () -> Unit,
) {
    val palette = BooksColors
    val origin = rememberLaunchSource("books-buyback", 16.dp, palette.slip)
    val tear = 104.dp
    Column {
        BookSlip(tear, Modifier.launchOrigin(origin).clickable(role = Role.Button) { origin.launch(onClick) }) {
            Column(Modifier.weight(1f).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(6.dp).background(palette.moss, CircleShape))
                    Text(stringResource(R.string.book_buyback_kicker), color = palette.moss,
                        style = MaterialTheme.typography.labelSmall)
                }
                if (session != null) {
                    Text(bookSessionTime(session.startsAt, session.endsAt), style = MaterialTheme.typography.titleSmall)
                    Text(session.place, style = MaterialTheme.typography.titleSmall)
                } else if (sessions?.value != null) {
                    val label = if (sessions.value.isEmpty()) R.string.book_buyback_no_session else R.string.book_buyback_full
                    Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                }
                Text(stringResource(R.string.book_buyback_summary), color = palette.secondary,
                    style = MaterialTheme.typography.bodySmall)
            }
            Column(Modifier.width(tear).padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (session != null) Text(stringResource(R.string.book_buyback_slots, session.remaining),
                    color = palette.moss, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.book_buyback_check_price),
                    Modifier.background(palette.pill, CircleShape).padding(horizontal = 9.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall, color = palette.pillInk, fontWeight = FontWeight.Bold)
            }
        }
        sessions?.error?.let { BookErrorText(it.message, onRetry) }
    }
}

@Composable
internal fun BookWantedCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = BooksColors
    val shape = RoundedCornerShape(15.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(palette.slip).border(1.dp, palette.line, shape)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.book_wanted_card_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.book_wanted_card_summary), color = palette.secondary,
                style = MaterialTheme.typography.bodySmall)
        }
        BookChip(stringResource(R.string.book_wanted_card_action), onClick)
    }
}

@Composable
internal fun BookShelf(
    title: String,
    rows: List<BookListing>,
    onDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    courses: Boolean = false,
    columns: Int = 1,
    onMore: (() -> Unit)? = null,
) {
    val posters = remember(rows, columns) { distinctBookPosters(rows.map(BookListing::poster), columns) }
    val horizontal = columns == 1
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = if (horizontal) 16.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (onMore != null) TextButton(onClick = onMore) { Text(stringResource(R.string.book_shelf_all)) }
        }
        if (horizontal) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(rows, key = { _, book -> book.id }) { index, listing ->
                    BookShelfTile(listing, posters[index], courses, Modifier.width(164.dp)) { onDetail(listing.id) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { index, listing ->
                    key(listing.id) {
                        BookShelfTile(listing, posters[index], courses, Modifier.weight(1f)) { onDetail(listing.id) }
                    }
                }
                repeat(columns - rows.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BookShelfTile(listing: BookListing, poster: BookPoster, course: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = BooksColors
    val origin = rememberLaunchSource(listing.id, 12.dp, palette.ground)
    Column(modifier.clickable { origin.launch(onClick) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BookPosterCover(poster, Modifier.fillMaxWidth().launchOrigin(origin))
        if (course) {
            val name = listing.book?.courseTags?.singleOrNull()?.courseName
            Text(
                if (name == null) stringResource(R.string.book_hero_courses_match)
                else stringResource(R.string.book_course_match, name),
                Modifier.padding(top = 3.dp).background(palette.mossSurface, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                color = palette.moss, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(listing.book?.title ?: "已移除的二手书", style = MaterialTheme.typography.titleSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        BookLocationTag(listing)
        val metadata = listOfNotNull(listing.book?.edition?.takeIf(String::isNotBlank), listing.condition?.label)
        if (metadata.isNotEmpty()) Text(metadata.joinToString(" · "), color = palette.secondary,
            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (listing.book != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCurrentPrice(listing.price)
                listing.book.listPrice?.takeIf { it > 0 }?.let { BookOriginalPrice(it, Modifier.weight(1f, fill = false)) }
            }
            if (listing.official) BookOfficialTag()
        }
    }
}

@Composable
internal fun BookRecentPanel(rows: List<BookListing>, posters: List<BookPoster>, onDetail: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(15.dp)
    Column(modifier.background(BooksColors.slip, shape).border(1.dp, BooksColors.line, shape).padding(horizontal = 14.dp)) {
        Text(stringResource(R.string.book_recent_shelf), Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        rows.forEachIndexed { index, listing ->
            key(listing.id) {
                BookListingRow(listing, posters[index]) { onDetail(listing.id) }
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
    val palette = BooksColors
    val origin = rememberLaunchSource(listing.id, 12.dp, palette.ground)
    val click = if (onClick == null) Modifier else Modifier.launchOrigin(origin).clickable { origin.launch(onClick) }
    Column(modifier.fillMaxWidth().then(click)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookPosterCover(poster, Modifier.width(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(listing.book?.title ?: "已移除的二手书", style = MaterialTheme.typography.titleSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val summary = listing.summary(supporting)
                if (summary.isNotBlank()) Text(summary, color = palette.secondary, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                BookLocationTag(listing)
                if (listing.official) BookOfficialTag()
            }
            if (listing.book != null) Column(horizontalAlignment = Alignment.End) {
                BookCurrentPrice(listing.price)
                listing.book.listPrice?.takeIf { it > 0 }?.let { BookOriginalPrice(it) }
            }
        }
        HorizontalDivider(color = palette.line)
    }
}

@Composable
private fun BookLocationTag(listing: BookListing) {
    val label = listing.locationLabel(LocalSchoolNavigation.current?.school?.id) ?: return
    Text(label, Modifier.background(BooksColors.chip, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp),
        color = BooksColors.secondary, style = MaterialTheme.typography.labelSmall,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BookCurrentPrice(price: Int) {
    Text(bookPriceLabel(price), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        color = if (price == 0) BooksColors.moss else BooksColors.ink, maxLines = 1)
}

@Composable
private fun BookOriginalPrice(price: Int, modifier: Modifier = Modifier) {
    Text("¥${formatBookYuan(price)}", modifier, color = BooksColors.dim, style = MaterialTheme.typography.labelSmall,
        textDecoration = TextDecoration.LineThrough, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BookOfficialTag() {
    val shape = RoundedCornerShape(4.dp)
    Text(stringResource(R.string.book_official), Modifier.background(BooksColors.mossSurface, shape)
        .padding(horizontal = 5.dp, vertical = 1.dp), color = BooksColors.moss,
        style = MaterialTheme.typography.labelSmall, maxLines = 1)
}

private fun BookListing.summary(supporting: String? = null): String = listOfNotNull(
    supporting,
    status.label.takeUnless { status == BookListingStatus.ON_SALE },
    book?.edition?.takeIf(String::isNotBlank),
    condition?.label,
    seller?.displayName,
    book?.courseTags.orEmpty().joinToString(" · ") { it.courseName }.takeIf(String::isNotBlank),
).joinToString(" · ")

internal fun bookPriceLabel(price: Int): String = if (price == 0) "赠送" else "¥${formatBookYuan(price)}"
