package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Rect
import cn.tonglu.app.ui.home.openHomeShortcut
import cn.tonglu.app.ui.tools.ToolDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test

class PhonePolishTest {
    @Test fun 二级页返回只平移前景且松手不跳回() {
        // 场景：菜单页边缘返回拖到四成，松手继续向右，上一页位置不参与计算（issue #051）
        assertEquals(.4f, pageSlideFraction(1f, .4f), .001f)
        assertEquals(.7f, pageSlideFraction(.5f, .4f), .001f)
        assertEquals(1f, pageSlideFraction(0f, .4f), .001f)
        assertEquals(0f, pageSlideFraction(1f, 0f), .001f)
    }

    @Test fun 拉到触发位置继续按住时圆环继续旋转() {
        // 场景：下拉已到触发位置，手指不移动仍应旋转，松手刷新结束后停止（issue #051）
        assertTrue(refreshRingSpins(false, true, 80f, 80f))
        assertFalse(refreshRingSpins(false, true, 79f, 80f))
        assertTrue(refreshRingSpins(true, false, 80f, 80f))
        assertFalse(refreshRingSpins(false, false, 80f, 80f))
    }

    @Test fun 全宽顶栏使用折射可识别的直角形状() {
        // 场景：打开玻璃顶栏，折射应能读取角半径并完整覆盖状态栏（issue #052）
        val shape: androidx.compose.ui.graphics.Shape = cn.tonglu.app.ui.glass.MainHeaderLensShape
        assertTrue(shape is androidx.compose.foundation.shape.CornerBasedShape)
        assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(0.dp), shape)
    }

    @Test fun 快捷工具按图标原路进退() {
        // 场景：点空教室图标，外层卡片不覆盖已登记的图标坐标（issue #051）
        val tracker = LaunchOriginTracker { 0L }
        tracker.arm(ContainerOrigin(Rect(40f, 600f, 84f, 644f), 12f, LaunchSource(12f, androidx.compose.ui.graphics.Color.Blue)))
        val panel = ContainerOrigin(Rect(0f, 500f, 1080f, 800f), 24f, LaunchSource(24f, androidx.compose.ui.graphics.Color.White))
        openHomeShortcut(ToolDestination.Page.EmptyClassroom, tracker, panel) {
            assertEquals(Rect(40f, 600f, 84f, 644f), tracker.takeContainer()?.initial)
        }
    }

    @Test fun 普通二级页不能将触点当作缩放原点() {
        // 场景：普通菜单只记下了触点，打开全屏二级页时走水平切换（issue #051）
        val tracker = LaunchOriginTracker { 0L }
        tracker.touch(Offset(20f, 400f), Offset.Zero)
        val motion = OverlayMotionState(true, {}, false, CoroutineScope(Dispatchers.Unconfined))
        motion.captureOrigin(tracker, 96f, false, null, true)
        assertFalse(motion.container)
    }
}
