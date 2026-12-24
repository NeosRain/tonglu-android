package cn.tonglu.app.ui

import cn.tonglu.app.ui.glass.GlassTopBar
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.tonglu.app.BuildConfig
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.notes.ClassNoteExport
import cn.tonglu.app.data.notes.ClassNoteExportData
import cn.tonglu.app.data.notes.ClassNoteExportFormat
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.glass.GlassActionPanel
import cn.tonglu.app.ui.glass.GlassBottomActionPanel
import cn.tonglu.app.ui.glass.GlassPanelStyle
import cn.tonglu.app.ui.glass.GlassTokens
import cn.tonglu.app.ui.glass.glassTopEdgeFade
import cn.tonglu.app.ui.media.rememberImagePickerLauncher
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ClassNotePanelType { NoteActions, AudioActions, RenameAudio, Export, License, ExportResult, Purge }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClassNotesDialog(course: CourseDto, relatedCourses: List<CourseDto> = listOf(course), onDismiss: () -> Unit) {
    val context = LocalContext.current
    val relatedIds = relatedCourses.map { it.id }.sorted()
    val store = remember(classNoteCourseKey(course), relatedIds) { ClassNoteStore(context, course, relatedCourses) }
    var error by remember(store) { mutableStateOf<String?>(null) }
    val loaded = remember(store) {
        runCatching { store.cleanExpired(System.currentTimeMillis()) }
            .onFailure { error = "读取笔记失败：${it.localizedMessage}" }.getOrNull()
    }
    var collection by remember(store) { mutableStateOf(loaded ?: ClassNoteCollection()) }
    val notes = collection.notes
    val legacyDraft = remember(store) {
        runCatching { store.readDraft() }.onFailure { error = "读取草稿失败：${it.localizedMessage}" }.getOrDefault("")
    }
    val resumed = remember(store) {
        runCatching { store.takeResumeId() }.onFailure { error = "恢复编辑位置失败：${it.localizedMessage}" }.getOrNull()
    }
    val initialNote = remember(store) {
        notes.firstOrNull { it.id == resumed } ?: notes.firstOrNull { legacyDraft.isNotBlank() && it.text.trim() == legacyDraft.trim() }
    }
    var editingNoteId by rememberSaveable(store) { mutableStateOf(initialNote?.id) }
    var editorOpen by rememberSaveable(store) { mutableStateOf(initialNote != null || legacyDraft.isNotBlank()) }
    var editing by remember(store) {
        val note = notes.firstOrNull { it.id == editingNoteId }
        val draft = legacyDraft.takeUnless { it.trim() == note?.text?.trim() }.orEmpty()
        mutableStateOf(ClassNoteEditing(note, draft))
    }
    var activeTextId by remember(editing) { mutableStateOf(editing.blocks.filterIsInstance<ClassNoteBlock.Text>().firstOrNull()?.id) }
    var selectedImage by remember(editing) { mutableStateOf<String?>(null) }
    var lastInsertedBlock by remember(editing) { mutableStateOf<String?>(null) }
    var writing by remember(store) { mutableStateOf(true) }
    var savedNotice by remember(store) { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var mediaFilter by remember { mutableIntStateOf(0) }
    var trashOpen by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf<ClassNotePanelType?>(null) }
    var audioActionId by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf("") }
    var purgeId by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var enlargedPhoto by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var exportNotice by remember { mutableStateOf<String?>(null) }
    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingExportWarnings by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val scope = rememberCoroutineScope()
    val recorder = remember(store) { NoteRecorder(context, store.recordingRecoveryFile()) }
    val audioPlayer = remember(store) { NoteAudioController() }
    val visibleNotes = notes.filter { note ->
        (query.isBlank() || note.title.contains(query.trim(), ignoreCase = true) || note.text.contains(query.trim(), ignoreCase = true)) &&
            when (mediaFilter) {
                1 -> note.images.isNotEmpty()
                2 -> note.recordings.isNotEmpty()
                3 -> note.text.isNotBlank() || note.title.isNotBlank()
                else -> true
            }
    }.sortedByDescending { it.time }

    fun update(label: String, transform: (ClassNoteCollection) -> ClassNoteCollection): Boolean {
        if (loaded == null) return false
        return runCatching { collection = store.update(transform); error = null }
            .onFailure { error = "$label：${it.localizedMessage}" }.isSuccess
    }

    fun saveDraft(): Boolean {
        if (!editorOpen) return true
        val blocks = editing.snapshot()
        val title = editing.titleSession.title
        val existing = collection.notes.firstOrNull { it.id == editingNoteId }
        if (existing == null && title.isBlank() && blocks.none {
                it !is ClassNoteBlock.Text || it.document.text.isNotBlank() || it.document.html != null
            }) return true
        val id = editingNoteId ?: UUID.randomUUID().toString()
        val note = ClassNote(id, existing?.time ?: System.currentTimeMillis(), title, blocks)
        if (note != existing && !update("保存笔记失败") { it.save(note) }) return false
        editingNoteId = id
        return runCatching { store.clearDraft(legacyDraft) }
            .onFailure { error = "清理草稿失败：${it.localizedMessage}" }.isSuccess
    }

    fun syncEditor() {
        collection.notes.firstOrNull { it.id == editingNoteId }?.let { note ->
            editing.updateBlocks(note.blocks)
            if (note.blocks.none { it.id == activeTextId }) {
                activeTextId = note.blocks.filterIsInstance<ClassNoteBlock.Text>().firstOrNull()?.id
            }
            if (note.blocks.none { it.id == selectedImage }) selectedImage = null
        }
    }

    fun restore(entryId: String) {
        if (!saveDraft()) return
        if (update("恢复失败") { it.restore(entryId) }) syncEditor()
    }

    fun notifyDeleted(entryId: String) {
        snackbar.currentSnackbarData?.dismiss()
        scope.launch {
            if (snackbar.showSnackbar("已移到回收站", actionLabel = "撤销") == SnackbarResult.ActionPerformed) restore(entryId)
        }
    }

    fun deleteBlock(blockId: String) {
        if (importing || !saveDraft()) return
        val noteId = editingNoteId ?: return
        if (update("删除块失败") { it.deleteBlock(noteId, blockId, System.currentTimeMillis()) }) {
            val deleted = collection.trash.first()
            val deletedAudio = deleted.block as? ClassNoteBlock.Audio
            if (deletedAudio != null && store.mediaFile(deletedAudio.file).absolutePath == audioPlayer.selectedPath) audioPlayer.release()
            syncEditor()
            notifyDeleted(deleted.id)
        }
    }

    fun refreshTrash() {
        if (loaded == null) return
        runCatching { collection = store.cleanExpired(System.currentTimeMillis()) }
            .onFailure { error = "清理回收站失败：${it.localizedMessage}" }
    }

    fun mediaTarget(): String {
        check(saveDraft()) { error ?: "请先保存当前笔记" }
        if (!editorOpen) return UUID.randomUUID().toString()
        return editingNoteId ?: UUID.randomUUID().toString().also { editingNoteId = it }
    }

    fun saveMedia(file: File, image: Boolean, target: String, after: String? = null, replacement: String? = null): Boolean {
        if (editorOpen && target == editingNoteId && !saveDraft()) return false
        val newId = UUID.randomUUID().toString()
        val changed = update("附件保存失败") { current ->
            val note = current.notes.firstOrNull { it.id == target }
                ?: ClassNote(target, System.currentTimeMillis(), "", emptyList())
            if (note.blocks.any { it.mediaName == file.name }) return@update current
            val blocks = note.blocks.toMutableList()
            if (replacement != null) {
                val index = blocks.indexOfFirst { it.id == replacement && it is ClassNoteBlock.Image }
                check(index >= 0) { "找不到要替换的图片" }
                val removed = current.deleteBlock(target, replacement, System.currentTimeMillis())
                blocks[index] = ClassNoteBlock.Image(newId, file.name)
                removed.save(note.copy(blocks = blocks))
            } else {
                val active = blocks.indexOfFirst { it.id == after }
                val index = if (active >= 0) active + 1 else blocks.size
                blocks.add(index, if (image) ClassNoteBlock.Image(newId, file.name) else ClassNoteBlock.Audio(newId, file.name))
                current.save(note.copy(blocks = blocks))
            }
        }
        if (changed && target == editingNoteId) {
            syncEditor()
            if (editing.blocks.any { it.id == newId }) lastInsertedBlock = newId
            if (replacement != null) selectedImage = newId
        }
        return changed
    }

    fun deleteTemp(file: File) {
        if (file.exists() && !file.delete()) android.util.Log.w("ClassNotes", "未保存的附件无法清理")
    }

    var pickerTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerAfter by rememberSaveable { mutableStateOf<String?>(null) }
    var replaceImageId by rememberSaveable { mutableStateOf<String?>(null) }
    fun insertionAnchor() = lastInsertedBlock ?: selectedImage ?: activeTextId

    suspend fun importAttachment(uri: Uri?, image: Boolean) {
        val target = pickerTarget
        val after = pickerAfter
        val replacement = replaceImageId.takeIf { image }
        pickerTarget = null; pickerAfter = null; replaceImageId = null
        if (uri == null || target == null || importing) return
        importing = true
        val file = store.media(if (image) "image" else "audio")
        var saved = false
        try {
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openInputStream(uri)) { "无法读取所选文件" }.use { input ->
                    file.outputStream().use { input.copyTo(it) }
                }
                if (image) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "所选文件不是可读取的图片" }
                } else {
                    val metadata = MediaMetadataRetriever()
                    try {
                        metadata.setDataSource(file.path)
                        require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") { "所选文件没有音轨" }
                    } finally { metadata.release() }
                }
            }
            saved = saveMedia(file, image, target, after, replacement)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { error = "导入失败：${failure.localizedMessage}" }
        finally {
            if (!saved) deleteTemp(file)
            importing = false
        }
    }

    val imagePicker = rememberImagePickerLauncher(maxImages = 1, systemOnly = true) { images ->
        importAttachment(images.single().uri, true)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        scope.launch { importAttachment(uri, false) }
    }
    fun openPicker(image: Boolean, replacement: String? = null) {
        runCatching {
            pickerTarget = mediaTarget(); pickerAfter = insertionAnchor(); replaceImageId = replacement
            if (image) imagePicker()
            else audioPicker.launch(arrayOf("audio/*"))
        }.onFailure { error = "无法打开文件选择：${it.localizedMessage}" }
    }

    var pendingPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraAfter by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val file = pendingPhoto?.let(store::mediaFile)
        val target = cameraTarget
        pendingPhoto = null; cameraTarget = null
        if (file != null && !(captured && file.length() > 0 && target != null && saveMedia(file, true, target, cameraAfter))) deleteTemp(file)
        cameraAfter = null
    }
    fun openCamera() {
        runCatching {
            cameraTarget = mediaTarget(); cameraAfter = insertionAnchor()
            val file = store.media("jpg")
            pendingPhoto = file.name
            camera.launch(FileProvider.getUriForFile(context, context.packageName + BuildConfig.SHARED_FILE_PROVIDER_SUFFIX, file))
        }.onFailure {
            pendingPhoto?.let { deleteTemp(store.mediaFile(it)) }; pendingPhoto = null; cameraTarget = null
            error = "无法打开相机：${it.localizedMessage}"
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else error = "需要相机权限才能拍照"
    }
    fun takePhoto() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    fun stopRecording(): Boolean = recorder.finish { file, id, after -> saveMedia(file, false, id, after) }
    fun startRecording() {
        runCatching {
            val target = mediaTarget()
            audioPlayer.pause()
            recorder.start(store.media("m4a"), target, insertionAnchor()) { stopRecording() }
        }.onFailure { error = "录音失败：${it.localizedMessage}" }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else error = "需要麦克风权限才能录音"
    }
    fun toggleRecording() {
        if (recorder.active || recorder.pending) stopRecording()
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    var requestTitleFocus by remember { mutableStateOf(false) }
    var textFocusRequest by remember { mutableStateOf<Pair<String, Int>?>(null) }
    fun focusText(id: String) {
        activeTextId = id; selectedImage = null; lastInsertedBlock = null; writing = true
        textFocusRequest = id to ((textFocusRequest?.second ?: 0) + 1)
    }

    fun beginNote(note: ClassNote?) {
        if (!stopRecording() || !saveDraft()) return
        runCatching { ClassNoteEditing(note) }.onSuccess { session ->
            editing = session; editingNoteId = note?.id; writing = true; savedNotice = false
            requestTitleFocus = note == null; textFocusRequest = null; editorOpen = true
        }.onFailure { error = "无法打开笔记格式：${it.localizedMessage}" }
    }

    LaunchedEffect(editing, editorOpen) {
        if (editorOpen) snapshotFlow { editing.snapshot() to editing.titleSession.title }.drop(1).collectLatest {
            savedNotice = false
            delay(700)
            saveDraft()
        }
    }
    LaunchedEffect(recorder.active, recorder.paused) {
        while (recorder.active && !recorder.paused) { recorder.tick(); delay(200) }
    }
    LaunchedEffect(audioPlayer.playing) {
        while (audioPlayer.playing) { audioPlayer.tick(); delay(200) }
    }
    LaunchedEffect(collection.trash) {
        val earliest = collection.trash.minOfOrNull { it.deletedAt } ?: return@LaunchedEffect
        delay((earliest + classNoteTrashRetention - System.currentTimeMillis()).coerceAtLeast(1L))
        refreshTrash()
    }
    val memoryHandler = rememberUpdatedState<(Boolean) -> Boolean> { kill ->
        if (!kill) true else {
            val recordingSaved = stopRecording()
            audioPlayer.release()
            val textSaved = saveDraft()
            val checkpointSaved = runCatching { store.checkpoint(editingNoteId.takeIf { editorOpen }) }
                .onFailure { error = "保存编辑位置失败：${it.localizedMessage}" }.isSuccess
            recordingSaved && textSaved && checkpointSaved && !importing && loaded != null
        }
    }
    DisposableEffect(store) {
        val registration = cn.tonglu.app.data.memory.FairMemory.register { memoryHandler.value(it) }
        onDispose { memoryHandler.value(true); audioPlayer.release(); registration.close() }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val saveOnStop = rememberUpdatedState {
        if (recorder.shouldSaveOnStop()) stopRecording()
        saveDraft()
        audioPlayer.pause()
    }
    DisposableEffect(lifecycle, recorder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> saveOnStop.value()
                Lifecycle.Event.ON_START -> recorder.tick()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val outerBackEnabled = !editorOpen && !trashOpen && panel == null && !recorder.active && !recorder.pending && !importing
    val outerMotion = rememberOverlayMotion(onClose = { OverlayDismissGuard.arm(); onDismiss() },
        predictive = OverlayMotion.enabledState, selfDrag = true, backEnabled = outerBackEnabled, container = true)
    fun requestBack() {
        when {
            enlargedPhoto != null -> enlargedPhoto = null
            panel != null -> panel = null
            trashOpen -> trashOpen = false
            importing -> Unit
            editorOpen -> if (stopRecording() && saveDraft()) {
                editorOpen = false; audioPlayer.release(); savedNotice = false
                editingNoteId = null
            }
            stopRecording() -> outerMotion.requestClose()
        }
    }

    var pendingAudioExport by rememberSaveable { mutableStateOf<String?>(null) }
    val exportAudio = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = result.data?.data.takeIf { result.resultCode == android.app.Activity.RESULT_OK }
        val name = pendingAudioExport
        pendingAudioExport = null
        if (id != null && name != null) scope.launch {
            exporting = true
            try {
                withContext(Dispatchers.IO) {
                    store.mediaFile(name).inputStream().use { input ->
                        checkNotNull(context.contentResolver.openOutputStream(id, "w")) { "无法写入所选位置" }
                            .use { output -> input.copyTo(output) }
                    }
                }
                android.widget.Toast.makeText(context, "录音已导出", android.widget.Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (cause: Exception) { error = "导出录音失败：${cause.localizedMessage}" }
            finally { exporting = false }
        }
    }


    val saveExport = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val path = pendingExportPath
        val uri = result.data?.data.takeIf { result.resultCode == android.app.Activity.RESULT_OK }
        if (path != null) {
            val cached = File(path)
            if (uri == null) {
                if (cached.exists() && !cached.delete()) android.util.Log.w("ClassNotes", "取消导出后缓存清理失败")
                pendingExportPath = null
            } else scope.launch {
                exporting = true
                try {
                    withContext(Dispatchers.IO) {
                        require(cached.canonicalFile.parentFile == File(context.cacheDir, "note-exports").canonicalFile) { "导出缓存路径无效" }
                        cached.inputStream().use { input ->
                            requireNotNull(context.contentResolver.openOutputStream(uri, "w")) { "无法写入所选位置" }.use { output -> input.copyTo(output) }
                        }
                    }
                    if (pendingExportWarnings.isEmpty()) android.widget.Toast.makeText(context, "笔记已导出", android.widget.Toast.LENGTH_SHORT).show()
                    else { exportNotice = "文件已导出。\n" + pendingExportWarnings.joinToString("\n"); panel = ClassNotePanelType.ExportResult }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (cause: Exception) { error = "导出未完成，请重试：${cause.localizedMessage}" }
                finally {
                    if (cached.exists() && !cached.delete()) android.util.Log.w("ClassNotes", "导出缓存清理失败")
                    pendingExportPath = null; exporting = false
                }
            }
        } else if (uri != null) error = "导出内容未能恢复，请重新导出。笔记正文仍保存在本机。"
    }
    fun prepareExport(format: ClassNoteExportFormat) {
        panel = null
        if (exporting || importing || !stopRecording() || !saveDraft()) return
        val note = collection.notes.firstOrNull { it.id == editingNoteId } ?: return
        val warnings = mutableListOf<String>()
        fun media(names: List<String>, label: String) = names.mapIndexedNotNull { index, name ->
            try { store.mediaFile(name) }
            catch (cause: Exception) {
                android.util.Log.w("ClassNotes", "导出附件路径无效", cause)
                warnings += "$label${index + 1}路径无效，未导出"; null
            }
        }
        val snapshot = ClassNoteExportData(note.id, course.name, note.text, note.time,
            media(note.images, "图片"), media(note.recordings, "录音"), warnings, note.html, note.markdown, note.title)
        exporting = true
        scope.launch {
            var file: File? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "note-exports").apply { check(exists() || mkdirs()) { "无法准备导出目录" } }
                    val target = File(dir, "${UUID.randomUUID()}.${format.extension}"); file = target
                    val result = target.outputStream().use { ClassNoteExport.write(snapshot, format, it) }
                    target to result
                }
                pendingExportPath = prepared.first.path; pendingExportWarnings = ArrayList(prepared.second)
                saveExport.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(format.mime).putExtra(Intent.EXTRA_TITLE, ClassNoteExport.filename(snapshot, format)))
                file = null
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (cause: Exception) { error = "无法导出笔记：${cause.localizedMessage}" }
            finally {
                file?.let { if (it.exists() && !it.delete()) android.util.Log.w("ClassNotes", "准备导出失败后缓存清理失败") }
                exporting = false
            }
        }
    }

    Dialog(onDismissRequest = { requestBack() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = LocalView.current
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val imeShowing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val backdrop = rememberLayerBackdrop()
        val titleFocus = remember { FocusRequester() }
        var headerHeight by remember { mutableIntStateOf(0) }
        var listHeaderHeight by remember { mutableIntStateOf(0) }
        var footerHeight by remember { mutableIntStateOf(0) }
        val headerInset = with(LocalDensity.current) { headerHeight.toDp() }
        val listHeaderInset = with(LocalDensity.current) { listHeaderHeight.toDp() }
        val footerInset = with(LocalDensity.current) { footerHeight.toDp() }
        fun hideKeyboard() { focusManager.clearFocus(); keyboard?.hide() }

        DisposableEffect(dialogView, AppTheme.darkState) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, dialogView) }
            val oldStatus = controller?.isAppearanceLightStatusBars
            val oldNavigation = controller?.isAppearanceLightNavigationBars
            controller?.isAppearanceLightStatusBars = !AppTheme.darkState
            controller?.isAppearanceLightNavigationBars = !AppTheme.darkState
            onDispose {
                if (oldStatus != null) controller.isAppearanceLightStatusBars = oldStatus
                if (oldNavigation != null) controller.isAppearanceLightNavigationBars = oldNavigation
            }
        }

        Surface(Modifier.fillMaxSize().overlayMotion(outerMotion, fade = false,
            onBack = if (outerBackEnabled && !imeShowing) null else {
                { if (imeShowing) hideKeyboard() else requestBack() }
            }, backEnabled = !importing, gestureWithoutPreview = true, containerColor = AppColors.CanvasOpaque),
            color = AppColors.CanvasOpaque, contentColor = AppColors.TextPrimary) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                val sidePadding = maxOf(16.dp, (maxWidth - 800.dp) / 2)
                val noteColumns = if (maxWidth >= 1100.dp) 4 else if (maxWidth >= 700.dp) 3 else 2
                val busy = importing || exporting
                Box(Modifier.fillMaxSize().glassTopEdgeFade(headerInset).layerBackdrop(backdrop)) {
                    ClassNoteGrid(
                        notes = visibleNotes, empty = notes.isEmpty(), columns = noteColumns,
                        insets = PaddingValues(start = 16.dp, end = 16.dp, top = listHeaderInset + 12.dp, bottom = footerInset + 12.dp),
                        hidden = editorOpen || trashOpen, enabled = loaded != null && !busy,
                        onNote = { beginNote(it) }, onNew = { beginNote(null) },
                        onClear = { query = ""; mediaFilter = 0 }, mediaFile = store::mediaFile,
                    )
                    AnimatedVisibility(editorOpen, enter = classNoteEnter, exit = classNoteExit) {
                        key(editing) { ClassNoteEditorPage(
                            editing = editing, saved = collection.notes.firstOrNull { it.id == editingNoteId },
                            modifier = Modifier.fillMaxSize().background(AppColors.CanvasOpaque),
                            contentPadding = PaddingValues(start = sidePadding, end = sidePadding,
                                top = headerInset + 16.dp, bottom = footerInset + 24.dp),
                            enabled = editorOpen && !busy && panel == null && enlargedPhoto == null,
                            writing = writing, selectedImage = selectedImage, activeText = activeTextId,
                            textFocusRequest = textFocusRequest, titleFocus = titleFocus, requestTitleFocus = requestTitleFocus,
                            onTextRequestHandled = { textFocusRequest = null },
                            onTitleFocused = { requestTitleFocus = false },
                            audioPlayer = audioPlayer, mediaFile = store::mediaFile,
                            onTextFocus = { id -> activeTextId = id; selectedImage = null; lastInsertedBlock = null },
                            onEditText = ::focusText, onEditTitle = { writing = true; requestTitleFocus = true; textFocusRequest = null },
                            onSelectImage = { id -> hideKeyboard(); lastInsertedBlock = null; selectedImage = if (selectedImage == id) null else id },
                            onViewImage = { name -> enlargedPhoto = name },
                            onReplaceImage = { id -> openPicker(true, id) },
                            onAudioActions = { id -> hideKeyboard(); audioActionId = id; panel = ClassNotePanelType.AudioActions },
                            onDelete = { hideKeyboard(); deleteBlock(it) }, onMove = { id, to -> editing.move(id, to) },
                            onSplit = { id -> focusText(editing.splitText(id)) },
                            onAddText = { focusText(editing.addText()) },
                        ) }
                    }
                    AnimatedVisibility(trashOpen, enter = classNoteEnter, exit = classNoteExit) {
                        ClassNoteTrashPage(collection.trash, Modifier.fillMaxSize().background(AppColors.CanvasOpaque),
                            PaddingValues(start = sidePadding, end = sidePadding, top = headerInset + 16.dp, bottom = 16.dp),
                            restore = ::restore, purge = { id -> purgeId = id; panel = ClassNotePanelType.Purge })
                    }
                }
                GlassActionPanel(backdrop, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .onSizeChanged { headerHeight = it.height; if (!editorOpen && !trashOpen) listHeaderHeight = it.height },
                    shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                    style = GlassPanelStyle.Default.copy(highlightAlpha = 0f, innerShadowAlpha = 0f)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        GlassTopBar {
                            BackButton(onClick = { if (imeShowing) hideKeyboard() else requestBack() })
                            Column(Modifier.weight(1f)) {
                                Text(when {
                                    trashOpen -> "回收站"
                                    editorOpen -> if (writing) "编辑笔记" else "课堂笔记"
                                    else -> "课堂笔记"
                                }, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!editorOpen && !trashOpen) Text(course.name, color = AppColors.TextSecondary, fontSize = 11.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (editorOpen && savedNotice) Text("已保存", color = AppColors.TextSecondary, fontSize = 11.sp)
                            }
                            if (editorOpen) {
                                if (writing) NoteToolButton(Icons.Outlined.Check, "完成并保存", enabled = !busy) {
                                    if (stopRecording() && saveDraft()) {
                                        hideKeyboard()
                                        if (collection.notes.none { it.id == editingNoteId }) requestBack()
                                        else { writing = false; savedNotice = true; textFocusRequest = null }
                                    }
                                }
                                else NoteToolButton(Icons.Outlined.Edit, "继续编辑") {
                                    val id = activeTextId ?: editing.addText()
                                    focusText(id)
                                }
                                NoteToolButton(Icons.Outlined.MoreVert, "更多笔记操作", enabled = !busy) {
                                    hideKeyboard(); panel = ClassNotePanelType.NoteActions
                                }
                            } else if (!trashOpen) NoteToolButton(Icons.Outlined.DeleteOutline, "回收站", enabled = loaded != null && !busy) {
                                hideKeyboard()
                                if (stopRecording()) { refreshTrash(); trashOpen = true }
                            }
                        }
                        if (!editorOpen && !trashOpen) {
                            GlassActionPanel(backdrop, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                                style = GlassPanelStyle.Default.copy(surfaceAlpha = GlassTokens.SearchSurfaceAlpha)) {
                                TextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                                    placeholder = { Text("搜索笔记") }, shape = RoundedCornerShape(20.dp),
                                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                        focusedTextColor = AppColors.TextPrimary, unfocusedTextColor = AppColors.TextPrimary,
                                        cursorColor = GlassTokens.AccentOnGlass, focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent))
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("全部", "图片", "录音", "文字").forEachIndexed { index, label ->
                                    FilterChip(selected = mediaFilter == index, onClick = { mediaFilter = index }, label = { Text(label) },
                                        shape = RoundedCornerShape(20.dp), border = null,
                                        colors = FilterChipDefaults.filterChipColors(containerColor = AppColors.ChipIdle,
                                            labelColor = AppColors.TextSecondary, selectedContainerColor = AppColors.Accent, selectedLabelColor = AppColors.OnAccent))
                                }
                            }
                        }
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        error?.let { Text(it, color = AppColors.Danger, fontSize = 13.sp) }
                    }
                }
                if (!trashOpen) {
                    val footerWidth = if (editorOpen) Modifier.widthIn(max = 620.dp).fillMaxWidth() else Modifier.widthIn(max = 340.dp)
                    GlassBottomActionPanel(backdrop,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).then(footerWidth)
                            .onSizeChanged { footerHeight = it.height },
                        shape = RoundedCornerShape(28.dp), style = GlassPanelStyle.Bottom) {
                        Column {
                            NoteRecordingPanel(recorder, finish = { stopRecording() })
                            if (editorOpen) {
                                val textId = activeTextId
                                NoteFormattingToolbar(
                                    textId?.takeIf { id -> editing.blocks.any { it.id == id } }?.let(editing::textEditor),
                                    Modifier.padding(horizontal = 8.dp),
                                    focusEditor = { if (textId != null) focusText(textId) },
                                    onImage = { openPicker(true) }, onCamera = ::takePhoto, onRecord = ::toggleRecording,
                                    onAudio = { openPicker(false) }, recording = recorder.active || recorder.pending,
                                    mediaEnabled = !busy && loaded != null,
                                )
                            } else Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                NoteToolButton(Icons.Outlined.Image, "图片", enabled = !busy && loaded != null) { openPicker(true) }
                                NoteToolButton(Icons.Outlined.CameraAlt, "拍照", enabled = !busy && loaded != null, onClick = ::takePhoto)
                                NoteToolButton(if (recorder.active || recorder.pending) Icons.Outlined.Stop else Icons.Outlined.Mic,
                                    if (recorder.active || recorder.pending) "结束并保存录音" else "开始录音",
                                    enabled = !busy && loaded != null, onClick = ::toggleRecording)
                                NoteToolButton(Icons.Outlined.AudioFile, "导入音频", enabled = !busy && loaded != null) { openPicker(false) }
                                TextButton(onClick = { beginNote(null) }, enabled = !busy && loaded != null) {
                                    Icon(Icons.Outlined.Add, "新建笔记"); Text("新建")
                                }
                            }
                        }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = if (trashOpen) 16.dp else footerInset + 16.dp))
                ClassNotePhotoPreview(enlargedPhoto, store::mediaFile) { enlargedPhoto = null }
                ClassNotePanel(panel, dismiss = { panel = null }) { current ->
                    val audio = editing.blocks.filterIsInstance<ClassNoteBlock.Audio>().firstOrNull { it.id == audioActionId }
                    when (current) {
                        ClassNotePanelType.NoteActions -> {
                            Text("笔记操作", style = MaterialTheme.typography.titleLarge)
                            TextButton(enabled = editingNoteId != null || editing.titleSession.title.isNotBlank() ||
                                editing.snapshot().any { it !is ClassNoteBlock.Text || it.document.text.isNotBlank() },
                                onClick = { panel = ClassNotePanelType.Export }) { Text("导出笔记") }
                            TextButton(onClick = { panel = ClassNotePanelType.License }) { Text("开源许可") }
                            TextButton(enabled = editingNoteId != null || editing.snapshot().any {
                                it !is ClassNoteBlock.Text || it.document.text.isNotBlank()
                            } || editing.titleSession.title.isNotBlank(), onClick = {
                                if (stopRecording() && saveDraft()) {
                                    val id = editingNoteId
                                    if (id != null && update("删除笔记失败") { it.deleteNote(id, System.currentTimeMillis()) }) {
                                        panel = null; editorOpen = false; editingNoteId = null; audioPlayer.release()
                                        notifyDeleted(collection.trash.first().id)
                                    }
                                }
                            }) { Text("移到回收站", color = AppColors.Danger) }
                        }
                        ClassNotePanelType.AudioActions -> if (audio != null) {
                            Text(audio.label.ifBlank { "录音操作" }, style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = { rename = audio.label; panel = ClassNotePanelType.RenameAudio }) { Text("重命名") }
                            TextButton(onClick = {
                                panel = null
                                runCatching {
                                    pendingAudioExport = audio.file
                                    val file = store.mediaFile(audio.file)
                                    val mime = if (file.extension == "m4a") "audio/mp4" else MediaMetadataRetriever().let { reader ->
                                        try { reader.setDataSource(file.path); reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "audio/*" }
                                        finally { reader.release() }
                                    }
                                    val ext = if (file.extension == "m4a") "m4a" else android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                                    val filename = audio.label.ifBlank { "课堂录音" } + ext?.let { ".$it" }.orEmpty()
                                    exportAudio.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                        .setType(mime).putExtra(Intent.EXTRA_TITLE, filename))
                                }.onFailure { pendingAudioExport = null; error = "无法导出录音：${it.localizedMessage}" }
                            }) { Text("导出") }
                            TextButton(onClick = { panel = null; deleteBlock(audio.id) }) { Text("移到回收站", color = AppColors.Danger) }
                            Text("播放速度", color = AppColors.TextSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(.5f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                    ElevatedFilterChip(selected = audioPlayer.speed == speed,
                                        onClick = { audioPlayer.changeSpeed(speed) },
                                        label = { Text("${speed.toString().removeSuffix(".0")}×") })
                                }
                            }
                        }
                        ClassNotePanelType.RenameAudio -> if (audio != null) {
                            Text("重命名录音", style = MaterialTheme.typography.titleLarge)
                            TextField(rename, { rename = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("录音名称") })
                            TextButton(enabled = rename.isNotBlank(), onClick = {
                                if (saveDraft()) {
                                    val id = requireNotNull(editingNoteId)
                                    if (update("重命名失败") { state ->
                                            val note = state.notes.first { it.id == id }
                                            state.save(note.copy(blocks = note.blocks.map { if (it.id == audio.id) audio.copy(label = rename.trim()) else it }))
                                        }) { syncEditor(); panel = null; hideKeyboard() }
                                }
                            }) { Text("保存名称") }
                        }
                        ClassNotePanelType.Export -> {
                            Text("导出笔记", style = MaterialTheme.typography.titleLarge)
                            Text("TXT 和 Markdown 保存文字；Word、PDF 包含图片；录音请选完整资料包。", color = AppColors.TextSecondary)
                            ClassNoteExportFormat.entries.forEach { format ->
                                Surface(onClick = { prepareExport(format) }, shape = RoundedCornerShape(14.dp),
                                    color = AppColors.ChipIdle, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(format.label, fontWeight = FontWeight.SemiBold)
                                        Text(format.detail, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
                                    }
                                }
                            }
                        }
                        ClassNotePanelType.License -> {
                            val license = remember { context.assets.open("licenses/compose-rich-editor.txt").bufferedReader().use { it.readText() } }
                            Text("开源许可", style = MaterialTheme.typography.titleLarge)
                            Text("Compose Rich Editor 1.1.0 · Mohamed Rejeb · Apache-2.0")
                            Text(license, fontSize = 11.sp)
                        }
                        ClassNotePanelType.ExportResult -> {
                            Text("导出结果", style = MaterialTheme.typography.titleLarge)
                            Text(exportNotice.orEmpty())
                        }
                        ClassNotePanelType.Purge -> {
                            Text("彻底删除？", style = MaterialTheme.typography.titleLarge)
                            Text("彻底删除后无法恢复。", color = AppColors.TextSecondary)
                            TextButton(onClick = {
                                val id = requireNotNull(purgeId)
                                if (update("彻底删除失败") { it.purge(id) }) { panel = null; refreshTrash() }
                            }) { Text("彻底删除", color = AppColors.Danger) }
                        }
                    }
                }
            }
        }
    }
}
