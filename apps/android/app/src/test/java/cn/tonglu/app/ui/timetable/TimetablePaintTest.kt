package cn.tonglu.app.ui.timetable

import androidx.compose.ui.graphics.Color
import cn.tonglu.app.data.theme.TimetableAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimetablePaintTest {
    @Test
    fun `首页玻璃课程格带课程色竖条`() {
        // 场景：首页课程格使用半透明玻璃底，竖条仍显示不透明的课程原色（issue #031）
        val paint = TimetablePaint(TimetableAppearance(), Color.White, courseGlass = Color(0x99FFFFFF))
        assertEquals(Color(0xFF295824), paint.accentBar(Color(0xFF295824)))
        assertEquals(Color(0x99FFFFFF), paint.fill(Color(0xFF295824)))
    }

    @Test
    fun `全屏课表保持彩色实底无竖条`() {
        // 场景：全屏课表没有玻璃底，课程格保持课程原色且不画竖条（issue #031）
        val paint = TimetablePaint(TimetableAppearance(), Color.White)
        assertNull(paint.accentBar(Color(0xFF295824)))
        assertEquals(Color(0xFF295824), paint.fill(Color(0xFF295824)))
    }
}
