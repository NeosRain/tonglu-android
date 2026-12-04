package cn.tonglu.app.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.LearningArticle
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

internal enum class LibraryPage(val title: String) {
    Catalog("公共书库"), Personal("我的书库"), Continue("继续阅读"),
}

@Composable
internal fun LibraryPageHeader(selected: LibraryPage, onSelect: (LibraryPage) -> Unit, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回上一级") }
        Text("书库", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibraryPage.entries.forEach { page ->
            FilterChip(selected = page == selected, onClick = { onSelect(page) }, label = { Text(page.title) })
        }
    }
}

@Composable
internal fun LibraryContinuePage(
    recent: LearningArticle?,
    loading: Boolean,
    onOpen: (LearningArticle) -> Unit,
    onHistory: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (recent != null) {
            val origin = rememberLaunchSource(recent.id, 16.dp)
            Surface(
                onClick = { origin.launch { onOpen(recent) } },
                color = AppColors.Surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().launchOrigin(origin),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(recent.title, style = MaterialTheme.typography.titleMedium)
                    Text("继续上次阅读", color = AppColors.AccentInk, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (loading) {
            CircularProgressIndicator(Modifier.size(24.dp))
        } else {
            Text("没有可续读的内容", color = AppColors.TextSecondary)
        }
        TextButton(onClick = onHistory) { Text("阅读记录") }
    }
}
