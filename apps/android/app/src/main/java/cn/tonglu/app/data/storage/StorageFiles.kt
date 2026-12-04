package cn.tonglu.app.data.storage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

internal data class StoredDownload(val id: String, val name: String, val bytes: Long)

/** Only walk real children of app-owned directories. */
internal fun File.storageChildren(): List<File> {
    if (!isDirectory) return emptyList()
    val root = canonicalFile
    val children = listFiles() ?: if (!exists()) return emptyList() else throw IOException("无法读取 $name")
    return children.filter { it.canonicalFile == File(root, it.name) }
}

internal fun storageBytes(file: File): Long =
    if (file.isDirectory) file.storageChildren().sumOf(::storageBytes) else file.length()

internal fun deleteStorageFile(file: File) {
    var failure: IOException? = null
    fun remove(target: File) {
        try {
            target.storageChildren().forEach(::remove)
            if (!target.delete() && target.exists()) throw IOException("无法删除 ${target.name}")
        } catch (error: IOException) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
    }
    remove(file)
    failure?.let { throw it }
}

internal object ImageEditCache {
    private val editLock = Mutex()

    fun directory(cacheDir: File) = File(cacheDir, "image-edits")

    fun bytes(cacheDir: File): Long = cacheDir.storageChildren()
        .filter { it == directory(cacheDir) }.sumOf(::storageBytes)

    suspend fun clear(cacheDir: File) = editLock.withLock {
        cacheDir.storageChildren().firstOrNull { it == directory(cacheDir) }?.let(::deleteStorageFile)
    }

    suspend fun <T> use(block: suspend () -> T): T = editLock.withLock { block() }
}
