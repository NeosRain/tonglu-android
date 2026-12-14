package cn.tonglu.app.ui.profile

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import cn.tonglu.app.R
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.PublicProfileDto
import cn.tonglu.app.data.UpdatePublicProfileRequest
import cn.tonglu.app.data.avatarAddress
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AvatarCropDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.UserAvatar
import cn.tonglu.app.ui.community.CommunityField
import cn.tonglu.app.ui.community.CommunityPageHeader
import cn.tonglu.app.ui.glass.GlassModalBottomSheet
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException

private enum class ProfileEditField(val title: String) {
    Name("昵称"), Bio("个性签名"), Tags("标签"), Privacy("隐私设置"),
}

private enum class ProfilePhoto(val title: String) {
    Avatar("头像"), Cover("背景"),
}

private data class ProfileCrop(val uri: Uri, val target: ProfilePhoto)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditPublicProfileScreen(
    profile: PublicProfileDto, cover: ImageBitmap?, coverError: String?, sessionId: String, viewModel: AppViewModel,
    back: () -> Unit, onOpenMyLevel: () -> Unit, onSaving: (Boolean) -> Unit,
    onProfileChanged: (PublicProfileDto) -> Unit,
) {
    val privacy = requireNotNull(profile.privacy)
    var field by remember { mutableStateOf<ProfileEditField?>(null) }
    var photoMenu by remember { mutableStateOf<ProfilePhoto?>(null) }
    var crop by remember { mutableStateOf<ProfileCrop?>(null) }
    var photoDraft by remember { mutableStateOf<ProfileCrop?>(null) }
    var cameraSource by remember { mutableStateOf<Uri?>(null) }
    var viewingAvatar by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var removeCoverFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    DeleteCropOnDispose(photoDraft?.uri)
    DeleteCropOnDispose(cameraSource)

    fun setBusy(value: Boolean) {
        busy = value
        onSaving(value)
    }
    fun savePhoto(draft: ProfileCrop) {
        mediaError = null
        removeCoverFailed = false
        setBusy(true)
        scope.launch {
            communityResult {
                when (draft.target) {
                    ProfilePhoto.Avatar -> {
                        val avatar = viewModel.uploadPublicProfileAvatar(sessionId, draft.uri)
                        profile.copy(avatarUrl = avatar.avatarUrl, avatarColor = null)
                    }
                    ProfilePhoto.Cover -> {
                        val file = File(requireNotNull(draft.uri.path))
                        val part = MultipartBody.Part.createFormData("cover", "cover.jpg",
                            file.asRequestBody("image/jpeg".toMediaType()))
                        val updated = viewModel.communityAuthorized(sessionId) { uploadProfileCover(it, part) }
                        profile.copy(coverUrl = updated.coverUrl)
                    }
                }
            }.onSuccess {
                onProfileChanged(it)
                photoDraft = null
            }.onFailure {
                mediaError = "更换${draft.target.title}失败，${profileSaveErrorMessage(it)}"
            }
            setBusy(false)
        }
    }
    fun removeCover() {
        photoDraft = null
        mediaError = null
        removeCoverFailed = false
        setBusy(true)
        scope.launch {
            communityResult {
                viewModel.communityAuthorized(sessionId) { removeProfileCover(it) }
            }.onSuccess {
                onProfileChanged(profile.copy(coverUrl = null))
            }.onFailure {
                removeCoverFailed = true
                mediaError = "移除背景失败，${profileSaveErrorMessage(it)}"
            }
            setBusy(false)
        }
    }
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) crop = ProfileCrop(uri, ProfilePhoto.Avatar)
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) crop = ProfileCrop(uri, ProfilePhoto.Cover)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            setBusy(true)
            scope.launch {
                communityResult {
                    withContext(Dispatchers.IO) {
                        val file = File.createTempFile("profile-camera-", ".jpg", context.cacheDir)
                        try {
                            file.outputStream().use {
                                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) throw IOException("无法读取拍摄的照片")
                            }
                        } catch (error: IOException) {
                            deleteProfileTemp(file)
                            throw error
                        }
                        Uri.fromFile(file)
                    }
                }.onSuccess {
                    cameraSource = it
                    crop = ProfileCrop(it, ProfilePhoto.Avatar)
                }.onFailure { mediaError = profileSaveErrorMessage(it) }
                setBusy(false)
            }
        }
    }
    fun launchCamera() {
        try {
            camera.launch(null)
        } catch (_: ActivityNotFoundException) {
            mediaError = "设备上没有可用的相机"
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else mediaError = "需要相机权限才能拍照"
    }
    fun closeCrop() {
        OverlayDismissGuard.arm()
        crop = null
        cameraSource = null
    }

    Column(Modifier.fillMaxSize().background(AppColors.CanvasOpaque).safeDrawingPadding()) {
        CommunityPageHeader("编辑资料", onBack = { if (!busy) back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.padding(bottom = 40.dp)) {
                    ProfileCover(profile, cover, localCover = photoDraft?.takeIf { it.target == ProfilePhoto.Cover }?.uri)
                    if (profile.canSetCover == true || profile.coverUrl != null) {
                        FilledTonalButton(
                            onClick = { photoMenu = ProfilePhoto.Cover }, enabled = !busy,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary,
                            ),
                        ) { Text(if (profile.canSetCover == true) "换背景" else "管理背景") }
                    }
                }
                Box(Modifier.align(Alignment.BottomStart).padding(start = 16.dp)
                    .size(80.dp).clip(CircleShape).background(AppColors.CanvasOpaque)
                    .clickable(enabled = !busy, role = Role.Button, onClickLabel = "头像选项") { photoMenu = ProfilePhoto.Avatar }
                    .padding(4.dp)) {
                    val avatarDraft = photoDraft?.takeIf { it.target == ProfilePhoto.Avatar }?.uri
                    if (avatarDraft != null) {
                        AsyncImage(avatarDraft, "头像预览", Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        UserAvatar(profile.displayName, profile.avatarUrl, Modifier.fillMaxSize())
                    }
                    Surface(Modifier.align(Alignment.BottomEnd).size(24.dp), shape = CircleShape,
                        color = AppColors.SurfaceOpaque, contentColor = AppColors.AccentInk) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Edit, null, Modifier.size(14.dp)) }
                    }
                }
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (busy && field == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = AppColors.Accent)
                (mediaError ?: coverError)?.let { message ->
                    Column {
                        Text(message, color = AppColors.Danger, style = MaterialTheme.typography.bodySmall)
                        val draft = photoDraft
                        if (draft != null) Row {
                            TextButton(enabled = !busy, onClick = { savePhoto(draft) }) { Text("重试") }
                            TextButton(enabled = !busy, onClick = { photoDraft = null; mediaError = null }) { Text("取消更换") }
                        } else if (removeCoverFailed) {
                            TextButton(enabled = !busy, onClick = ::removeCover) { Text("重试移除") }
                        }
                    }
                }
                if (profile.canSetCover != true) {
                    Column {
                        Text("换背景需要达到信任等级 TL1。", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !busy, onClick = onOpenMyLevel) { Text("查看我的等级") }
                    }
                }
                ProfileGroup {
                    EditProfileRow(ProfileEditField.Name, profile.displayName, Icons.Rounded.Person, ProfileTint.Name.color, !busy) { field = it }
                    EditProfileRow(ProfileEditField.Bio, profile.bio.orEmpty(), Icons.Rounded.Badge, ProfileTint.Bio.color, !busy) { field = it }
                    EditProfileRow(ProfileEditField.Tags, profile.profileTags.joinToString(" · "), Icons.Rounded.Label, ProfileTint.Tags.color, !busy) { field = it }
                }
                ProfileGroup {
                    EditProfileRow(ProfileEditField.Privacy, visibilityLabel(privacy.profileVisibility), Icons.Rounded.Lock,
                        ProfileTint.Privacy.color, !busy) { field = it }
                }
            }
        }
    }

    field?.let { editing ->
        ProfileFieldSheet(editing, profile, busy, dismiss = { field = null }) { patch, onError ->
            setBusy(true)
            scope.launch {
                communityResult { viewModel.updatePublicProfile(sessionId, patch) }.onSuccess {
                    onProfileChanged(it)
                    field = null
                }.onFailure { onError(profileSaveErrorMessage(it)) }
                setBusy(false)
            }
        }
    }
    photoMenu?.let { target ->
        ProfileSheet(onDismiss = { photoMenu = null }) {
            Text(target.title, style = MaterialTheme.typography.titleLarge)
            if (target == ProfilePhoto.Avatar) {
                PhotoAction("拍照") {
                    photoMenu = null
                    mediaError = null
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        launchCamera()
                    } else cameraPermission.launch(Manifest.permission.CAMERA)
                }
                PhotoAction("从相册选择") { photoMenu = null; pickAvatar.launch("image/*") }
                if (profile.avatarUrl != null) PhotoAction("查看大图") { photoMenu = null; viewingAvatar = true }
            } else {
                if (profile.canSetCover == true) PhotoAction("从相册选择") { photoMenu = null; pickCover.launch("image/*") }
                if (profile.coverUrl != null) PhotoAction("移除背景", AppColors.Danger) { photoMenu = null; removeCover() }
            }
        }
    }
    if (viewingAvatar) {
        Dialog(onDismissRequest = { viewingAvatar = false }) {
            AsyncImage(avatarAddress(profile.avatarUrl), "头像大图", Modifier.fillMaxWidth().aspectRatio(1f),
                contentScale = ContentScale.Fit)
        }
    }
    crop?.let { photo -> key(photo) {
        AvatarCropDialog(photo.uri, onClose = ::closeCrop, onConfirm = { selected ->
            closeCrop()
            val draft = ProfileCrop(selected, photo.target)
            photoDraft = draft
            savePhoto(draft)
        }, cover = photo.target == ProfilePhoto.Cover, uniqueFile = true)
    } }
}

@Composable
private fun EditProfileRow(
    field: ProfileEditField, value: String, icon: ImageVector, color: Color, enabled: Boolean,
    onOpen: (ProfileEditField) -> Unit,
) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onOpen(field) }
        .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ProfileIcon(icon, color)
        Text(field.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value.ifBlank { "未填写" }, Modifier.weight(1f, fill = false),
            color = AppColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = AppColors.TextSecondary)
    }
}

@Composable
private fun ProfileFieldSheet(
    field: ProfileEditField, profile: PublicProfileDto, busy: Boolean, dismiss: () -> Unit,
    save: (UpdatePublicProfileRequest, (String) -> Unit) -> Unit,
) {
    val privacy = requireNotNull(profile.privacy)
    var name by remember { mutableStateOf(profile.displayName) }
    var bio by remember { mutableStateOf(profile.bio.orEmpty()) }
    val tags = remember { mutableStateListOf(*List(3) { profile.profileTags.getOrNull(it).orEmpty() }.toTypedArray()) }
    var settings by remember { mutableStateOf(privacy) }
    var error by remember { mutableStateOf<String?>(null) }
    val validated = try {
        Result.success(when (field) {
            ProfileEditField.Name -> profileNamePatch(name)
            ProfileEditField.Bio -> profileBioPatch(bio)
            ProfileEditField.Tags -> profileTagsPatch(tags)
            ProfileEditField.Privacy -> profilePrivacyPatch(privacy, settings)
        })
    } catch (invalid: IllegalArgumentException) {
        Result.failure(invalid)
    }
    val patch = validated.getOrNull()
    val unchanged = patch != null && when (field) {
        ProfileEditField.Name -> patch.displayName == profile.displayName
        ProfileEditField.Bio -> patch.bio == profile.bio.orEmpty()
        ProfileEditField.Tags -> patch.profileTags == profile.profileTags
        ProfileEditField.Privacy -> settings == privacy
    }
    ProfileSheet(onDismiss = dismiss, busy = busy) {
        Text(field.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        when (field) {
            ProfileEditField.Name -> CommunityField(name, { name = it; error = null },
                "2–24 字（${name.trim().length}/24）", Int.MAX_VALUE, !busy)
            ProfileEditField.Bio -> CommunityField(bio, { bio = it; error = null },
                "最多 60 字，最多换行一次", Int.MAX_VALUE, !busy, lines = 2)
            ProfileEditField.Tags -> {
                Text("最多 3 个标签，每个最多 8 字", color = AppColors.TextSecondary)
                tags.indices.forEach { index ->
                    CommunityField(tags[index], { tags[index] = it; error = null }, "标签 ${index + 1}", Int.MAX_VALUE, !busy)
                }
            }
            ProfileEditField.Privacy -> {
                Text("主页可见范围", color = AppColors.TextSecondary)
                listOf("PUBLIC", "AUTHENTICATED", "PRIVATE").forEach { value ->
                    val selected = settings.profileVisibility == value
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled = !busy,
                        role = Role.RadioButton) { settings = settings.copy(profileVisibility = value); error = null },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected, onClick = null, enabled = !busy, modifier = Modifier.padding(horizontal = 12.dp))
                        Text(visibilityLabel(value))
                    }
                }
                HorizontalDivider(color = AppColors.Divider)
                ProfilePrivacySwitch("显示成长等级", settings.showLevel, !busy) { settings = settings.copy(showLevel = it); error = null }
                ProfilePrivacySwitch("显示获赞数", settings.showLikes, !busy) { settings = settings.copy(showLikes = it); error = null }
                ProfilePrivacySwitch("显示关注和粉丝列表", settings.showFollows, !busy) { settings = settings.copy(showFollows = it); error = null }
                ProfilePrivacySwitch(stringResource(R.string.community_profile_show_joined_boards), settings.showBoards, !busy) {
                    settings = settings.copy(showBoards = it)
                    error = null
                }
            }
        }
        (error ?: validated.exceptionOrNull()?.message)?.let { Text(it, color = AppColors.Danger) }
        TextButton(
            onClick = { patch?.let { save(it) { message -> error = message } } },
            enabled = !busy && patch != null && !unchanged,
            modifier = Modifier.align(Alignment.End),
        ) { Text(if (busy) "正在保存…" else "保存") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSheet(onDismiss: () -> Unit, busy: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    GlassModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { !busy || it != SheetValue.Hidden }),
        containerColor = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun PhotoAction(label: String, color: Color = AppColors.TextPrimary, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart) {
        Text(label, color = color)
    }
}

@Composable
private fun ProfilePrivacySwitch(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun DeleteCropOnDispose(uri: Uri?) {
    DisposableEffect(uri) {
        onDispose { uri?.path?.let { deleteProfileTemp(File(it)) } }
    }
}

private fun deleteProfileTemp(file: File) {
    if (file.exists() && !file.delete()) Log.w("EditPublicProfile", "临时图片清理失败")
}

private fun visibilityLabel(value: String) = when (value) {
    "PRIVATE" -> "仅自己"
    "AUTHENTICATED" -> "仅登录用户"
    else -> "所有人"
}
