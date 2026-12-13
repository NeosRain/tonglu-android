package cn.tonglu.app.data.update

import com.github.sisong.HPatch
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterOutputStream

internal inline fun <T> withPatchFallback(patch: File, attempt: () -> T, full: (Exception) -> T): T =
    try {
        attempt()
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        if (patch.exists() && !patch.delete()) error.addSuppressed(java.io.IOException("增量缓存清理失败"))
        full(error)
    }

/** 两代补丁都要完整还原签名 APK，校验通过后才替换目标文件。 */
internal object ApkDelta {
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun RandomAccessFile.u32(): Long {
        var value = 0L
        repeat(4) { value = value or ((readUnsignedByte().toLong()) shl (it * 8)) }
        return value
    }
    private fun RandomAccessFile.u64(): Long {
        val low = u32()
        val high = u32()
        require(high <= Int.MAX_VALUE) { "增量长度超出范围" }
        return low or (high shl 32)
    }
    private fun RandomAccessFile.hash32(): String = ByteArray(32).also { readFully(it) }
        .joinToString("") { "%02x".format(it) }

    private fun RandomAccessFile.copySpan(length: Long, output: OutputStream, buffer: ByteArray) {
        require(length <= length() - filePointer) { "增量来源越界" }
        var remaining = length
        while (remaining > 0) {
            val n = minOf(buffer.size.toLong(), remaining).toInt()
            readFully(buffer, 0, n)
            output.write(buffer, 0, n)
            remaining -= n
        }
    }

    private fun nativePatch(old: File, patch: File, target: File) {
        val status = try {
            HPatch.patch(old.path, patch.path, target.path, 4L * 1024 * 1024)
        } catch (error: LinkageError) {
            throw IllegalStateException("增量组件加载失败", error)
        }
        check(status == 0) { "增量条目还原失败（$status）" }
    }

    private fun RandomAccessFile.rebuildEntry(
        old: RandomAccessFile, output: FileOutputStream, limit: Long, deflated: Boolean,
        buffer: ByteArray, directory: File, patchEntry: (File, File, File) -> Unit,
    ) {
        val offset = u64()
        val oldSize = u64()
        val rawSize = u64()
        val outputSize = u64()
        val crc = u32()
        val patchSize = u32()
        val start = output.channel.position()
        require(offset <= old.length() && oldSize <= old.length() - offset) { "增量基包条目越界" }
        require(rawSize <= 500_000_000 && outputSize <= limit - start) { "增量输出越界" }
        val source = File(directory, "base")
        val diff = File(directory, "diff")
        val target = File(directory, "target")
        if (target.exists()) check(target.delete()) { "无法清理残留增量条目" }
        old.seek(offset)
        source.outputStream().use { file ->
            if (deflated) {
                val inflater = Inflater(true)
                try {
                    val stream = InflaterOutputStream(file, inflater, buffer.size)
                    old.copySpan(oldSize, stream, buffer)
                    stream.finish()
                    require(inflater.finished() && inflater.bytesRead == oldSize) { "增量基包压缩数据无效" }
                } finally {
                    inflater.end()
                }
            } else {
                old.copySpan(oldSize, file, buffer)
            }
        }
        diff.outputStream().use { copySpan(patchSize, it, buffer) }
        patchEntry(source, diff, target)
        require(target.length() == rawSize) { "增量条目长度不符" }
        CheckedInputStream(target.inputStream(), CRC32()).use { raw ->
            if (deflated) {
                val compressor = Deflater(6, true)
                try {
                    val stream = DeflaterOutputStream(output, compressor, buffer.size)
                    raw.copyTo(stream, buffer.size)
                    stream.finish()
                } finally {
                    compressor.end()
                }
            } else {
                raw.copyTo(output, buffer.size)
            }
            require(raw.checksum.value == crc && output.channel.position() - start == outputSize) {
                "增量条目校验失败"
            }
        }
    }

    fun apply(base: File, patch: File, output: File, release: UpdateRelease,
              patchEntry: (File, File, File) -> Unit = ::nativePatch) {
        val delta = requireNotNull(release.patch)
        require(base.isFile && patch.isFile && patch.length() == delta.size) { "增量文件不完整" }
        require(sha256(base) == delta.baseSha256 && sha256(patch) == delta.sha256) { "增量基础包或补丁校验失败" }
        val pending = File(output.parentFile, "${output.name}.pending")
        val work = File(output.parentFile, "${output.name}.entries")
        try {
            RandomAccessFile(base, "r").use { old ->
                RandomAccessFile(patch, "r").use { input ->
                    val magic = ByteArray(5).also { input.readFully(it) }.decodeToString()
                    require(magic == "TMLD${delta.format}" && delta.format in 1..2) { "增量格式无效" }
                    require(input.hash32() == delta.baseSha256 && input.hash32() == release.sha256) { "增量版本不匹配" }
                    require(input.u64() == base.length() && input.u64() == release.size) { "增量长度不匹配" }
                    val count = input.u32()
                    require(count in 1L..100_000L) { "增量操作数量无效" }
                    pending.outputStream().use { result ->
                        val buffer = ByteArray(65536)
                        repeat(count.toInt()) {
                            val kind = input.readUnsignedByte()
                            if (delta.format == 2 && kind in 2..3) {
                                check(work.isDirectory || work.mkdir()) { "无法创建增量临时目录" }
                                input.rebuildEntry(old, result, release.size, kind == 2, buffer, work, patchEntry)
                            } else {
                                require(kind == 0 || kind == 1) { "增量操作无效" }
                                val source = if (kind == 0) input else old.apply { seek(input.u64()) }
                                val length = input.u64()
                                require(length <= release.size - result.channel.position()) { "增量输出越界" }
                                source.copySpan(length, result, buffer)
                            }
                        }
                        require(result.channel.position() == release.size && input.filePointer == input.length()) {
                            "增量输出不完整"
                        }
                    }
                }
            }
            require(sha256(pending) == release.sha256) { "还原的安装包校验失败" }
            require(!output.exists() || output.delete()) { "无法替换更新文件" }
            require(pending.renameTo(output)) { "无法保存更新文件" }
        } finally {
            if (pending.exists()) check(pending.delete()) { "无法清理增量半成品" }
            if (delta.format == 2 && work.exists()) {
                for (name in listOf("base", "diff", "target")) {
                    val file = File(work, name)
                    if (file.exists()) check(file.delete()) { "无法清理增量条目" }
                }
                check(work.delete()) { "无法清理增量临时目录" }
            }
        }
    }
}
