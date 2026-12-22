package cn.tonglu.app.ui.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import cn.tonglu.app.ui.glass.MainTopBarHeight
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.MyLevelDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.launchClickable
import cn.tonglu.app.ui.theme.ProfileCoverStyle

/** 「我的」大卡片离屏幕两边的距离，和社区帖子卡片一致。 */
internal val ProfileCardGutter = 10.dp

@Composable
internal fun ProfileHeader(
    state: AppUiState, studentVerified: Boolean, onLogin: () -> Unit, onEdit: () -> Unit,
    myLevel: MyLevelDto?,
    onOpenMyLevel: (() -> Unit)? = null,
    coverInset: Dp? = null,
    onCoverHeight: (Int) -> Unit = {},
) {
    val session = state.session
    val ownProfile = LocalOwnPublicProfile.current
    val profile = ownProfile?.value
    val openProfile = LocalOpenPublicProfile.current
    val openEditor = LocalOpenProfileEditor.current
    val openSection = LocalOpenProfileSection.current
    val profileKey = session?.let { it.userId.ifBlank { it.username } }
    val cover = coverInset != null
    val assignment = LocalSchoolNavigation.current?.assignment
    val identity: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val avatarSize = if (cover) 76.dp else if (session == null) 72.dp else 60.dp
            ProfileAvatar(session?.displayName, session?.avatarUrl, avatarSize,
                Modifier.semantics {
                    contentDescription = if (session == null) "注册或登录" else "查看个人主页"
                }.launchClickable(profileKey, avatarSize / 2, enabled = !state.busy,
                    onClick = if (profileKey == null) onLogin else {
                        { if (openProfile != null) openProfile(profileKey) else onEdit() }
                    }), onCover = cover)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(session?.displayName ?: "你好，同学", style = MaterialTheme.typography.titleLarge,
                    color = if (cover) Color.White else AppColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val school = if (cover) assignment?.school?.name?.plus(if (assignment.chsiVerified) " ✓" else "") else null
                val account = if (session == null) "本机模式" else "@${session.username}"
                Text(listOfNotNull(account, school).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                    color = if (cover) Color.White else AppColors.TextSecondary,
                    maxLines = if (cover) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
            val edit = { if (profileKey != null && openEditor != null) openEditor(profileKey, null) else onEdit() }
            when {
                cover -> Button(onClick = if (session == null) onLogin else edit, enabled = !state.busy,
                    shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = .24f),
                        contentColor = Color.White)) {
                    Text(if (session == null) "注册或登录" else "编辑资料", style = MaterialTheme.typography.labelMedium)
                }
                profileKey == null -> Button(onClick = onLogin, enabled = !state.busy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)
                ) { Text("注册或登录") }
                else -> IconButton(onClick = edit, enabled = !state.busy, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Edit, "编辑资料", tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    val counts: @Composable () -> Unit = {
        if (session != null) {
            val stats = profile?.ownStats ?: profile?.stats
            val id = profile?.id ?: session.userId.ifBlank { session.username }
            Row(Modifier.fillMaxWidth()) {
                ProfileCount("动态", stats?.posts, Modifier.weight(1f), cover, openSection?.let { { it(id, ProfileSection.Posts) } })
                ProfileCount("关注", stats?.following, Modifier.weight(1f), cover, openSection?.let { { it(id, ProfileSection.Following) } })
                ProfileCount("粉丝", stats?.followers, Modifier.weight(1f), cover, openSection?.let { { it(id, ProfileSection.Followers) } })
            }
        }
    }
    if (coverInset != null) {
        val avatarColor = profile?.avatarColor?.let { Color(android.graphics.Color.parseColor(it)) }
        val coverColors = ProfileCoverStyle.resolve(avatarColor, AppColors.Accent, AppTheme.darkState)
        val gradient = Brush.linearGradient(listOf(coverColors.start, coverColors.end))
        Column(Modifier.fillMaxWidth().onSizeChanged { onCoverHeight(it.height) }.heightIn(min = 250.dp)
            .background(gradient).padding(start = 18.dp, end = 18.dp,
                top = coverInset + MainTopBarHeight + 6.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            identity()
            counts()
        }
    }
    Box(if (cover) Modifier.padding(horizontal = ProfileCardGutter, vertical = 12.dp) else Modifier) {
        ProfileGroup(glass = !cover) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!cover) identity()
                if (session == null) {
                    Text("登录后可使用校园认证、成长等级和云同步。", color = AppColors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    if (cover) onOpenMyLevel?.let { ProfileLevelEntry(myLevel, it) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (profile?.verifiedStudent ?: studentVerified) VerifiedStudentBadge()
                        if ("developer" in profile?.badges.orEmpty()) DeveloperBadge()
                        myLevel?.trustName?.takeIf { it.isNotBlank() }?.let {
                            ProfileBadge("信任 · $it", AppColors.TextSecondary)
                        }
                        if (cover && assignment?.chsiVerified == true) ProfileBadge("学信网已认证 ✓", AppColors.Accent)
                        if (cover) assignment?.campus?.name?.let { ProfileBadge(it, AppColors.TextSecondary) }
                    }
                    if (!cover) {
                        onOpenMyLevel?.let { ProfileLevelEntry(myLevel, it) }
                        counts()
                    }
                    ownProfile?.error?.let { error ->
                        TextButton(onClick = { ownProfile.attempt++ }) { Text("$error，重试") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileCount(label: String, count: Int?, modifier: Modifier, cover: Boolean, onOpen: (() -> Unit)?) {
    Column(
        modifier.launchClickable(label, 12.dp, enabled = onOpen != null) { onOpen?.invoke() }
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(count?.toString() ?: "—", color = if (cover) Color.White else AppColors.TextPrimary,
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, color = if (cover) Color.White else AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProfileLevelEntry(level: MyLevelDto?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().launchClickable("我的等级", 12.dp, onClick = onOpen)
        .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (level == null) "我的等级" else "Lv${level.level} · ${level.levelName}",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (level != null) {
                Text(
                    when {
                        level.growthOptedOut -> "成长已关闭"
                        level.nextLevel == null -> "已达最高等级"
                        else -> "差 ${level.expToNext} 经验升 Lv${level.nextLevel}"
                    },
                    modifier = Modifier.weight(1f), color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                )
            } else {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.TextSecondary)
            }
        }
        if (level != null) LinearProgressIndicator(
            progress = { level.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp),
            color = AppColors.Accent, trackColor = AppColors.ChipIdle, drawStopIndicator = {},
        )
    }
}

@Composable
internal fun ProfileAvatar(
    name: String?, url: String?, size: Dp, modifier: Modifier = Modifier, onCover: Boolean = false,
) {
    Box(Modifier.size(size).clip(CircleShape).then(modifier)
        .then(if (onCover) Modifier.background(AppColors.SurfaceOpaque).border(2.dp, Color.White, CircleShape).padding(2.dp)
            else Modifier.border(1.dp, AppColors.Accent.copy(alpha = .45f), CircleShape).padding(4.dp)),
        contentAlignment = Alignment.Center) {
        if (name == null) {
            Surface(Modifier.fillMaxSize(), shape = CircleShape, color = AppColors.ChipIdle) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PersonOutline, null, Modifier.size(30.dp), tint = AppColors.Accent)
                }
            }
        } else {
            ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                UserAvatar(name, url, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun ProfileGroup(glass: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (glass) {
        AppSurface(Modifier.fillMaxWidth(), content = content)
    } else {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
            Column(content = content)
        }
    }
}
