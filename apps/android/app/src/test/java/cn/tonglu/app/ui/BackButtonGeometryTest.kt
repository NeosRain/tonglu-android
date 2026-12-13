package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Offset
import cn.tonglu.app.ui.components.BackArrow
import org.junit.Assert.assertEquals
import org.junit.Test

class BackButtonGeometryTest {
    @Test fun `返回箭头墨迹中心在圆心`() {
        // 场景：在 24 单位视口绘制返回箭头，求描边包围盒中心，与圆心重合。
        assertEquals(Offset(12f, 12f), BackArrow.inkCenter())
    }
}
