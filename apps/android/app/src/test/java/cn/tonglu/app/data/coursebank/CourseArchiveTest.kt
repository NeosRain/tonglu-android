package cn.tonglu.app.data.coursebank

import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CourseArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    private fun zip(file: File, charset: Charset) = ZipOutputStream(file.outputStream(), charset).use { zip ->
        listOf("复习题/遥感/题库.txt" to "遥感题", "复习题/遥感/说明.pdf" to "pdf").forEach { (name, text) ->
            zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
        }
    }

    private fun List<ArchiveEntry>.summary() = map { it.path to it.bytes.decodeToString() }

    @Test fun `zip和7z中文名都能展开`() {
        // 场景：UTF-8 的 zip、Windows 自带压缩的 GBK zip、7z 三种包，中文路径都正常，题目文件读出内容，pdf 只留路径
        val expected = listOf("复习题/遥感/题库.txt" to "遥感题", "复习题/遥感/说明.pdf" to "")
        val utf8 = temp.newFile("a.zip").also { zip(it, Charsets.UTF_8) }
        assertEquals(expected, CourseArchive.read("a.zip", utf8).summary())
        val gbk = temp.newFile("b.zip").also { zip(it, Charset.forName("GBK")) }
        assertEquals(expected, CourseArchive.read("b.zip", gbk).summary())
        val seven = temp.newFile("c.7z")
        SevenZOutputFile(seven).use { out ->
            listOf("复习题/遥感/题库.txt" to "遥感题", "复习题/遥感/说明.pdf" to "pdf").forEach { (name, text) ->
                val entry = out.createArchiveEntry(temp.newFile(), name)
                out.putArchiveEntry(entry); out.write(text.toByteArray()); out.closeArchiveEntry()
            }
        }
        assertEquals(expected, CourseArchive.read("c.7z", seven).summary())
    }
}
