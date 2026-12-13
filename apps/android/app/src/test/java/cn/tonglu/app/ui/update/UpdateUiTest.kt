package cn.tonglu.app.ui.update

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateUiTest {
    @Test fun 商店版显示到应用商店更新() {
        // 场景：商店版进入应用更新设置时，显示商店入口并提供官网下载页回落（store-flavor）
        val entry = updateSettingsEntry(storeBuild = true) as UpdateSettingsEntry.Store
        assertEquals("到应用商店更新", entry.label)
        assertEquals("market://details?id=cn.tonglu.app", entry.marketUri)
        assertEquals("https://www.newrain.top/app", entry.fallbackUrl)
    }
}
