package cn.tonglu.app.data.speech

import android.content.Context
import cn.tonglu.app.data.storage.deleteStorageFile
import cn.tonglu.app.data.storage.storageBytes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

internal object CourseAsrModel {
    const val id = "paraformer-zh-small-2024-03-09"
    const val url = "https://dl.useall.top/asr/$id.zip"
    const val bytes = 74_612_579L
    const val sha256 = "96c3fdbda78790bda7fcb893b6733aa4f30239ad945365fa57ded76ed5424202"
    const val weights = "model.int8.onnx"
    const val tokens = "tokens.txt"
    const val vad = "silero_vad.onnx"
    val files = setOf(weights, tokens, vad, "README.txt")
}

internal class CourseAsrInstallException(message: String) : IOException(message)

internal object CourseAsrStore {
    private val modelLock = Mutex()
    private val http = OkHttpClient()

    private fun directory(context: Context) = File(context.filesDir, "asr/${CourseAsrModel.id}")
    private fun workingDirectory(context: Context) = File(context.filesDir, "asr/.install-${CourseAsrModel.id}")

    fun isInstalled(context: Context): Boolean = hasCourseAsrFiles(directory(context))

    suspend fun storedSize(context: Context): Long = modelLock.withLock {
        storageBytes(directory(context)) + storageBytes(workingDirectory(context))
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        modelLock.withLock {
            CourseAsr.releaseModel()
            deleteStorageFile(directory(context))
            deleteStorageFile(workingDirectory(context))
        }
    }

    // 与安装和删除互斥，原生引擎仍在使用时不会移走模型文件。
    suspend fun <T> useModel(context: Context, block: suspend (File) -> T): T = modelLock.withLock {
        val target = directory(context)
        if (!hasCourseAsrFiles(target)) throw CourseAsrInstallException("请先下载离线识别模型")
        block(target)
    }

    suspend fun download(context: Context, onProgress: suspend (Int) -> Unit) = withContext(Dispatchers.IO) {
        modelLock.withLock {
            val target = directory(context)
            if (hasCourseAsrFiles(target)) return@withLock
            val working = workingDirectory(context)
            deleteStorageFile(working)
            if (!working.mkdirs()) throw CourseAsrInstallException("无法创建模型安装目录")
            try {
                val archive = File(working, "model.zip")
                downloadArchive(archive, onProgress)
                verifySpeechModelArchive(archive, CourseAsrModel.bytes, CourseAsrModel.sha256) { ensureActive() }
                    ?.let { throw CourseAsrInstallException(it) }
                val staging = File(working, "staging")
                unpackCourseAsrArchive(archive, staging) { ensureActive() }
                ensureActive()
                // 进入此处时旧目录缺文件，完整安装在方法开头直接复用。
                CourseAsr.releaseModel()
                deleteStorageFile(target)
                if (!staging.renameTo(target)) throw CourseAsrInstallException("无法安装离线识别模型")
            } finally {
                deleteStorageFile(working)
            }
        }
    }

    private suspend fun downloadArchive(archive: File, onProgress: suspend (Int) -> Unit) = coroutineScope {
        val call = http.newCall(Request.Builder().url(CourseAsrModel.url).build())
        val cancelCall = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw CourseAsrInstallException("下载失败：HTTP ${response.code}")
                response.body.byteStream().use { input ->
                    archive.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var progress = 0
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            done += count
                            if (done > CourseAsrModel.bytes) throw CourseAsrInstallException("下载失败：模型包大小不符")
                            output.write(buffer, 0, count)
                            val percent = (100 * done / CourseAsrModel.bytes).toInt()
                            if (percent != progress) {
                                progress = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
        } finally {
            cancelCall.cancel()
        }
    }
}

private fun hasCourseAsrFiles(directory: File): Boolean = CourseAsrModel.files.all { name ->
    File(directory, name).let { it.isFile && it.length() > 0 }
}

internal fun unpackCourseAsrArchive(archive: File, staging: File, checkCancelled: () -> Unit) {
    if (!staging.mkdir()) throw CourseAsrInstallException("无法创建模型暂存目录")
    val buffer = ByteArray(64 * 1024)
    ZipInputStream(archive.inputStream().buffered()).use { zip ->
        while (true) {
            checkCancelled()
            val entry = zip.nextEntry ?: break
            // 只提取规格声明的根目录文件，其他条目没有写入路径。
            if (entry.isDirectory || entry.name !in CourseAsrModel.files) continue
            val file = File(staging, entry.name)
            if (file.exists()) throw CourseAsrInstallException("模型包内容重复：${entry.name}")
            file.outputStream().buffered().use { output ->
                while (true) {
                    checkCancelled()
                    val count = zip.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
        }
    }
    if (!hasCourseAsrFiles(staging)) throw CourseAsrInstallException("模型包内容不完整")
}
