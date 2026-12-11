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
import androidx.compose.runtime.Composable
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
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.launchClickable

@Composable
internal fun ProfileHeader(
    state: AppUiState, studentVerified: Boolean, onLogin: () -> Unit, onEdit: () -> Unit,
    myLevel: MyLevelDto?,
    onOpenMyLevel: (() -> Unit)? = null,
) {
    val session = state.session
    val ownProfile = LocalOwnPublicProfile.current
    val profile = ownProfile?.value
    val openProfile = LocalOpenPublicProfile.current
    val openEditor = LocalOpenProfileEditor.current
    val openSection = LocalOpenProfileSection.current
    val profileKey = session?.let { it.userId.ifBlank { it.username } }
    ProfileGroup(glass = true) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val avatarSize = if (session == null) 72.dp else 60.dp
                ProfileAvatar(session?.displayName, session?.avatarUrl, avatarSize,
                    Modifier.semantics {
                        contentDescription = if (session == null) "注册或登录" else "查看个人主页"
                    }.launchClickable(profileKey, avatarSize / 2, enabled = !state.busy,
                        onClick = if (profileKey == null) onLogin else {
                            { if (openProfile != null) openProfile(profileKey) else onEdit() }
                        }))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(session?.displayName ?: "你好，同学", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (session == null) "本机模式" else "@${session.username}",
                        style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (profileKey == null) {
                    Button(onClick = onLogin, enabled = !state.busy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Accent, contentColor = AppColors.OnAccent,
                        )) { Text("注册或登录") }
                } else {
                    IconButton(onClick = { if (openEditor != null) openEditor(profileKey, null) else onEdit() },
                        enabled = !state.busy, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Edit, "编辑资料", tint = AppColors.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (session == null) {
                Text("登录后可使用校园认证、成长等级和云同步。", color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), maxLines = 1) {
                    if (profile?.verifiedStudent ?: studentVerified) {
                        VerifiedStudentBadge()
                    }
                    if ("developer" in profile?.badges.orEmpty()) DeveloperBadge()
                    myLevel?.trustName?.takeIf { it.isNotBlank() }?.let {
                        ProfileBadge("信任 · $it", AppColors.TextSecondary)
                    }
                }
                onOpenMyLevel?.let { ProfileLevelEntry(myLevel, it) }
                val stats = profile?.ownStats ?: profile?.stats
                val id = profile?.id ?: session.userId.ifBlank { session.username }
                Row(Modifier.fillMaxWidth()) {
                    ProfileCount("动态", stats?.posts, Modifier.weight(1f), openSection?.let { { it(id, ProfileSection.Posts) } })
                    ProfileCount("关注", stats?.following, Modifier.weight(1f), openSection?.let { { it(id, ProfileSection.Following) } })
                    ProfileCount("粉丝", stats?.followers, Modifier.weight(1f), openSection?.let { { it(id, ProfileSection.Followers) } })
                }
                ownProfile?.error?.let { error ->
                    TextButton(onClick = { ownProfile.attempt++ }) { Text("$error，重试") }
                }
            }
        }
    }
}

@Composable
private fun ProfileCount(label: String, count: Int?, modifier: Modifier, onOpen: (() -> Unit)?) {
    Column(
        modifier.launchClickable(label, 12.dp, enabled = onOpen != null) { onOpen?.invoke() }
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(count?.toString() ?: "—", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProfileLevelEntry(level: MyLevelDto?, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().launchClickable("我的等级", 12.dp, onClick = onOpen)
        .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (level == null) "我的等级" else "Lv${level.level} · ${level.levelName}",
            modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (level != null) {
            LinearProgressIndicator(
                progress = { level.progress.coerceIn(0f, 1f) },
                modifier = Modifier.weight(1f).height(4.dp),
                color = AppColors.Accent,
                trackColor = AppColors.ChipIdle,
            )
            Text(
                when {
                    level.growthOptedOut -> "成长已关闭"
                    level.nextLevel == null -> "已达最高等级"
                    else -> "差 ${level.expToNext} 经验"
                },
                modifier = Modifier.weight(1f), color = AppColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        } else {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.TextSecondary)
        }
    }
}

@Composable
internal fun ProfileAvatar(name: String?, url: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(Modifier.size(size).clip(CircleShape).then(modifier)
        .border(1.dp, AppColors.Accent.copy(alpha = .45f), CircleShape).padding(4.dp),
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
