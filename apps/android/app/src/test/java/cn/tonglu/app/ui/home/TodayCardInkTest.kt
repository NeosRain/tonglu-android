package cn.tonglu.app.ui.home

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayCardInkTest {
    @Test fun `课程色板深蓝底用白字`() {
        // 场景：课程色板深蓝底叠在白色表面上，自动选色，应使用白字（issue #002）
        assertEquals(true, autoInkIsWhite(Color(0xFF1971C2), Color.White))
    }

    @Test fun `课程色板橙底用白字`() {
        // 场景：课程色板橙底叠在白色表面上，自动选色，应使用白字（issue #002）
        assertEquals(true, autoInkIsWhite(Color(0xFFC7420E), Color.White))
    }

    @Test fun `中等深浅蓝底用白字`() {
        // 场景：浅色模式下一节课使用中等深浅的蓝底，自动选色，应使用白字（issue #002）
        assertEquals(true, autoInkIsWhite(Color(0xFF4A90E2), Color.White))
    }

    @Test fun `中等深浅橙底用白字`() {
        // 场景：中等深浅的橙底叠在白色表面上，自动选色，应使用白字（issue #002）
        assertEquals(true, autoInkIsWhite(Color(0xFFE8590C), Color.White))
    }

    @Test fun `偏亮青绿底用黑字`() {
        // 场景：偏亮的青绿底叠在白色表面上，自动选色，应使用黑字（issue #002）
        assertEquals(false, autoInkIsWhite(Color(0xFF2BB3A3), Color.White))
    }

    @Test fun `浅黄底用黑字`() {
        // 场景：浅黄底叠在白色表面上，自动选色，应使用黑字（issue #002）
        assertEquals(false, autoInkIsWhite(Color(0xFFFFE066), Color.White))
    }

    @Test fun `淡色玻璃底叠到白面上用黑字`() {
        // 场景：不透明度为 35% 的课程色板深蓝底叠在白色表面上，自动选色，应使用黑字（issue #002）
        assertEquals(false, autoInkIsWhite(Color(0xFF1971C2).copy(alpha = .35f), Color.White))
    }

    @Test fun `纯黑纯白两端`() {
        // 场景：纯黑底和纯白底分别叠在白色表面上，自动选色，应分别使用白字和黑字（issue #002）
        assertEquals(true, autoInkIsWhite(Color.Black, Color.White))
        assertEquals(false, autoInkIsWhite(Color.White, Color.White))
    }
}
