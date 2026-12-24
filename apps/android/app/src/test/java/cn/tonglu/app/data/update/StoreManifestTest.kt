package cn.tonglu.app.data.update

import cn.tonglu.app.BuildConfig
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.w3c.dom.Element

class StoreManifestTest {
    @Test fun 商店版清单不含安装其他应用权限() {
        // 场景：合并商店版清单时，移除安装权限及更新组件，保留课堂笔记和灵感与计划的文件共享（store-flavor）
        assumeTrue(BuildConfig.FLAVOR == "store")
        assertTrue("商店变体必须启用 STORE_BUILD", BuildConfig.STORE_BUILD)
        val manifestPath = requireNotNull(System.getProperty("tonglu.mergedManifest")) { "缺少商店变体的合并清单" }
        val manifest = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(manifestPath))
        val android = "http://schemas.android.com/apk/res/android"
        fun attributes(tag: String, attribute: String): List<String> {
            val elements = manifest.getElementsByTagName(tag)
            return (0 until elements.length).map { (elements.item(it) as Element).getAttributeNS(android, attribute) }
        }

        assertTrue("合并清单应有网络权限", "android.permission.INTERNET" in attributes("uses-permission", "name"))
        val permissions = attributes("uses-permission", "name") + attributes("uses-permission-sdk-23", "name")
        assertFalse("android.permission.REQUEST_INSTALL_PACKAGES" in permissions)
        assertFalse("cn.tonglu.app.notify.UpdateDownloadService" in attributes("service", "name"))
        val authorities = attributes("provider", "authorities")
        assertFalse("cn.tonglu.app.updates" in authorities)
        assertTrue("cn.tonglu.app.sharedfiles" in authorities)
        assertFalse("cn.tonglu.app.data.update.UpdateReceiver" in attributes("receiver", "name"))
    }
}
