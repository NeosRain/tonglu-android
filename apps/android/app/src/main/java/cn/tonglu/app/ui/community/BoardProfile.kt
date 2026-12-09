package cn.tonglu.app.ui.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.GlassModalBottomSheet
import cn.tonglu.app.ui.media.rememberImagePickerLauncher
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardRulesSheet(rules: String, onDismiss: () -> Unit) {
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary,
    ) {
        Text(stringResource(R.string.community_board_rules), Modifier.padding(horizontal = 20.dp),
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(rules, fontSize = 15.sp, lineHeight = 23.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardProfileEditor(
    board: BoardDto, viewModel: AppViewModel, sessionId: String,
    onDismiss: () -> Unit, onSaved: (BoardProfileDto) -> Unit,
) {
    var description by rememberSaveable { mutableStateOf(board.description) }
    var rules by rememberSaveable { mutableStateOf(board.rules.orEmpty()) }
    var cover by rememberSaveable { mutableStateOf(board.coverUrl) }
    var uploading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val enabled = !saving && !uploading
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uploadError = stringResource(R.string.community_board_cover_failed)
    val saveError = stringResource(R.string.community_board_edit_failed)
    val picker = rememberImagePickerLauncher(maxImages = 1) { images ->
        uploading = true
        error = null
        try {
            communityResult {
                val photo = viewModel.uploadCommunityImage(context, sessionId, images.single().uri)
                check(photo.status == "READY")
                requireHttpsUrl(photo.publicUrl)
                photo.publicUrl
            }.onSuccess { cover = it }.onFailure { error = communityErrorMessage(it, uploadError) }
        } finally {
            uploading = false
        }
    }
    val request = UpdateBoardProfileRequest(
        description.trim().takeIf { it != board.description.trim() },
        cover.orEmpty().takeIf { it != board.coverUrl.orEmpty() },
        rules.trim().takeIf { it != board.rules.orEmpty() },
    )
    val changed = request.description != null || request.coverUrl != null || request.rules != null
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { enabled || it != SheetValue.Hidden })
    GlassModalBottomSheet(
        onDismissRequest = { if (enabled) onDismiss() },
        sheetState = sheet,
        containerColor = AppColors.SurfaceOpaque,
        contentColor = AppColors.TextPrimary,
    ) {
        Text(stringResource(R.string.community_board_edit), Modifier.padding(horizontal = 20.dp),
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoardCover(board.name, cover, Modifier.fillMaxWidth().height(108.dp).clip(RoundedCornerShape(14.dp)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = picker, enabled = enabled) {
                    Text(stringResource(if (uploading) R.string.community_board_cover_uploading else R.string.community_board_cover_pick))
                }
                if (cover != null) TextButton(onClick = { cover = null; error = null }, enabled = enabled) {
                    Text(stringResource(R.string.community_board_cover_clear))
                }
            }
            CommunityField(description, { description = it }, stringResource(R.string.community_board_description_label), 500, enabled, lines = 2)
            CommunityField(rules, { rules = it }, stringResource(R.string.community_board_rules_label), 2000, enabled, lines = 3)
            error?.let { Text(it, color = AppColors.Danger) }
        }
        Button(
            enabled = enabled && changed && request.description != "",
            onClick = {
                saving = true
                error = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) { updateCommunityBoardProfile(it, board.id, request) }
                    }.onSuccess(onSaved).onFailure { error = communityErrorMessage(it, saveError) }
                    saving = false
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
        ) { Text(stringResource(if (saving) R.string.community_board_saving else R.string.community_board_save)) }
    }
}
