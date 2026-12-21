package cn.tonglu.app.data.coursebank

import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile

data class ArchiveEntry(val path: String, val bytes: ByteArray)

/** 展开 zip/7z。只读出支持的格式，其余只留路径（好提示「已跳过」）。 */
object CourseArchive {
    const val MAX_BYTES = 200L * 1024 * 1024

    fun read(name: String, file: File): List<ArchiveEntry> =
        if (name.lowercase().endsWith(".7z")) sevenZ(file) else zip(file)

    private fun zip(file: File): List<ArchiveEntry> = try {
        zip(file, Charsets.UTF_8)
    } catch (e: IllegalArgumentException) {
        // Windows 自带压缩常用 GBK 写中文文件名，按 UTF-8 解码会报 MALFORMED。
        zip(file, Charset.forName("GBK"))
    } catch (e: java.util.zip.ZipException) {
        // 桌面 JDK 对同样的情况报「invalid CEN header」。
        zip(file, Charset.forName("GBK"))
    }

    private fun zip(file: File, charset: Charset): List<ArchiveEntry> = ZipFile(file, charset).use { archive ->
        var total = 0L
        archive.entries().toList().filter { !it.isDirectory }.map { entry ->
            val keep = CourseImportPlan.kindOf(entry.name) != null
            val bytes = if (keep) archive.getInputStream(entry).use { it.readBytes() } else ByteArray(0)
            total += bytes.size
            check(total <= MAX_BYTES) { "压缩包解开后超过 200 MB" }
            ArchiveEntry(entry.name.replace('\\', '/'), bytes)
        }
    }

    private fun sevenZ(file: File): List<ArchiveEntry> = SevenZFile.builder().setFile(file).get().use { archive ->
        var total = 0L
        val result = mutableListOf<ArchiveEntry>()
        while (true) {
            val entry = archive.nextEntry ?: break
            if (entry.isDirectory) continue
            val keep = CourseImportPlan.kindOf(entry.name) != null
            val bytes = if (keep) archive.getInputStream(entry).use { it.readBytes() } else ByteArray(0)
            total += bytes.size
            check(total <= MAX_BYTES) { "压缩包解开后超过 200 MB" }
            result += ArchiveEntry(entry.name.replace('\\', '/'), bytes)
        }
        result
    }
}
