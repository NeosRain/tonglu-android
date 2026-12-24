package cn.tonglu.app.data.update

import cn.tonglu.app.BuildConfig
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class UpdateCancelTest {
    @Test fun 取消后可从断点继续() {
        // 场景：完整包下载中取消，保留文件和无错误状态，再次下载发送断点范围（update-island）
        exercise(false)
    }

    @Test fun 取消增量不触发完整下载() {
        // 场景：增量下载中取消，保留增量断点且不请求完整包（update-island）
        exercise(true)
    }

    private fun exercise(delta: Boolean) = runBlocking {
        assumeFalse(BuildConfig.STORE_BUILD)
        val app = RuntimeEnvironment.getApplication()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val root = "http://127.0.0.1:${server.address.port}"
        val latch = CountDownLatch(1)
        val requests = mutableListOf<String>()
        server.createContext("/") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            requests.add("${exchange.requestURI.path} $range")
            if (range == null && requests.size == 1) {
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.write(ByteArray(262144))
                exchange.responseBody.flush()
                latch.await(10, TimeUnit.SECONDS)
            } else exchange.sendResponseHeaders(404, -1)
            exchange.close()
        }
        server.start()
        try {
            val patch = if (delta) {
                val base = File(app.cacheDir, "base.apk").apply { writeText("base") }
                app.applicationInfo.sourceDir = base.path
                UpdatePatch(BuildConfig.VERSION_CODE.toLong(), ApkDelta.sha256(base), "$root/delta", "a".repeat(64), 524288)
            } else null
            val release = UpdateRelease(999999999, "99.0.0", "$root/full", "b".repeat(64), 1048576, 26, "", patch)
            val job = requireNotNull(AppUpdates.download(app, release))
            withTimeout(10000) { AppUpdates.state.first { it.downloadedBytes == 262144L } }
            AppUpdates.cancelDownload()
            latch.countDown()
            withTimeout(10000) { job.join() }
            val state = AppUpdates.state.value
            assertFalse(state.downloading)
            assertNull(state.error)
            assertEquals(262144L, state.downloadedBytes)
            val name = if (delta) "999999999.tmld.part" else "999999999.apk.part"
            assertEquals(262144L, File(app.getExternalFilesDir(null), "app-updates/$name").length())
            if (delta) assertEquals(listOf("/delta null"), requests)
            else {
                withTimeout(10000) { requireNotNull(AppUpdates.download(app, release)).join() }
                assertEquals(listOf("/full null", "/full bytes=262144-"), requests)
            }
        } finally {
            latch.countDown()
            AppUpdates.cancelDownload()
            server.stop(0)
        }
    }
}
