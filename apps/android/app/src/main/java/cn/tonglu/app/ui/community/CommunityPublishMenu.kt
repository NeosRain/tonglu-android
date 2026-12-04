package cn.tonglu.app.ui.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.dialogWindow
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.OverlayMotion
import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.glass.blurredScrim
import cn.tonglu.app.ui.overlayMotion
import cn.tonglu.app.ui.rememberOverlayMotionImpl
import cn.tonglu.app.ui.square.categoryTint

internal enum class PublishMenuAction { Dynamic, Article, Book, Drafts }

@Composable
internal fun CommunityPublishMenu(
    origin: ContainerOrigin?,
    draftCount: Int,
    onClose: (PublishMenuAction?) -> Unit,
) {
    var action by remember { mutableStateOf<PublishMenuAction?>(null) }
    val motion = rememberOverlayMotionImpl(
        onClose = { OverlayDismissGuard.arm(); onClose(action) },
        predictive = OverlayMotion.enabledState, selfDrag = true, origin = origin, takePending = false,
    )
    fun select(next: PublishMenuAction) {
        if (!motion.isClosing) {
            action = next
            motion.requestClose()
        }
    }
    Dialog(
        onDismissRequest = motion::requestClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().blurredScrim(.48f, LocalView.current.dialogWindow()) {
                motion.shadeOpacity(includeReduced = true)
            }
                .clickable(onClickLabel = "关闭发布菜单", onClick = motion::requestClose))
            val panelColor = AppColors.SurfaceOpaque
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 600.dp).fillMaxWidth()
                    .overlayMotion(motion, fade = true, containerColor = panelColor, destinationCorner = 28.dp, dimBehind = false),
                color = panelColor, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PublishMenuItem("动态", Icons.Outlined.PhotoCamera, AppColors.Accent, Modifier.weight(1f)) {
                            select(PublishMenuAction.Dynamic)
                        }
                        PublishMenuItem("图文", Icons.AutoMirrored.Outlined.Article, categoryTint("NOTES"), Modifier.weight(1f)) {
                            select(PublishMenuAction.Article)
                        }
                        PublishMenuItem("二手书", Icons.Outlined.AutoStories, categoryTint("SECOND_HAND"), Modifier.weight(1f)) {
                            select(PublishMenuAction.Book)
                        }
                    }
                    if (draftCount > 0) OutlinedButton(onClick = { select(PublishMenuAction.Drafts) },
                        modifier = Modifier.padding(top = 12.dp)) { Text("你有 ${draftCount} 篇草稿") }
                    FilledTonalButton(onClick = motion::requestClose, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = AppColors.ChipIdle,
                            contentColor = AppColors.TextPrimary)) { Text("取消") }
                }
            }
        }
    }
}

@Composable
private fun PublishMenuItem(label: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(color = tint.copy(alpha = 0.14f), shape = RoundedCornerShape(15.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(48.dp).padding(11.dp))
        }
        Text(label, color = AppColors.TextPrimary)
    }
}

@Composable
internal fun CommunityDraftList(
    drafts: List<CommunityDraft>, onEdit: (CommunityDraft) -> Unit, onDelete: (String) -> Unit, onClose: () -> Unit,
) {
    var pendingEdit by remember { mutableStateOf<CommunityDraft?>(null) }
    var pendingDelete by remember { mutableStateOf<CommunityDraft?>(null) }
    OverlayLayerHost(dialog = true, onClose = { pendingEdit?.let(onEdit) ?: onClose() }) { close ->
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
                Text("草稿", style = MaterialTheme.typography.titleLarge)
            }
            if (drafts.isEmpty()) Text("暂无草稿", color = AppColors.TextSecondary, modifier = Modifier.padding(16.dp))
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp)) {
                items(drafts, key = CommunityDraft::id) { draft ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable {
                            pendingEdit = draft
                            close()
                        }.padding(vertical = 10.dp)) {
                            Text(draft.title.ifBlank { markdownExcerpt(draft.body).ifBlank { draft.kind.label } },
                                color = AppColors.TextPrimary, fontWeight = FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(draft.kind.label, draft.board?.name, draft.topics.firstOrNull()?.name?.let { "#$it" })
                                .joinToString(" · "), color = AppColors.TextSecondary)
                        }
                        IconButton(onClick = { pendingDelete = draft }) {
                            Icon(Icons.Outlined.DeleteOutline, "删除草稿", tint = AppColors.TextSecondary)
                        }
                    }
                    HorizontalDivider(color = AppColors.Divider)
                }
            }
        }
        pendingDelete?.let { draft ->
            OriginAlertDialog(onDismissRequest = { pendingDelete = null }, title = { Text("删除这篇草稿？") },
                confirmButton = {
                    TextButton(onClick = { closeWith { pendingDelete = null; onDelete(draft.id) } }) {
                        Text("删除", color = AppColors.Danger)
                    }
                },
                dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } })
        }
    }
}
