package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Offset
import cn.tonglu.app.ui.components.BackArrow
import org.junit.Assert.assertEquals
import org.junit.Test

class BackButtonGeometryTest {
    @Test fun `返回箭头墨迹中心在触控区中心`() {
        // 场景：在 24 单位视口绘制返回箭头，求描边包围盒中心，与 48dp 触控区中心重合。
        assertEquals(Offset(12f, 12f), BackArrow.inkCenter())
    }

    @Test fun `返回箭头是小米式细长箭头`() {
        // 场景：照小米返回键，箭头高 15 单位（24 视口），比旧的圆底小箭头（10.4）明显更长（issue #036）
        assertEquals(15f, BackArrow.inkHeight())
    }
}
