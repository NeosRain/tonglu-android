package cn.tonglu.app.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.SearchField
import cn.tonglu.app.ui.TopBarAvatar
import cn.tonglu.app.ui.notifications.NotificationBell
import com.kyant.backdrop.Backdrop

/** 搜索区的两种形态：首页/社区点按进全局搜索，二手书在框内直接输入。 */
internal sealed interface MainSearchMode {
    data class Open(val onClick: () -> Unit) : MainSearchMode
    data class Edit(val value: String, val onValueChange: (String) -> Unit) : MainSearchMode
}

/** 搜索框左端的范围入口：独立点击区，至少 48dp 高，最宽 112dp，超长省略。 */
@Composable
internal fun SearchScopeButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "MainSearchScope",
) {
    Row(
        modifier
            .testTag(testTag)
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .widthIn(max = 112.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f, fill = false),
            color = AppColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
        Icon(Icons.Rounded.KeyboardArrowDown, null, Modifier.size(16.dp), tint = AppColors.TextSecondary)
    }
}

/**
 * 首页、社区、二手书共用的第一行搜索顶栏：
 * `头像 | 搜索框[范围 ┊ 搜索图标 提示语 (尾部图标)] | 消息铃铛`。
 */
@Composable
internal fun MainSearchBar(
    backdrop: Backdrop?,
    topInset: Dp,
    modifier: Modifier = Modifier,
    contentPadding: Dp = 12.dp,
    showAvatar: Boolean = true,
    avatarName: String? = null,
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
    showNotifications: Boolean = true,
    notificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    scope: @Composable (enabled: Boolean) -> Unit,
    searchMode: MainSearchMode,
    searchHint: String,
    trailing: (@Composable (enabled: Boolean) -> Unit)? = null,
    searchReplacement: (@Composable (Modifier) -> Unit)? = null,
    below: (@Composable (enabled: Boolean) -> Unit)? = null,
) {
    val enabled = !OverlayDismissGuard.cooling()
    MainTopBar(
        backdrop = backdrop,
        topInset = topInset,
        modifier = modifier,
        contentPadding = contentPadding,
        below = below?.let { content -> { content(enabled) } },
    ) {
        if (showAvatar) {
            Box(Modifier.testTag("MainSearchAvatar")) {
                TopBarAvatar(avatarName, avatarPath, enabled = enabled, size = 34.dp, onClick = onAvatarClick)
            }
            Spacer(Modifier.width(8.dp))
        }
        if (searchReplacement != null) {
            searchReplacement(Modifier.weight(1f))
        } else {
            val open = searchMode as? MainSearchMode.Open
            val edit = searchMode as? MainSearchMode.Edit
            SearchField(
                value = edit?.value ?: "",
                onValueChange = { edit?.onValueChange?.invoke(it) },
                modifier = Modifier.weight(1f).testTag("MainSearchBox"),
                enabled = enabled,
                hint = searchHint,
                appGlass = true,
                leading = {
                    scope(enabled)
                    Box(Modifier.width(1.dp).height(18.dp).background(AppColors.Divider))
                    Spacer(Modifier.width(8.dp))
                },
                trailing = trailing?.let { content -> { content(enabled) } },
                onClick = open?.let { { it.onClick() } },
                minHeight = 48.dp,
            )
        }
        if (showNotifications) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.testTag("MainSearchBell")) {
                NotificationBell(notificationCount, enabled, AppColors.TextPrimary, onOpenNotifications)
            }
        }
    }
}
