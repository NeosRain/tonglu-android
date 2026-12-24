package cn.tonglu.app.ui.community

import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.data.school.CommunityScope
import cn.tonglu.app.data.school.defaultCommunityScope
import cn.tonglu.app.ui.school.CommunityScopeTabs
import cn.tonglu.app.ui.school.LocalSchoolNavigation

import android.net.Uri
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import cn.tonglu.app.R
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.dialogWindow
import cn.tonglu.app.ui.glass.blurredScrim
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.POST_BODY_MAX
import cn.tonglu.app.data.community.*
import cn.tonglu.app.ui.*
import cn.tonglu.app.ui.media.DraftImageFiles
import cn.tonglu.app.ui.media.PickedImage
import cn.tonglu.app.ui.media.SelectedImage
import cn.tonglu.app.ui.media.SelectedImagePreview
import cn.tonglu.app.ui.media.rememberImagePickerLauncher
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

internal fun newCommunityDraft(target: CommunityComposeTarget, kind: CommunityPostKind) = CommunityDraft(
    kind = kind,
    board = target.board,
    topics = listOfNotNull(
        target.topic ?: target.topicName?.let { TopicDto(id = "", name = it, description = null, postCount = null) },
    ),
)

private enum class ComposerPanel { Emoji, Formatting, Formula }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommunityComposer(
    viewModel: AppViewModel, sessionId: String, initial: CommunityDraft, legacy: Boolean,
    existing: Boolean,
    onDismiss: () -> Unit, onSaveDraft: (CommunityDraft) -> Boolean, onDeleteDraft: (String) -> Unit, onPublished: () -> Unit,
) {
    var fields by remember { mutableStateOf(initial) }
    var value by remember { mutableStateOf(TextFieldValue(initial.body, TextRange(initial.body.length))) }
    val schools = LocalSchoolNavigation.current
    val schoolId = schools?.assignment?.school?.id
    val postRestriction = schools?.postRestriction
    val range = fields.scope?.takeIf { schoolId != null || it == CommunityScope.PROVINCE } ?: defaultCommunityScope(schoolId)
    val current = fields.copy(body = value.text, scope = range)
    val state = current.composerState(legacy)
    val draft = if (current.kind == CommunityPostKind.Dynamic) current.copy(layout = state.layout) else current
    var pickingBoard by remember { mutableStateOf(false) }
    var pickingTopic by remember { mutableStateOf(false) }
    var pickingPack by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var showBoardRules by remember(draft.board?.id) { mutableStateOf(false) }
    var moreTools by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<ComposerPanel?>(null) }
    var preview by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var keepClosing by remember { mutableStateOf(false) }
    var published by remember { mutableStateOf(false) }
    var preparingPhotos by remember { mutableStateOf(false) }
    var previewImageId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var uploadProgress by remember { mutableStateOf<String?>(null) }
    val uploadedByUri = remember { mutableMapOf<String, String>() }
    val scope = rememberCoroutineScope()
    val appContext = LocalContext.current.applicationContext
    val imageFiles = remember { DraftImageFiles(appContext, initial.id) }
    var retainedUris by remember { mutableStateOf(initial.publishPhotos.map(DraftImage::uri).toSet()) }
    DisposableEffect(imageFiles) { onDispose { imageFiles.prune(retainedUris) } }
    val latestSaveDraft by rememberUpdatedState(onSaveDraft)
    val latestDeleteDraft by rememberUpdatedState(onDeleteDraft)
    val autoSave = remember {
        ComposerDraftAutoSave(initial.takeIf { existing }, { latestSaveDraft(it) }, { latestDeleteDraft(it) })
    }
    fun draftToSave() = if (draft.kind == CommunityPostKind.Article) {
        draft.copy(photos = draft.inlinePhotos.distinctBy(DraftImage::id))
    } else draft
    fun retain(saved: CommunityDraft) { retainedUris = saved.publishPhotos.map(DraftImage::uri).toSet() }
    fun discard() {
        autoSave.onDiscard()
        retain(initial)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val saved = draftToSave()
        if (autoSave.onStop(saved)) retain(saved)
    }
    val article = draft.kind == CommunityPostKind.Article
    val images = draft.publishPhotos
    val enabled = !submitting && !preparingPhotos && !keepClosing && !published
    val selectedBoard = draft.board?.takeUnless { legacy }
    val boardDetails = selectedBoard?.let { board ->
        key(board.id) {
            rememberCommunityResource(stringResource(R.string.community_board_rules_load_failed)) {
                viewModel.apiOrNull().communityBoard(board.id)
            }
        }
    }
    val boardRules = (boardDetails?.value ?: selectedBoard)?.rules?.takeIf(String::isNotBlank)
    val bodySize = draft.publishBody(images.associate { it.id to uploadedByUri[it.uri].orEmpty() }).length
    val inputLimitMessage = when {
        images.size > COMPOSER_PHOTO_LIMIT -> "一篇帖子最多添加 9 张图片"
        bodySize > POST_BODY_MAX -> "内容太长了（最多 $POST_BODY_MAX 字），删减一点再发吧"
        else -> null
    }
    val canPublish = enabled && postRestriction == null && (draft.title.isNotBlank() || !article) &&
        state.canPublish && inputLimitMessage == null

    fun publish() {
        submitting = true
        error = null
        scope.launch {
            val links = mutableMapOf<String, String>()
            val uploads = images.distinctBy(DraftImage::id)
            for ((index, image) in uploads.withIndex()) {
                uploadProgress = "上传图片 ${index + 1} / ${uploads.size}"
                communityResult {
                    uploadedByUri[image.uri] ?: viewModel.uploadCommunityImage(appContext, sessionId, Uri.parse(image.uri)).let { photo ->
                        check(photo.status == "READY") { "图片尚未确认，请重试" }
                        requireHttpsUrl(photo.publicUrl)
                        photo.publicUrl.also { uploadedByUri[image.uri] = it }
                    }
                }.onSuccess { links[image.id] = it }.onFailure {
                    error = communityErrorMessage(it, "第 ${index + 1} 张图没传上去，再点一次发布试试")
                    submitting = false
                    return@launch
                }
            }
            val body = draft.publishBody(links)
            if (body.length > POST_BODY_MAX) {
                error = "内容太长了（最多 $POST_BODY_MAX 字），删减一点再发吧"
                submitting = false
                return@launch
            }
            uploadProgress = "正在提交并审核，请稍候"
            val topics = if (legacy) null else communityResult {
                resolveComposerTopics(viewModel, sessionId, draft.topics)
            }.getOrElse {
                error = communityErrorMessage(it, "新话题没建成功，再点一次试试")
                submitting = false
                return@launch
            }
            if (viewModel.state.value.session?.sessionId != sessionId) {
                submitting = false
                error = "账号状态变了，先点左上角存好草稿，重新登录后再发"
                return@launch
            }
            val pack = draft.linkedPack?.let { meta -> meta.packageId?.let { id -> meta.version?.let { id to it } } }
            viewModel.community.createPost(
                state.category, body, draft.title.trim().ifBlank { null }, pack,
                boardId = state.boardId,
                topics = topics, onCommunityError = { error = it },
                scope = range.name.takeIf { schools?.assignmentReady == true },
                schoolId = schools?.school?.id,
            ) { ok ->
                submitting = false
                if (ok) {
                    published = true
                    autoSave.onPublished()
                    onPublished()
                }
                else if (error == null) error = "发布失败，请重试"
            }
        }
    }

    val motion = rememberOverlayMotionImpl(
        onClose = { OverlayDismissGuard.arm(); onDismiss() },
        beforeClose = {
            val action = composerExitAction(draft.hasContent, submitting, preparingPhotos, published, keepClosing)
            if (action == ComposerExitAction.Confirm) confirmExit = true
            // 内容删空后直接离开：之前切后台自动存过的那份也要一起清掉。
            if (action == ComposerExitAction.Close && !published && !keepClosing) discard()
            action == ComposerExitAction.Close
        },
        predictive = OverlayMotion.enabledState, selfDrag = true, container = false, takePending = false,
    )
    LaunchedEffect(published, keepClosing) { if (published || keepClosing) motion.requestClose() }
    val dialogBack = remember { mutableStateOf<() -> Unit>({ motion.requestClose() }) }

    Dialog(
        onDismissRequest = { dialogBack.value() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val keyboard = LocalSoftwareKeyboardController.current
        val focus = LocalFocusManager.current
        val bodyFocus = remember { FocusRequester() }
        fun hideInput() {
            keyboard?.hide()
            focus.clearFocus()
        }
        fun requestBack() {
            if (!enabled) return
            // 直接问窗口：重组里的键盘高度会慢一拍，收放动画中按返回会判错。
            val imeVisible = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            when (composerBackStep(imeVisible, panel != null)) {
                ComposerBackStep.HideKeyboard -> keyboard?.hide()
                ComposerBackStep.ClosePanel -> panel = null
                ComposerBackStep.RequestClose -> motion.requestClose()
            }
        }
        SideEffect {
            dialogBack.value = ::requestBack
            (view.parent as? DialogWindowProvider)?.window?.apply {
                setWindowAnimations(0)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
        }

        suspend fun pickedImage(image: PickedImage): DraftImage? {
            return try {
                val saved = imageFiles.keepPicked(image)
                DraftImage(UUID.randomUUID().toString(), saved.toString(), image.source.toString().takeIf { saved != image.source })
            } catch (failure: IOException) {
                Log.w("CommunityDraft", "无法保存选中图片（${failure.javaClass.simpleName}）")
                error = failure.message ?: "有张图没存进草稿，换一张或重选试试"
                null
            } catch (failure: SecurityException) {
                Log.w("CommunityDraft", "选图读取权限失效（${failure.javaClass.simpleName}）")
                error = "有图片无法读取，请重新选择"
                null
            }
        }
        suspend fun preparePhotos(action: suspend () -> Unit) {
            preparingPhotos = true
            try {
                action()
            } finally {
                preparingPhotos = false
            }
        }
        val photoPicker = rememberImagePickerLauncher(
            returnToEditor = true,
            maxImages = (COMPOSER_PHOTO_LIMIT - images.size).coerceAtLeast(0),
            excludedImages = images.map { Uri.parse(it.pickerUri ?: it.uri) }.toSet(),
            onOverflow = { error = "一篇帖子最多添加 9 张图片" },
        ) { uris ->
            preparePhotos {
                val picked = uris.mapNotNull { pickedImage(it) }
                if (picked.isNotEmpty()) {
                    if (article) {
                        fields = fields.copy(photos = draft.inlinePhotos.distinctBy(DraftImage::id) + picked)
                        value = value.appendText(picked.joinToString("\n\n", prefix = "\n\n", postfix = "\n\n") { it.token })
                    } else fields = fields.copy(photos = fields.photos + picked)
                }
            }
        }
        val coverPicker = rememberImagePickerLauncher(maxImages = 1, returnToEditor = true) { uris ->
            preparePhotos { pickedImage(uris.single())?.let { fields = fields.copy(cover = it) } }
        }
        fun openPhotos() {
            hideInput()
            if (images.size < COMPOSER_PHOTO_LIMIT) {
                error = null
                photoPicker()
            }
            else error = "一篇帖子最多添加 9 张图片"
        }
        fun openCover() {
            hideInput()
            if (draft.cover != null || images.size < COMPOSER_PHOTO_LIMIT) {
                error = null
                coverPicker()
            }
            else error = "一篇帖子最多添加 9 张图片"
        }
        fun removeImage(image: DraftImage) {
            fields = fields.removeImage(image.id)
            if (article && image != draft.cover) {
                val text = value.text.replace(image.token, "")
                value = TextFieldValue(text, TextRange(value.selection.end.coerceAtMost(text.length)))
            }
        }
        fun previewImage(image: DraftImage) {
            hideInput()
            previewImageId = image.id
        }
        fun openTopic() {
            if (legacy) {
                value = value.appendText("#")
                bodyFocus.requestFocus()
                keyboard?.show()
            } else {
                hideInput()
                if (draft.topics.size < MAX_POST_TOPICS) pickingTopic = true
                else error = "一篇帖子最多关联 3 个话题"
            }
        }
        fun attachPanel(target: ComposerPanel) {
            hideInput()
            panel = target.takeUnless { panel == it }
        }

        val canvas = AppColors.CanvasOpaque
        val buttonPadding = ButtonDefaults.TextButtonContentPadding
        val alignedButtonPadding = PaddingValues(
            top = buttonPadding.calculateTopPadding(),
            end = buttonPadding.calculateEndPadding(LocalLayoutDirection.current),
            bottom = buttonPadding.calculateBottomPadding(),
        )
        Surface(
            modifier = Modifier.fillMaxSize()
                .blurredScrim(.12f, view.dialogWindow()) { motion.shadeOpacity(includeReduced = true) }
                .overlayMotion(motion, fade = false, onBack = ::requestBack, backEnabled = enabled,
                    gestureWithoutPreview = true, containerColor = canvas, dimBehind = false),
            color = canvas, contentColor = AppColors.TextPrimary,
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxSize().imePadding().navigationBarsPadding()) {
                    CommunityComposerHeader(draft, enabled, canPublish,
                        onClose = { if (enabled) { hideInput(); motion.requestClose() } },
                        school = schools?.assignment?.school?.name,
                        onPublish = { hideInput(); panel = null; publish() },
                    )
                    HorizontalDivider(color = AppColors.Divider)
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val destination = if (legacy) PostCategories.firstOrNull { it.second == draft.category }?.first.orEmpty()
                            else draft.board?.name ?: "校园墙（默认）"
                        FlowRow(Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button) {
                                hideInput()
                                pickingBoard = true
                            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("发至", style = MaterialTheme.typography.labelMedium, color = AppColors.TextSecondary)
                                Text(destination, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (legacy) "换分类 ▾" else "换圈子 ▾", color = AppColors.AccentInk,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            CommunityScopeTabs(range, schoolId != null, { fields = fields.copy(scope = it) }, enabled = enabled)
                        }
                        postRestriction?.let { Text(it, color = AppColors.TextSecondary) }
                        if (!legacy && draft.topics.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                draft.topics.forEach { topic ->
                                    TextButton(enabled = enabled, onClick = { fields = fields.copy(topics = draft.topics - topic) }) {
                                        Text("#${topic.name}  ×")
                                    }
                                }
                            }
                        }
                        if (article) {
                            ArticleCover(draft.cover, enabled && !preview, ::openCover, ::removeImage, ::previewImage,
                                showPreview = draft.inlinePhotos.isEmpty())
                        }
                        if (boardRules != null) TextButton(
                            onClick = { hideInput(); showBoardRules = true }, enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.community_board_rules_summary, boardRules.lineSequence().first()),
                                Modifier.fillMaxWidth(), color = AppColors.AccentInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (boardDetails != null && boardDetails.error != null) {
                            CommunityStatus(error = boardDetails.error) { boardDetails.attempt++ }
                        }
                        ComposerGroup {
                            if (article || legacy) {
                                ComposerField(draft.title, { if (it.length <= 100) fields = fields.copy(title = it) },
                                    if (article) "标题（必填）" else "标题（可选）", enabled && !preview)
                            }
                            if (preview) {
                                if (article) ArticleBodyPreview(draft) else MarkdownBody(value.text)
                            } else {
                                val textStyle = MaterialTheme.typography.bodyLarge.copy(color = AppColors.TextPrimary)
                                BasicTextField(
                                    value, { value = if (article) editAroundDraftImages(value, it) else it },
                                    Modifier.fillMaxWidth().heightIn(min = 180.dp).focusRequester(bodyFocus),
                                    enabled = enabled, textStyle = textStyle,
                                    cursorBrush = SolidColor(AppColors.Accent),
                                    visualTransformation = if (article) DraftImageTransformation else VisualTransformation.None,
                                    decorationBox = { inner ->
                                        Box {
                                            if (value.text.isEmpty()) Text(if (article) "正文" else "分享你此刻的想法…",
                                                style = textStyle, color = AppColors.TextSecondary)
                                            inner()
                                        }
                                    },
                                )
                                if (article) InlinePhotoThumbnails(draft.inlinePhotos, enabled, ::removeImage, ::previewImage)
                            }
                            HorizontalDivider(color = AppColors.Divider)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                                    if (!preview) {
                                        ComposerAction("# 加话题", enabled, ::openTopic)
                                        ComposerAction("@ 同学", enabled) {
                                            panel = null
                                            value = value.appendText("@")
                                            bodyFocus.requestFocus()
                                            keyboard?.show()
                                        }
                                        ComposerAction("附学习资料", enabled) { hideInput(); pickingPack = true }
                                        if (article) ComposerAction("插入图片", enabled, ::openPhotos)
                                    } else ComposerAction("继续编辑", enabled) { preview = false }
                                }
                                val count = value.text.length
                                Text(when {
                                    article -> "$bodySize/$POST_BODY_MAX"
                                    count > 1000 -> "$count/$POST_BODY_MAX"
                                    else -> "$count/1000"
                                }, style = MaterialTheme.typography.labelSmall, color = AppColors.TextSecondary)
                                if (!preview) Box {
                                    IconButton(enabled = enabled, onClick = { moreTools = true }) {
                                        Icon(Icons.Outlined.MoreHoriz, "更多编辑工具")
                                    }
                                    DropdownMenu(expanded = moreTools, onDismissRequest = { moreTools = false }) {
                                        DropdownMenuItem(text = { Text("表情") }, onClick = {
                                            moreTools = false
                                            attachPanel(ComposerPanel.Emoji)
                                        })
                                        DropdownMenuItem(text = { Text("正文格式") }, onClick = {
                                            moreTools = false
                                            attachPanel(ComposerPanel.Formatting)
                                        })
                                        DropdownMenuItem(text = { Text("预览") }, onClick = {
                                            moreTools = false
                                            hideInput()
                                            panel = null
                                            preview = true
                                        })
                                    }
                                }
                            }
                        }
                        if (!article) ComposerGroup {
                            DynamicPostImages(draft, enabled && !preview, ::openPhotos, ::removeImage, ::previewImage) { from, to ->
                                fields = fields.copy(photos = movePostPhoto(fields.photos, from, to))
                            }
                        }
                        ComposerGroup {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button) {
                                hideInput()
                                pickingPack = true
                            }, verticalAlignment = Alignment.CenterVertically) {
                                Text("关联课程或资料包（可选）", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(if (draft.linkedPack == null) "选资料包 ›" else "更换 ›",
                                    style = MaterialTheme.typography.labelMedium, color = AppColors.AccentInk)
                            }
                            draft.linkedPack?.let {
                                PostPackCard(pack = it)
                                TextButton(enabled = enabled, onClick = { fields = fields.copy(linkedPack = null) }) { Text("移除") }
                            }
                            HorizontalDivider(color = AppColors.Divider)
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("展示院系年级小标", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text("暂不支持", color = AppColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text("公开 · 社区帖子对所有人可见", style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                        CommunityRulesLink(contentPadding = alignedButtonPadding) { hideInput(); showRules = true }
                    }
                    if (submitting) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(uploadProgress ?: "正在准备发布…", color = AppColors.TextSecondary, modifier = Modifier.padding(12.dp))
                    }
                    if (preparingPhotos) Text("正在读取所选图片…", color = AppColors.TextSecondary, modifier = Modifier.padding(12.dp))
                    (error ?: inputLimitMessage)?.let {
                        Text(it, color = AppColors.Danger, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    }
                    if (enabled) {
                        when (panel) {
                            ComposerPanel.Emoji -> EmojiPanel({ rememberEmoji(it); value = value.appendText(it) }) { panel = null }
                            ComposerPanel.Formula -> FormulaPanel({ tex, block -> value = value.appendFormula(tex, block) }) { panel = null }
                            ComposerPanel.Formatting -> EditorToolbar(AppColors.Accent,
                                onWrap = { pre, suf, hint -> value = value.appendWrap(pre, suf, hint) },
                                onLinePrefix = { value = value.appendLinePrefix(it) },
                                onCodeBlock = { value = value.appendBlock("```\n", "\n```", "code") },
                                onLink = { value = value.appendWrap("[", "](https://)", "链接文字") },
                                onEmoji = { attachPanel(ComposerPanel.Emoji) },
                                onFormula = { attachPanel(ComposerPanel.Formula) },
                                onImage = { value = value.appendWrap("![", "](https://)", "图片说明") },
                            )
                            null -> Unit
                        }
                    }
                }
            }
        }
        if (showBoardRules && boardRules != null) BoardRulesSheet(boardRules) { showBoardRules = false }
        previewImageId?.let { id ->
            val coverSlots = if (article && draft.cover != null) 1 else 0
            SelectedImagePreview(
                images.distinctBy(DraftImage::id).map { SelectedImage(it.id, Uri.parse(it.uri)) }, id, imageFiles,
                onClose = { previewImageId = null },
                onRemove = { removed -> removeImage(images.first { it.id == removed }) },
                onMove = { from, to ->
                    if (article) value = value.copy(text = draft.moveInlinePhoto(from - coverSlots, to - coverSlots))
                    else fields = fields.copy(photos = movePostPhoto(fields.photos, from, to))
                },
                reorderStartIndex = coverSlots,
            ) { edited, uri ->
                fields = fields.replaceImage(edited, uri.toString())
            }
        }
        if (confirmExit) {
            OriginAlertDialog(
                onDismissRequest = { confirmExit = false }, title = { Text("保存草稿？") },
                confirmButton = {
                    TextButton(onClick = {
                        val saved = draftToSave()
                        if (onSaveDraft(saved)) {
                            autoSave.onSaved()
                            retain(saved)
                            closeWith { confirmExit = false; keepClosing = true }
                        }
                    }) { Text("保存草稿") }
                },
                dismissButton = {
                    TextButton(onClick = { discard(); closeWith { confirmExit = false; keepClosing = true } }) { Text("不保存") }
                },
            )
        }
        if (pickingBoard) {
            if (legacy) OriginAlertDialog(
                onDismissRequest = { pickingBoard = false }, title = { Text("发布到") },
                text = {
                    Column {
                        PostCategories.forEach { (label, category) ->
                            TextButton(onClick = { closeWith { fields = fields.copy(category = category); pickingBoard = false } }) {
                                Text(label)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
            ) else BoardPicker(viewModel, onDismiss = { pickingBoard = false }) {
                fields = fields.copy(board = it, category = it?.defaultCategory ?: WALL_CATEGORY)
                error = null
                pickingBoard = false
            }
        }
        if (pickingTopic) TopicPicker(viewModel, sessionId, draft.topics, onDismiss = { pickingTopic = false }) { topic ->
            val topics = draft.topics.toMutableList()
            val index = topics.indexOfFirst { normalizeTopicName(it.name) == normalizeTopicName(topic.name) }
            if (index >= 0) topics[index] = topic
            else if (topics.size < MAX_POST_TOPICS) topics += topic
            fields = fields.copy(topics = topics)
            pickingTopic = false
        }
        if (pickingPack) PostPackPickerScreen(api = viewModel.apiOrNull(),
            onPick = { OverlayDismissGuard.arm(); fields = fields.copy(linkedPack = it); pickingPack = false },
            onClose = { OverlayDismissGuard.arm(); pickingPack = false },
        )
        if (showRules) OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); showRules = false }, dialog = true) { close ->
            CommunityRulesPage(viewModel, sessionId, close, hostedInDialog = true)
        }
    }
}

private suspend fun resolveComposerTopics(viewModel: AppViewModel, sessionId: String, topics: List<TopicDto>): List<String> {
    val knownByName = topics.filter { it.id.isNotBlank() }.associateBy { normalizeTopicName(it.name) }
    return topics.map { topic ->
        if (topic.id.isNotBlank()) topic.id
        else knownByName[normalizeTopicName(topic.name)]?.id ?: viewModel.communityAuthorized(sessionId) {
            createCommunityTopic(it, CreateTopicRequest(topic.name.trim()))
        }.id
    }.distinct()
}

@Composable
private fun CommunityComposerHeader(
    draft: CommunityDraft, enabled: Boolean, publishEnabled: Boolean, onClose: () -> Unit,
    school: String?, onPublish: () -> Unit,
) {
    GlassTopBar(Modifier.padding(end = 12.dp)) {
        BackButton(onClick = onClose, enabled = enabled, contentDescription = "返回")
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (draft.kind == CommunityPostKind.Article) "发布图文" else "发动态",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            school?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = AppColors.TextSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Button(onClick = onPublish, enabled = publishEnabled,
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
            Text("发布", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ComposerGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque, RoundedCornerShape(16.dp)).padding(12.dp),
        content = content)
}

@Composable
private fun ComposerAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(end = 5.dp), contentAlignment = Alignment.Center) {
        Text(label, Modifier.background(AppColors.ChipIdle, RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium, color = AppColors.AccentInk)
    }
}

@Composable
private fun ComposerField(value: String, onValueChange: (String) -> Unit, placeholder: String, enabled: Boolean) {
    val style = MaterialTheme.typography.titleLarge.copy(color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
    BasicTextField(value, onValueChange, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled,
        singleLine = true, textStyle = style, cursorBrush = SolidColor(AppColors.Accent),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = style, color = AppColors.TextSecondary)
                inner()
            }
        })
}

@Composable
private fun BoardPicker(viewModel: AppViewModel, onDismiss: () -> Unit, onPick: (BoardDto?) -> Unit) {
    val boards = rememberCommunityList(DIRECTORY_PAGE_SIZE, BoardDto::id, "圈子列表加载失败") { cursor, _ ->
        viewModel.apiOrNull().communityBoards(cursor)
    }
    OriginAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceOpaque,
        title = { Text("选择圈子") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                item { TextButton(onClick = { closeWith { onPick(null) } }) { Text("校园墙（默认）") } }
                items(boards.items.filter { it.status == "ACTIVE" && it.clubId == null && it.type != "CLUB" }, key = BoardDto::id) {
                    TextButton(onClick = { closeWith { onPick(it) } }) { Text(it.name) }
                }
                item { CommunityListStatus(boards, "暂无可发帖的圈子") }
            }
        },
        confirmButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
    )
}

@Composable
private fun TopicPicker(
    viewModel: AppViewModel, sessionId: String, selected: List<TopicDto>, onDismiss: () -> Unit, onPick: (TopicDto) -> Unit,
) {
    val topics = rememberCommunityList(DIRECTORY_PAGE_SIZE, TopicDto::id, "话题列表加载失败") { cursor, _ ->
        viewModel.apiOrNull().communityTopics(cursor)
    }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    OriginAlertDialog(
        onDismissRequest = { onDismiss() }, dismissEnabled = !busy,
        containerColor = AppColors.SurfaceOpaque,
        title = { Text("选择或创建话题") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                item { CommunityField(name, { name = it }, "话题名称（最多 40 字）", 40, !busy) }
                error?.let { item { Text(it, color = AppColors.Danger) } }
                items(topics.items.filter { it.name.contains(name.trim(), true) }, key = TopicDto::id) { topic ->
                    TextButton(enabled = !busy && selected.none { it.id == topic.id }, onClick = { closeWith { onPick(topic) } }) {
                        Text("#" + topic.name)
                    }
                }
                item { CommunityListStatus(topics, "还没有现成话题，在上方输入名称就能新建") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                error = null
                scope.launch {
                    communityResult {
                        viewModel.communityAuthorized(sessionId) { createCommunityTopic(it, CreateTopicRequest(name.trim())) }
                    }.onSuccess { closeWith { onPick(it) } }.onFailure { error = communityErrorMessage(it, "新话题没建成功，再点一次试试") }
                    busy = false
                }
            }) { Text(if (busy) "创建中…" else "新建话题") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = this::dismiss) { Text("取消") } },
    )
}
