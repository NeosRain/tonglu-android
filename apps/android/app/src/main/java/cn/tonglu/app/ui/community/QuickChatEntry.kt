package cn.tonglu.app.ui.community

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.LocalSession
import cn.tonglu.app.data.community.QuickChatFeed
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceShape

@Composable
internal fun rememberQuickChatEntry(
    session: LocalSession?, schoolId: String?, postRestriction: String?, scopeQuery: String?,
    visible: Boolean, refresh: Int, load: suspend (String) -> QuickChatFeed, navigate: (CommunityDestination) -> Unit,
): (@Composable () -> Unit)? {
    if (session == null || schoolId == null || postRestriction != null || scopeQuery != CommunityScope.SCHOOL.query) {
        return null
    }
    val context = LocalContext.current
    var feed by remember(session.sessionId, schoolId) { mutableStateOf<QuickChatFeed?>(null) }
    val lastOpened = remember(session.quickChatOwner, visible) {
        context.quickChatVisits().getLong(session.quickChatOwner, 0L)
    }
    // 在网格外加载，滚出视口再回来、输入或清空搜索词都不重复请求。
    LaunchedEffect(session.sessionId, schoolId, visible, refresh) {
        if (!visible) return@LaunchedEffect
        communityResult { load(session.sessionId) }
            .onSuccess { page -> feed = page.takeIf { it.schoolId == schoolId } }
            .onFailure { Log.w("Community", "快聊摘要加载失败（${it.javaClass.simpleName}）") }
    }
    return {
        val now = quickChatNow(feed, visible)
        val unread = quickChatUnread(feed?.items.orEmpty(), lastOpened, now)
        QuickChatEntry(quickChatSummary(feed, now), quickChatBadge(unread)) {
            navigate(CommunityDestination.QuickChat(schoolId))
        }
    }
}

@Composable
private fun QuickChatEntry(summary: String, badge: String?, onClick: () -> Unit) {
    AppSurface(Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(44.dp).background(AppColors.Accent, AppSurfaceShape), contentAlignment = Alignment.Center) {
                Text("#", color = AppColors.OnAccent, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            }
            Column(Modifier.weight(1f)) {
                Text("校园快聊", color = AppColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(summary, color = AppColors.TextSecondary, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (badge != null) Text(badge, color = AppColors.AccentInk, fontSize = 13.sp)
        }
    }
}
