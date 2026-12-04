package cn.tonglu.app.data.theme

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class BackgroundImageFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun rejectsTraversalEvenWhenTheFileExists() {
        val name = "9fe3a8d1-4b8c-4171-8636-f0d8cff13e65.jpg"
        val outside = temporary.newFile(name)
        var recorded: String? = "../$name"
        val files = BackgroundImageFiles(temporary.newFolder("timetable_bg"), { recorded }, {
            recorded = it
            true
        })

        assertNull(files.read())
        assertNull(recorded)
        assertTrue(outside.isFile)
    }

    @Test fun replacingImageUpdatesRecordAndDeletesOldFile() {
        val directory = temporary.newFolder("timetable_bg")
        var recorded: String? = null
        val files = BackgroundImageFiles(directory, { recorded }, {
            recorded = it
            true
        })

        val old = files.replace({ it.write(byteArrayOf(1)); true }, { fail(it) })
        val latest = files.replace({ it.write(byteArrayOf(2)); true }, { fail(it) })

        assertFalse(old.exists())
        assertEquals(latest, files.read())
        assertArrayEquals(byteArrayOf(2), latest.readBytes())
    }

    @Test fun recordingFailureKeepsOldImageAndRemovesIncompleteReplacement() {
        val directory = temporary.newFolder("theme_wallpaper")
        var recorded: String? = null
        var acceptRecord = true
        val files = BackgroundImageFiles(directory, { recorded }, {
            if (acceptRecord) recorded = it
            acceptRecord
        })
        val old = files.replace({ it.write(byteArrayOf(1)); true }, { fail(it) })
        acceptRecord = false

        assertThrows(IOException::class.java) {
            files.replace({ it.write(byteArrayOf(2)); true }, { fail(it) })
        }

        assertEquals(listOf(old), directory.listFiles()?.toList())
        assertEquals(old, files.read())
    }
}
