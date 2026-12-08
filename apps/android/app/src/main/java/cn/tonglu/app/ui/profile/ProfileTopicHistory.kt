package cn.tonglu.app.ui.profile

import android.util.Log
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.community.TopicVisit
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.data.community.topicHistoryStore
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LaboratoryCommunityScreen
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.ProfileCommunityContent
import cn.tonglu.app.ui.community.CommunityStatus
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.relativeIsoTime
import cn.tonglu.app.ui.rememberLaunchSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ProfileTopicHistory(
    state: AppUiState, viewModel: AppViewModel, onOpenMaterial: (String) -> Unit, onClose: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { topicHistoryStore(context) }
    val scope = rememberCoroutineScope()
    var visits by remember { mutableStateOf(emptyList<TopicVisit>()) }
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var topicId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteOpen by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteFailed by remember { mutableStateOf(false) }
    LaunchedEffect(store, attempt, topicId) {
        if (topicId != null) return@LaunchedEffect
        loading = true
        loadFailed = false
        communityResult { withContext(Dispatchers.IO) { store.all() } }
            .onSuccess { visits = it }
            .onFailure {
                Log.w("TopicHistory", "本机话题浏览记录读取失败（${it.javaClass.simpleName}）")
                loadFailed = true
            }
        loading = false
    }
    fun confirmDelete(id: String?) {
        deleteId = id
        deleteFailed = false
        deleteOpen = true
    }
    fun dismissDelete() {
        OverlayDismissGuard.arm()
        deleteOpen = false
    }
    OverlayLayerHost(onClose = onClose, backEnabled = topicId == null && !deleting) { requestClose ->
        val canDelete = !loading && !deleting && !loadFailed
        Surface(Modifier.fillMaxSize(), color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
            ProfileListPage(stringResource(R.string.topic_history_title), requestClose, actions = {
                if (visits.isNotEmpty()) {
                    TextButton(onClick = { confirmDelete(null) }, enabled = canDelete) {
                        Text(stringResource(R.string.topic_history_clear),
                            color = if (canDelete) AppColors.Danger else AppColors.TextSecondary)
                    }
                }
            }, itemSpacing = 6.dp) {
                items(visits, key = { it.id }) { visit ->
                    ProfileGroup {
                        ProfileTopicHistoryRow(visit, onOpen = { topicId = visit.id },
                            onRemove = if (canDelete) ({ confirmDelete(visit.id) }) else null)
                    }
                }
                if (loading || loadFailed || visits.isEmpty()) {
                    item("profile-topic-history-status") {
                        CommunityStatus(busy = loading,
                            error = if (loadFailed) stringResource(R.string.topic_history_load_failed) else null,
                            empty = stringResource(R.string.topic_history_empty), onNext = { attempt++ })
                    }
                }
            }
        }
    }
    if (deleteOpen) {
        val id = deleteId
        val title = if (id == null) R.string.topic_history_clear_title else R.string.topic_history_remove_title
        val message = if (id == null) R.string.topic_history_clear_message else R.string.topic_history_remove_message
        val action = if (id == null) R.string.topic_history_clear else R.string.topic_history_remove
        OriginAlertDialog(
            onDismissRequest = ::dismissDelete, dismissEnabled = !deleting, containerColor = AppColors.SurfaceOpaque,
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(if (deleteFailed) R.string.topic_history_delete_failed else message),
                color = if (deleteFailed) AppColors.Danger else AppColors.TextPrimary) },
            dismissButton = {
                TextButton(onClick = ::dismiss, enabled = !deleting && !isClosing) {
                    Text(stringResource(R.string.topic_history_cancel))
                }
            },
            confirmButton = {
                TextButton(enabled = !deleting && !isClosing, onClick = {
                    deleting = true
                    deleteFailed = false
                    scope.launch {
                        communityResult { withContext(Dispatchers.IO) { if (id == null) store.clear() else store.remove(id) } }
                            .onSuccess { visits = it; closeWith(::dismissDelete) }
                            .onFailure {
                                Log.w("TopicHistory", "本机话题浏览记录删除失败（${it.javaClass.simpleName}）")
                                deleteFailed = true
                            }
                        deleting = false
                    }
                }) { Text(stringResource(action), color = AppColors.Danger) }
            },
        )
    }
    topicId?.let { id -> key(id) {
        LaboratoryCommunityScreen(state, viewModel, onClose = { topicId = null }, onOpenMaterial = onOpenMaterial,
            profileContent = ProfileCommunityContent.Detail, initialTopicId = id)
    } }
}

@Composable
private fun ProfileTopicHistoryRow(visit: TopicVisit, onOpen: () -> Unit, onRemove: (() -> Unit)?) {
    val origin = rememberLaunchSource(visit.id, 16.dp, AppColors.SurfaceOpaque)
    val time = remember(visit.viewedAt) {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(visit.viewedAt))
        relativeIsoTime(iso, compactDate = true)
    }
    ProfileHistoryRowContent(
        Modifier.launchOrigin(origin).combinedClickable(onClick = { origin.launch(onOpen) }, onLongClick = onRemove,
            onLongClickLabel = stringResource(R.string.topic_history_remove_title)),
        visit.name, time, visit.icon,
    )
}
