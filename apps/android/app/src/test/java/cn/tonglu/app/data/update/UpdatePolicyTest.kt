package cn.tonglu.app.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** S154：候选包与正式包同号时，装过候选包的设备必须还能收到正式版。 */
class UpdatePolicyTest {
    private fun release(code: Long, name: String) =
        UpdateRelease(code, name, "https://dl.useall.top/app-updates/$code/tonglu-$name.apk",
            "a".repeat(64), 76_827_799, 24, "说明")

    @Test fun 商店版不检查更新() {
        // 场景：商店版尝试检查更新时，不启动应用内更新（store-flavor）
        assertFalse(allowsInAppUpdates(storeBuild = true))
    }

    @Test fun 直装版照常检查更新() {
        // 场景：直装版尝试检查更新时，仍允许应用内更新（store-flavor）
        assertTrue(allowsInAppUpdates(storeBuild = false))
    }

    @Test fun 线上号更大就是更新() {
        assertTrue(isNewerRelease(release(905, "0.9.5"), 904, "0.9.4"))
    }

    @Test fun 同号正式版不重复提示() {
        assertFalse(isNewerRelease(release(904, "0.9.4"), 904, "0.9.4"))
    }

    @Test fun 本机是候选包时同号正式版算更新() {
        assertTrue(isNewerRelease(release(904, "0.9.4"), 904, "0.9.4-rc.3"))
    }

    @Test fun 本机是候选包时同号候选包不算更新() {
        assertFalse(isNewerRelease(release(904, "0.9.4-rc.3"), 904, "0.9.4-rc.3"))
    }

    /** 截图 01-home：CI 包 1.0.0-ci.d8c99c8 / 1000099 启动即提示装回线上 1.0.0。 */
    @Test fun 本机是CI走查包时同号正式版不算更新() {
        assertFalse(isNewerRelease(release(1000099, "1.0.0"), 1000099, "1.0.0-ci.d8c99c8"))
    }

    @Test fun CI走查包后续版本号更大仍算更新() {
        assertTrue(isNewerRelease(release(1000199, "1.0.1"), 1000099, "1.0.0-ci.d8c99c8"))
    }

    @Test fun CI走查包远端号更小不降级() {
        assertFalse(isNewerRelease(release(1000098, "1.0.0"), 1000099, "1.0.0-ci.d8c99c8"))
    }

    @Test fun 候选包同号且清单也是候选包名不重复提示() {
        assertFalse(isNewerRelease(release(1000002, "1.0.0-beta.2"), 1000002, "1.0.0-beta.2"))
    }

    @Test fun 线上号更小不降级() {
        assertFalse(isNewerRelease(release(903, "0.9.3"), 904, "0.9.4-rc.3"))
        assertFalse(isNewerRelease(release(903, "0.9.3"), 904, "0.9.4"))
    }

    @Test fun 老设备跨多个版本仍按号大小() {
        assertTrue(isNewerRelease(release(904, "0.9.4"), 800, "0.8.0"))
    }
}
