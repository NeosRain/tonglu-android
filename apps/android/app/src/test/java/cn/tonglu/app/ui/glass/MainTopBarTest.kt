package cn.tonglu.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Test

class MainTopBarTest {
    @Test fun 四个主页使用同一顶栏不透明度() {
        // 场景：主页切换日夜主题，顶栏采用统一材质的不透明度（issue #089）
        assertEquals(0.72f, mainTopBarOpacity(dark = false), 0f)
        assertEquals(0.66f, mainTopBarOpacity(dark = true), 0f)
    }
}
