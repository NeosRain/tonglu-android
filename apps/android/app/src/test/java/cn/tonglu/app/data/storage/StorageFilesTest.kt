package cn.tonglu.app.data.storage

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StorageFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun `counts nested files and missing paths`() {
        val model = temporary.newFolder("model")
        File(model, "weights").writeBytes(ByteArray(41))
        val dictionaries = File(model, "dict").apply { mkdir() }
        File(dictionaries, "tokens").writeBytes(ByteArray(17))

        assertEquals(58L, storageBytes(model))
        assertEquals(0L, storageBytes(File(model, "missing")))
    }

    @Test fun `deletes only the chosen download and can repeat deletion`() {
        val first = temporary.newFolder("first")
        File(first, "nested").apply { mkdir() }.resolve("tokens").writeText("tokens")
        val other = temporary.newFile("other.book").apply { writeText("book") }

        deleteStorageFile(first)
        deleteStorageFile(first)

        assertFalse(first.exists())
        assertEquals("book", other.readText())
    }

    @Test fun `counts and clears the image edit directory without touching other cache files`() = runBlocking {
        val cache = temporary.newFolder("cache")
        val edits = ImageEditCache.directory(cache).apply { mkdir() }
        File(edits, "edit.jpg").writeBytes(ByteArray(23))
        val other = File(cache, "avatar-crop.jpg").apply { writeBytes(ByteArray(55)) }

        assertEquals(23L, ImageEditCache.bytes(cache))
        ImageEditCache.clear(cache)

        assertEquals(0L, ImageEditCache.bytes(cache))
        assertTrue(other.exists())
    }

    @Test fun `clear waits for an image edit to finish using its file`() = runBlocking {
        val cache = temporary.newFolder("cache")
        val edits = ImageEditCache.directory(cache).apply { mkdir() }
        val edit = File(edits, "edit.jpg").apply { writeText("edit") }
        val finish = CompletableDeferred<Unit>()
        val editing = launch(start = CoroutineStart.UNDISPATCHED) {
            ImageEditCache.use {
                finish.await()
                assertEquals("edit", edit.readText())
            }
        }
        val clearing = launch(start = CoroutineStart.UNDISPATCHED) { ImageEditCache.clear(cache) }

        assertTrue(edit.exists())
        assertFalse(clearing.isCompleted)
        finish.complete(Unit)
        editing.join()
        clearing.join()
        assertFalse(edit.exists())
    }
}
