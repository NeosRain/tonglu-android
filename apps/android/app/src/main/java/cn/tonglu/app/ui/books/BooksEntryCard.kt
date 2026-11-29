package cn.tonglu.app.ui.books

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

private const val ENTRY_PAGE_SIZE = 50

@Composable
internal fun CommunityBooksLink(hasCourses: Boolean) {
    val access = LocalBooksAccess.current ?: return
    val repository = access.repository
    val count = if (repository != null && hasCourses) {
        bookLoad(repository, access.revision) {
            repository.list(myCourses = true, includeReserved = false, limit = ENTRY_PAGE_SIZE).items.size
        }.value
    } else null

    BooksEntryCard(count) { access.open(BooksEntry()) }
}

@Composable
internal fun BooksEntryCard(count: Int?, onClick: () -> Unit) {
    val subtitle = when (count) {
        null -> "校内教材低价流转，扫码就能卖"
        0 -> "校内教材低价流转"
        ENTRY_PAGE_SIZE -> "你的课程有 $ENTRY_PAGE_SIZE+ 本在售"
        else -> "你的课程有 $count 本在售"
    }
    val origin = rememberLaunchSource("community-books", 16.dp, AppColors.Surface)
    Surface(
        onClick = { origin.launch(onClick) },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().launchOrigin(origin),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = AppColors.Accent.copy(alpha = 0.13f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.MenuBook, null, tint = AppColors.Accent, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text("二手书", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = AppColors.TextSecondary)
        }
    }
}
