package cn.tonglu.app.data.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CourseAsrStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun verifiesDownloadedBytesAndDigest() {
        val file = temporary.newFile().apply { writeText("abc") }
        val sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        assertNull(verifySpeechModelArchive(file, 3, sha256))
        assertTrue(verifySpeechModelArchive(file, 4, sha256).orEmpty().startsWith("下载不完整"))
        file.writeText("def")
        assertTrue(verifySpeechModelArchive(file, 3, sha256).orEmpty().startsWith("校验失败"))
    }

    @Test fun extractsOnlyTheDeclaredRootFiles() {
        val archive = makeArchive(CourseAsrModel.files + "../outside.txt")
        val installed = File(temporary.root, "staging")
        unpackCourseAsrArchive(archive, installed) {}
        assertEquals(CourseAsrModel.files, installed.list().orEmpty().toSet())
        assertFalse(File(temporary.root, "outside.txt").exists())
    }

    @Test fun rejectsArchivesMissingARequiredFile() {
        val archive = makeArchive(CourseAsrModel.files - CourseAsrModel.vad)
        assertThrows(CourseAsrInstallException::class.java) {
            unpackCourseAsrArchive(archive, File(temporary.root, "staging")) {}
        }
    }

    @Test fun checksCancellationBeforeExtractingFiles() {
        val archive = makeArchive(CourseAsrModel.files)
        val staging = File(temporary.root, "staging")
        assertThrows(CancellationException::class.java) {
            unpackCourseAsrArchive(archive, staging) { throw CancellationException() }
        }
        assertTrue(staging.list().orEmpty().isEmpty())
    }

    private fun makeArchive(names: Set<String>): File = temporary.newFile().apply {
        ZipOutputStream(outputStream()).use { zip ->
            names.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(name.toByteArray())
                zip.closeEntry()
            }
        }
    }
}
