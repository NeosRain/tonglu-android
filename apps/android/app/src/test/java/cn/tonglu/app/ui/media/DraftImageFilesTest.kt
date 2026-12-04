package cn.tonglu.app.ui.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DraftImageFilesTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun savingRemovesTheCacheCopyAfterTheDraftCopyIsWritten() {
        val cache = temporary.newFolder()
        val draft = temporary.newFile()

        runBlocking {
            withTemporaryEditFiles(cache) { newFile ->
                val output = newFile()
                output.writeText("jpeg")
                output.copyTo(draft, overwrite = true)
            }
        }

        assertEquals("jpeg", draft.readText())
        assertEquals(emptyList<File>(), cache.listFiles()!!.toList())
    }

    @Test fun failedBatchRemovesCompleteAndPartialCacheOutputs() {
        val cache = temporary.newFolder()
        assertThrows(IOException::class.java) {
            runBlocking {
                withTemporaryEditFiles(cache) { newFile ->
                    newFile().writeText("jpeg")
                    newFile().writeText("partial")
                    throw IOException("磁盘写入失败")
                }
            }
        }
        assertEquals(emptyList<File>(), cache.listFiles()!!.toList())
    }

    @Test fun cancelledSaveRemovesPartialCacheOutput() {
        val cache = temporary.newFolder()
        assertThrows(CancellationException::class.java) {
            runBlocking {
                withTemporaryEditFiles(cache) { newFile ->
                    newFile().writeText("partial")
                    throw CancellationException("保存已取消")
                }
            }
        }
        assertEquals(emptyList<File>(), cache.listFiles()!!.toList())
    }
}
