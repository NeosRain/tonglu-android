package cn.tonglu.app.ui.timetable

import androidx.compose.ui.graphics.Color
import cn.tonglu.app.data.theme.TimetableAppearance
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetablePaintTest {
    @Test fun `主题课表使用浅色整格`() {
        // 场景：默认课表使用白色面板，课程色呈低饱和浅色（四大板块配色）
        val paint = TimetablePaint(TimetableAppearance(), Color.White, legacy = true)
        val fill = paint.fill(Color(0xFF295824))
        assertEquals(Color(0xFFECF0EB), fill)
        assertEquals(Color.Black, paint.ink(Color.White, fill).color)
    }

    @Test fun `深色课程叠在面板上`() {
        // 场景：深色课表使用主题面板，课程以三成透明度整格着色（四大板块配色）
        val paint = TimetablePaint(TimetableAppearance(), Color.Black, legacy = true,
            headerSurface = Color(0xFF191919), dark = true)
        val fill = paint.fill(Color(0xFF295824))
        assertEquals(Color(0xFF1E2C1C), fill)
        assertEquals(Color.White, paint.ink(Color.Black, fill).color)
    }

    @Test
    fun `玻璃主题保留课程色`() {
        // 场景：浅色玻璃下展示两门课，整格填充分别保留各自课程色（#034）
        val paint = TimetablePaint(TimetableAppearance(), Color.White, courseGlass = Color(0x99FFFFFF))
        assertEquals(Color(0xC093AB90), paint.fill(Color(0xFF295824)))
        assertEquals(Color(0xC090A1C3), paint.fill(Color(0xFF244688)))
    }

    @Test
    fun `不透明度作用于课程色`() {
        // 场景：外观不透明度设为一半，合成后的填充只减半透明通道（#034）
        val paint = TimetablePaint(TimetableAppearance(opacity = 50), Color.White, courseGlass = Color(0x99FFFFFF))
        assertEquals(Color(0x6093AB90), paint.fill(Color(0xFF295824)))
    }

    @Test
    fun `玻璃主题不画竖条`() {
        // 场景：深色玻璃下，原竖条的课程色由整格填充呈现（#034）
        val paint = TimetablePaint(TimetableAppearance(), Color.Black, courseGlass = Color(0x94121621), dark = true)
        assertEquals(Color(0xCF224323), paint.fill(Color(0xFF295824)))
    }

    @Test
    fun `全屏课表保持彩色实底无竖条`() {
        // 场景：全屏课表没有玻璃底，移除竖条后仍保留课程原色（#034）
        val paint = TimetablePaint(TimetableAppearance(), Color.White)
        assertEquals(Color(0xFF295824), paint.fill(Color(0xFF295824)))
    }
}
