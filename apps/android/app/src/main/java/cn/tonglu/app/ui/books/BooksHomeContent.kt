package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.*
import cn.tonglu.app.ui.glass.appSurface
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

@Composable
internal fun BookPublishPill(onPublish: () -> Unit, modifier: Modifier = Modifier) {
    val palette = BooksColors
    val origin = rememberLaunchSource("books-publish", 24.dp, palette.pill)
    Button(
        onClick = { origin.launch(onPublish) },
        modifier = modifier.heightIn(min = 48.dp).launchOrigin(origin),
        contentPadding = PaddingValues(horizontal = BookSize.inset, vertical = BookSize.small),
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
    val origin = rememberLaunchSource("books-buyback", BookSize.corner, palette.slip)
    val actionWidth = 104.dp
    Column {
        BookSlip(Modifier.launchOrigin(origin).clickable(role = Role.Button) { origin.launch(onClick) }) {
            Column(Modifier.weight(1f).padding(BookSize.gap), verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BookSize.tight)) {
                    Box(Modifier.size(6.dp).background(palette.accent, CircleShape))
                    Text(stringResource(R.string.book_buyback_kicker), color = palette.accent,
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
            Column(Modifier.width(actionWidth).padding(horizontal = BookSize.small, vertical = BookSize.gap),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(BookSize.tight)) {
                if (session != null) Text(stringResource(R.string.book_buyback_slots, session.remaining),
                    color = palette.accent, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.book_buyback_check_price),
                    Modifier.background(palette.pill, CircleShape).padding(horizontal = BookSize.small, vertical = BookSize.tight),
                    style = MaterialTheme.typography.labelSmall, color = palette.pillInk, fontWeight = FontWeight.Bold)
            }
        }
        sessions?.error?.let { BookErrorText(it.message, onRetry) }
    }
}

@Composable
internal fun BooksShortcuts(onMine: () -> Unit, onWanted: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
        BookShortcut("我的二手书", "在售与订单", Icons.Outlined.MenuBook, onMine, Modifier.weight(1f))
        BookShortcut("求购专区", "发布求购", Icons.Rounded.Search, onWanted, Modifier.weight(1f))
    }
}

@Composable
private fun BookShortcut(title: String, hint: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val origin = rememberLaunchSource(title, BookSize.corner, BooksColors.slip)
    Row(modifier.launchOrigin(origin).appSurface().clickable(role = Role.Button) { origin.launch(onClick) }
        .padding(BookSize.small), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BookSize.small)) {
        Icon(icon, null, Modifier.size(20.dp), tint = BooksColors.accent)
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(hint, color = BooksColors.secondary, style = MaterialTheme.typography.labelSmall)
        }
    }
}
