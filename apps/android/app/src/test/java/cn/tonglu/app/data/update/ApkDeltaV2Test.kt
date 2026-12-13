package cn.tonglu.app.data.update

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64

class ApkDeltaV2Test {
    @get:Rule val folder = TemporaryFolder()

    // Python DeltaV2.make 生成，两个 stored ZIP 仅 version 条目不同。
    private val old = Base64.getDecoder().decode("UEsDBBQAAAAAAAAAIQCFcHIvCAAAAAgAAAALAAAAY2xhc3Nlcy5kZXhvcmlnaW5hbFBLAwQUAAAAAAAAACEAhs6s8wIAAAACAAAABwAAAHZlcnNpb24yOVBLAQIUABQAAAAAAAAAIQCFcHIvCAAAAAgAAAALAAAAAAAAAAAAAACAAQAAAABjbGFzc2VzLmRleFBLAQIUABQAAAAAAAAAIQCGzqzzAgAAAAIAAAAHAAAAAAAAAAAAAACAATEAAAB2ZXJzaW9uUEsFBgAAAAACAAIAbgAAAFgAAAAAAA==")
    private val target = Base64.getDecoder().decode("UEsDBBQAAAAAAAAAIQCFcHIvCAAAAAgAAAALAAAAY2xhc3Nlcy5kZXhvcmlnaW5hbFBLAwQUAAAAAAAAACEAY0drkwIAAAACAAAABwAAAHZlcnNpb24zMFBLAQIUABQAAAAAAAAAIQCFcHIvCAAAAAgAAAALAAAAAAAAAAAAAACAAQAAAABjbGFzc2VzLmRleFBLAQIUABQAAAAAAAAAIQBjR2uTAgAAAAIAAAAHAAAAAAAAAAAAAACAATEAAAB2ZXJzaW9uUEsFBgAAAAACAAIAbgAAAFgAAAAAAA==")
    private val delta = Base64.getDecoder().decode("VE1MRDJNc09k77jor9zK7boLyeuaSHJk3KG72kp+rZNYw5dd3tGLMYEpU65mz8K/kupDezC9zlOcvGaj3QeMt13OxRKo3AAAAAAAAADcAAAAAAAAAAUAAAAAKQAAAAAAAABQSwMEFAAAAAAAAAAhAIVwci8IAAAACAAAAAsAAABjbGFzc2VzLmRleAEpAAAAAAAAAAgAAAAAAAAAACUAAAAAAAAAUEsDBBQAAAAAAAAAIQBjR2uTAgAAAAIAAAAHAAAAdmVyc2lvbgACAAAAAAAAADMwAIQAAAAAAAAAUEsBAhQAFAAAAAAAAAAhAIVwci8IAAAACAAAAAsAAAAAAAAAAAAAAIABAAAAAGNsYXNzZXMuZGV4UEsBAhQAFAAAAAAAAAAhAGNHa5MCAAAAAgAAAAcAAAAAAAAAAAAAAIABMQAAAHZlcnNpb25QSwUGAAAAAAIAAgBuAAAAWAAAAAAA")

    private fun rebuild(bytes: ByteArray) {
        val base = folder.newFile("old.apk").apply { writeBytes(old) }
        val patch = folder.newFile("patch.tmld").apply { writeBytes(bytes) }
        val release = UpdateRelease(2, "0.0.2", "https://dl.useall.top/new.apk", "d18b31812953ae66cfc2bf92ea437b30bdce539cbc66a3dd078cb75dcec512a8",
            target.size.toLong(), 24, "test", UpdatePatch(1, ApkDelta.sha256(base),
                "https://dl.useall.top/patch", ApkDelta.sha256(patch), patch.length(), format = 2))
        ApkDelta.apply(base, patch, folder.root.resolve("new.apk"), release)
    }

    @Test fun TMLD2补丁重建出与发版端相同的APK() {
        // 场景：使用 Python 生成的 TMLD2 夹具，客户端还原出与目标 ZIP 逐字节相同的文件（规格 update-speed）
        rebuild(delta)
        assertArrayEquals(target, folder.root.resolve("new.apk").readBytes())
        assertFalse(folder.root.resolve("new.apk.pending").exists())
    }

    @Test fun 重建哈希不符删除补丁并改下整包() {
        // 场景：补丁自身校验通过但重建哈希不符，清理补丁和半成品后转入整包下载（规格 update-speed）
        val corrupt = delta.clone().apply { this[lastIndex] = 1 }
        val patch = folder.root.resolve("patch.tmld")
        var reason = ""
        val transfer = withPatchFallback(patch, { rebuild(corrupt); "delta" }) { error ->
            reason = error.message.orEmpty()
            assertFalse(patch.exists())
            assertFalse(folder.root.resolve("new.apk").exists())
            assertFalse(folder.root.resolve("new.apk.pending").exists())
            "full"
        }
        assertEquals("还原的安装包校验失败", reason)
        assertEquals("full", transfer)
    }

    private val release = UpdateRelease(76, "0.6.62", "https://dl.useall.top/76.apk",
        "a".repeat(64), 140_000_000, 24, "test")

    @Test fun 清单有TMLD2时优先用它() {
        // 场景：同一基包同时提供 TMLD1 与 TMLD2，新客户端应选 TMLD2（规格 update-speed）
        val base = "b".repeat(64)
        val first = UpdatePatch(75, base, "https://dl.useall.top/from-75.tmld", "c".repeat(64), 8_000_000)
        val second = UpdatePatch(75, base, "https://dl.useall.top/from-75-v2.tmld", "d".repeat(64), 9_000_000, format = 2)
        val manifest = release.copy(patch = first, patchV2 = second)
        val parsed = parseUpdateRelease(manifest.toJson())
        assertEquals(manifest, parsed)
        assertEquals(second, parsed.patchForInstalled(75, base))
        assertEquals(first, parsed.copy(patchV2 = null).patchForInstalled(75, base))
    }

    @Test fun 跨版本选中的TMLD2在下载恢复时保留格式() {
        // 场景：跳过一个版本，从候选列表选中 TMLD2，重启后继续使用对应的补丁（规格 update-speed）
        val delta = UpdatePatch(73, "d".repeat(64), "https://dl.useall.top/from-73-v2.tmld",
            "e".repeat(64), 7_000_000, format = 2)
        val parsed = parseUpdateRelease(release.copy(patchesV2 = listOf(delta)).toJson())
        val selected = parsed.patchForInstalled(73, "d".repeat(64))
        assertEquals(delta, parseUpdateRelease(parsed.copy(patch = selected).toJson()).patch)
        assertNull(parsed.patchForInstalled(73, "b".repeat(64)))
    }

    @Test(expected = IllegalArgumentException::class) fun 拒绝不可信的TMLD2候选() {
        // 场景：次要 TMLD2 候选指向未登记主机，解析时拒绝清单（规格 update-speed）
        val delta = UpdatePatch(73, "d".repeat(64), "https://example.org/from-73.tmld",
            "e".repeat(64), 7_000_000, format = 2)
        parseUpdateRelease(release.copy(patchesV2 = listOf(delta)).toJson())
    }
}
