package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import cn.tonglu.app.ui.home.openHomeShortcut
import cn.tonglu.app.ui.tools.ToolDestination
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamCalendarOriginTest {
    @Test fun 从工具图标打开时以图标为来源() {
        // 场景：快捷工具图标已登记，打开考试日历时外层卡片不能覆盖图标（issue #032）
        val tracker = LaunchOriginTracker { 0L }
        val icon = LaunchSource(12f, Color.Blue)
        val widget = LaunchSource(24f, Color.White)
        tracker.arm(ContainerOrigin(Rect(40f, 600f, 84f, 644f), 12f, icon))
        val panel = ContainerOrigin(Rect(0f, 500f, 1080f, 800f), 24f, widget)
        var origin: ContainerOrigin? = null
        openHomeShortcut(ToolDestination.Page.Exams, tracker, panel) { origin = tracker.takeContainer() }
        assertEquals(Rect(40f, 600f, 84f, 644f), origin?.initial)
    }

    @Test fun 工具图标已移出屏幕时原地淡出() {
        // 场景：返回时取不到图标快照，考试日历保持当前大小并淡出（issue #033）
        val start = ContainerFrame(Rect(0f, 0f, 1080f, 2400f), 0f)
        val frame = containerExit(start, null, 0f, .5f, .5f, reduced = false, fadeIfMissing = true)
        assertEquals(Rect(0f, 0f, 1080f, 2400f), frame.bounds)
        assertEquals(.5f, frame.containerAlpha)
        assertEquals(1f, frame.contentAlpha)
    }
}
