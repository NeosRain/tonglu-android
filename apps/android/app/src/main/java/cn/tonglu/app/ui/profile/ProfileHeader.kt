package cn.tonglu.app.ui.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.MyLevelDto
import cn.tonglu.app.data.PublicProfileDto
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.launchClickable
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource

@Composable
internal fun ProfileHeader(
    state: AppUiState, onLogin: () -> Unit, onEdit: () -> Unit,
    profile: PublicProfileDto? = null, onOpenMyLevel: (() -> Unit)? = null,
) {
    val session = state.session
    val openProfile = LocalOpenPublicProfile.current
    val profileKey = session?.let { it.userId.ifBlank { it.username } }
    ProfileGroup {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(session?.displayName, session?.avatarUrl, 72.dp,
                    Modifier.semantics {
                        contentDescription = if (session == null) "注册或登录" else "查看个人主页"
                    }.launchClickable(profileKey, 36.dp, enabled = !state.busy,
                        onClick = if (profileKey == null) onLogin else {
                            { if (openProfile != null) openProfile(profileKey, false) else onEdit() }
                        }))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(session?.displayName ?: "你好，同学", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                    val origin = rememberLaunchSource("edit-profile", 20.dp)
                    FilledTonalButton(onClick = { origin.launch {
                        if (openProfile != null) openProfile(profileKey, true) else onEdit()
                    } }, enabled = !state.busy,
                        modifier = Modifier.launchOrigin(origin),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary,
                        )) { Text("编辑资料") }
                }
            }
            if (session == null) {
                Text("登录后可使用校园认证、成长等级和云同步。", color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (profile?.verifiedStudent ?: (state.campusIdentity?.studentVerified == true)) {
                        VerifiedStudentBadge()
                    }
                    if ("developer" in profile?.badges.orEmpty()) DeveloperBadge()
                    state.myLevel?.trustName?.takeIf { it.isNotBlank() }?.let {
                        ProfileBadge("信任 · $it", AppColors.TextSecondary)
                    }
                    profile?.profileTags?.forEach { ProfileBadge(it, AppColors.TextSecondary) }
                    if (onOpenMyLevel == null) {
                        state.myLevel?.let { ProfileBadge("Lv${it.level}", AppColors.TextSecondary) }
                    }
                }
                profile?.bio?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                onOpenMyLevel?.let { ProfileLevelEntry(state.myLevel, it) }
            }
        }
    }
}

@Composable
internal fun ProfileCount(label: String, count: Int?, modifier: Modifier, onOpen: (() -> Unit)?) {
    Column(
        modifier.launchClickable(label, 12.dp, enabled = onOpen != null) { onOpen?.invoke() }
            .heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(count?.toString() ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProfileLevelEntry(level: MyLevelDto?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().launchClickable("我的等级", 12.dp, onClick = onOpen)
        .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (level == null) "我的等级" else "Lv${level.level} · ${level.levelName}",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.TextSecondary)
        }
        if (level != null) {
            LinearProgressIndicator(
                progress = { level.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = AppColors.Accent,
                trackColor = AppColors.ChipIdle,
            )
            Text(
                when {
                    level.growthOptedOut -> "成长等级已关闭，已获得的经验保留"
                    level.nextLevel == null -> "已达最高等级"
                    else -> "距 Lv${level.nextLevel} 还差 ${level.expToNext} 点经验"
                },
                color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
            )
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
internal fun ProfileGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) {
        Column(content = content)
    }
}
