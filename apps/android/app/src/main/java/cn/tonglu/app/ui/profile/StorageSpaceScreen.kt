package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.components.SettingsGroup
import cn.tonglu.app.ui.components.SettingsNote
import cn.tonglu.app.ui.components.SettingsRow
import android.content.Context
import android.text.format.Formatter
import android.util.Log
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
internal fun StorageSpaceScreen(onClose: () -> Unit, onOpenNotes: () -> Unit) {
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

    ProfileCategoryPage("存储空间", onClose) {
        val current = snapshot
        if (current == null) {
            item { SettingsNote("正在统计…") }
            return@ProfileCategoryPage
        }
        item {
            val usage = current.usage
            SettingsGroup("已用空间", footer = "按可读取的文件估算".takeIf { usage?.estimated == true }) {
                SettingsRow("App 数据", value = usage?.let { formatSize(it.dataBytes) } ?: "读取失败")
                SettingsRow("缓存", value = usage?.let { formatSize(it.cacheBytes) } ?: "读取失败")
            }
        }
        if (busy || notice != null) item {
            SettingsNote(if (busy) "正在处理…" else notice.orEmpty(),
                color = if (!busy && failed) AppColors.Danger else AppColors.TextSecondary)
        }
        item {
            StorageSection("朗读语音", current.voices, "没有下载过") { model ->
                SettingsRow(model.name, formatSize(model.bytes), action = "删除", danger = true, enabled = !busy) {
                    pending = StorageAction(model.name, "再用这个声音时，需要重新下载。") {
                        TtsModelStore.removeStoredModel(context, model.id)
                    }
                }
            }
        }
        item {
            val bytes = current.courseAsrBytes
            SettingsGroup("语音识别") {
                if (bytes == null || bytes == 0L) SettingsRow(if (bytes == null) "读取失败" else "没有下载过", enabled = false)
                else SettingsRow("语音识别模型", formatSize(bytes), action = "删除", danger = true, enabled = !busy) {
                    pending = StorageAction("语音识别模型", "再用语音加课时，需要重新下载。") {
                        CourseAsrStore.remove(context)
                    }
                }
            }
        }
        item {
            StorageSection("翻译", current.translations, "没有下载过") { language ->
                val name = Locale.forLanguageTag(language).getDisplayLanguage(Locale.SIMPLIFIED_CHINESE)
                SettingsRow(name, "已下载", action = "删除", danger = true, enabled = !busy) {
                    pending = StorageAction(name, "再翻译这种语言时，需要重新下载。已有的译文会保留。") {
                        CetLocalTranslator.removeDownloadedModel(language)
                    }
                }
            }
        }
        item {
            StorageSection("英语词书", current.books, "没有下载过") { book ->
                SettingsRow(book.name, formatSize(book.bytes), action = "删除", danger = true, enabled = !busy) {
                    pending = StorageAction(book.name, "只删除本机的词书文件，学习记录会保留。需要时可以重新下载。") {
                        EnglishBookStore.removeStoredBook(context, book.id)
                    }
                }
            }
        }
        item {
            SettingsGroup("其他") {
                SettingsRow("课堂笔记附件", current.noteBytes?.let(::formatSize) ?: "读取失败", enabled = !busy) {
                    OverlayDismissGuard.arm()
                    onOpenNotes()
                }
                val bytes = current.imageEditBytes
                SettingsRow("图片编辑缓存", bytes?.let(::formatSize) ?: "读取失败", action = "清理",
                    enabled = !busy && bytes != null && bytes > 0L) {
                    pending = StorageAction("图片编辑缓存", "已保存的图片和草稿会保留。", "清理") {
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
    SettingsGroup(title) {
        if (rows.isNullOrEmpty()) SettingsRow(if (rows == null) "读取失败" else empty, enabled = false)
        else rows.forEach { row(it) }
    }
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
