package cn.tonglu.app.ui.profile

import android.content.Context
import android.text.format.Formatter
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.english.EnglishBookStore
import cn.tonglu.app.data.english.intensive.CetLocalTranslator
import cn.tonglu.app.data.speech.CourseAsrStore
import cn.tonglu.app.data.speech.TtsModelStore
import cn.tonglu.app.data.storage.AppStorageUsage
import cn.tonglu.app.data.storage.ImageEditCache
import cn.tonglu.app.data.storage.StoredDownload
import cn.tonglu.app.data.storage.appStorageUsage
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ClassNoteStore
import cn.tonglu.app.ui.ContainerOrigin
import cn.tonglu.app.ui.OriginAlertDialog
import cn.tonglu.app.ui.OverlayDismissGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class StorageSnapshot(
    val usage: AppStorageUsage?,
    val voices: List<StoredDownload>?,
    val courseAsrBytes: Long?,
    val translations: List<String>?,
    val books: List<StoredDownload>?,
    val noteBytes: Long?,
    val imageEditBytes: Long?,
) {
    val hasReadFailure get() = usage == null || voices == null || courseAsrBytes == null || translations == null ||
        books == null || noteBytes == null || imageEditBytes == null
}

private data class StorageAction(
    val name: String,
    val description: String,
    val verb: String = "删除",
    val execute: suspend () -> Unit,
)

@Composable
internal fun StorageSpaceScreen(origin: ContainerOrigin?, onClose: () -> Unit, onOpenNotes: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<StorageSnapshot?>(null) }
    var pending by remember { mutableStateOf<StorageAction?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun formatSize(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    LaunchedEffect(context) { snapshot = readStorage(context) }

    fun execute(action: StorageAction) {
        if (busy) return
        busy = true
        notice = null
        scope.launch {
            try {
                try {
                    withContext(Dispatchers.IO) { action.execute() }
                    failed = false
                    notice = "已${action.verb}：${action.name}"
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("StorageSpace", "${action.verb}失败：${action.name}", error)
                    failed = true
                    notice = "${action.name}${action.verb}未完成，请稍后重试"
                }
                snapshot = readStorage(context)
            } finally {
                busy = false
            }
        }
    }

    ProfileCategoryPage("存储空间", origin, onClose) {
        val current = snapshot
        if (current == null) {
            item { StorageDetail("正在统计存储空间…") }
            return@ProfileCategoryPage
        }
        item {
            ProfileCard {
                val usage = current.usage
                StorageRow("App 数据", usage?.let { formatSize(it.dataBytes) } ?: "暂时无法读取")
                StorageRow("缓存", usage?.let { formatSize(it.cacheBytes) } ?: "暂时无法读取")
                if (usage?.estimated == true) StorageDetail("按可读取的应用文件估算")
            }
        }
        if (busy || notice != null) item {
            Text(if (busy) "正在处理…" else notice.orEmpty(),
                color = if (!busy && failed) AppColors.Danger else AppColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium)
        }
        item {
            StorageSection("朗读语音模型", current.voices, "没有下载的朗读语音模型") { model ->
                StorageRow(model.name, formatSize(model.bytes), "删除", busy) {
                    pending = StorageAction(model.name, "使用这条离线声线时，需要在声音设置中重新下载模型。") {
                        TtsModelStore.removeStoredModel(context, model.id)
                    }
                }
            }
        }
        item {
            ProfileCard {
                val bytes = current.courseAsrBytes
                val detail = when (bytes) {
                    null -> "暂时无法读取"
                    0L -> "没有下载的语音识别模型"
                    else -> formatSize(bytes)
                }
                StorageRow("语音识别模型", detail, "删除".takeIf { bytes != null && bytes > 0 }, busy) {
                    pending = StorageAction("语音识别模型", "再次使用语音加课时需要重新下载模型。") {
                        CourseAsrStore.remove(context)
                    }
                }
            }
        }
        item {
            StorageSection("翻译模型", current.translations, "没有下载的翻译模型") { language ->
                val name = Locale.forLanguageTag(language).getDisplayLanguage(Locale.SIMPLIFIED_CHINESE)
                StorageRow(name, "已下载 · ML Kit", "删除", busy) {
                    pending = StorageAction(name, "本机翻译再次使用这一语言时需要重新下载模型。已有译文会保留。") {
                        CetLocalTranslator.removeDownloadedModel(language)
                    }
                }
            }
        }
        item {
            StorageSection("离线英语书", current.books, "没有下载的离线英语词书") { book ->
                StorageRow(book.name, formatSize(book.bytes), "删除", busy) {
                    pending = StorageAction(book.name,
                        "删除本机词书文件。学习记录会保留。再次使用时可重新下载，随包词书会从应用内恢复。") {
                        EnglishBookStore.removeStoredBook(context, book.id)
                    }
                }
            }
        }
        item {
            ProfileCard {
                StorageRow("课堂笔记附件", current.noteBytes?.let(::formatSize) ?: "暂时无法读取", "查看笔记", busy) {
                    OverlayDismissGuard.arm()
                    onOpenNotes()
                }
            }
        }
        item {
            ProfileCard {
                val bytes = current.imageEditBytes
                StorageRow("图片编辑临时文件", bytes?.let(::formatSize) ?: "暂时无法读取", "清理", busy || bytes == null || bytes == 0L) {
                    pending = StorageAction("图片编辑缓存", "将清理图片编辑临时文件。已保存的图片和草稿会保留。", "清理") {
                        ImageEditCache.clear(context.cacheDir)
                    }
                }
            }
        }
        if (current.hasReadFailure) item {
            TextButton(onClick = { scope.launch { snapshot = null; snapshot = readStorage(context) } }, enabled = !busy) {
                Text("重新统计")
            }
        }
    }

    pending?.let { action ->
        OriginAlertDialog(
            onDismissRequest = { OverlayDismissGuard.arm(); pending = null },
            title = { Text("${action.verb}${action.name}？") },
            text = { Text(action.description) },
            confirmButton = {
                TextButton(onClick = {
                    closeWith {
                        OverlayDismissGuard.arm()
                        pending = null
                        execute(action)
                    }
                }) { Text(action.verb, color = AppColors.Danger) }
            },
            dismissButton = { TextButton(onClick = this::dismiss) { Text("取消") } },
        )
    }
}

@Composable
private fun <T> StorageSection(title: String, rows: List<T>?, empty: String, row: @Composable (T) -> Unit) {
    ProfileCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        when {
            rows == null -> StorageDetail("暂时无法读取")
            rows.isEmpty() -> StorageDetail(empty)
            else -> rows.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = AppColors.Divider)
                row(item)
            }
        }
    }
}

@Composable
private fun StorageRow(title: String, detail: String, action: String? = null, disabled: Boolean = false,
    onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = AppColors.TextPrimary)
            StorageDetail(detail)
        }
        if (action != null) TextButton(onClick = onClick, enabled = !disabled) { Text(action) }
    }
}

@Composable
private fun StorageDetail(text: String) {
    Text(text, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
}

private suspend fun readStorage(context: Context): StorageSnapshot = withContext(Dispatchers.IO) {
    StorageSnapshot(
        usage = readPart("总览") { appStorageUsage(context) },
        voices = readPart("朗读语音模型") { TtsModelStore.storedModels(context) },
        courseAsrBytes = readPart("语音识别模型") { CourseAsrStore.storedSize(context) },
        translations = readPart("翻译模型") { CetLocalTranslator.downloadedLanguages() },
        books = readPart("离线英语书") { EnglishBookStore.storedBooks(context) },
        noteBytes = readPart("课堂笔记附件") { ClassNoteStore.attachmentBytes(context) },
        imageEditBytes = readPart("图片编辑缓存") { ImageEditCache.bytes(context.cacheDir) },
    )
}

private suspend fun <T> readPart(name: String, read: suspend () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Log.w("StorageSpace", "读取$name 失败", error)
    null
}
