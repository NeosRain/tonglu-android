package cn.tonglu.app.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileBarTest {
    @Test fun 封面未滑动时顶栏完全透明() {
        // 场景：刚打开我的页，封面完整显示，顶栏无底色（issue #089）
        assertEquals(0f, profileBarProgress(0, 750), 0f)
    }

    @Test fun 滑过封面六成后开始变实() {
        // 场景：滑到六成仍透明，滑至八成时磨砂显现一半（issue #089）
        assertEquals(0f, profileBarProgress(450, 750), 0f)
        assertEquals(0.5f, profileBarProgress(600, 750), 0f)
    }

    @Test fun 滑过封面后完全是统一磨砂() {
        // 场景：封面滑出再继续滚动，磨砂保持完全显现（issue #089）
        assertEquals(1f, profileBarProgress(750, 750), 0f)
        assertEquals(1f, profileBarProgress(900, 750), 0f)
    }
}
