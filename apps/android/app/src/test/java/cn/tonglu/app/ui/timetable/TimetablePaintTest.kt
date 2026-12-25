package cn.tonglu.app.ui.timetable

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.data.theme.TimetableCellStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetablePaintTest {
    @Test fun `默认格线款式使用浅底色同色字`() {
        // 场景：默认格线款式在浅色面板上以 16% 课程色合成浅底，并自动使用深色同色字（issue #174）
        val paint = TimetablePaint(TimetableAppearance(), Color.White)
        val original = Color(0xFF295824)
        val fill = paint.fill(original)
        assertEquals(0xFFDDE4DC.toInt(), fill.toArgb())
        assertEquals(original, paint.ink(original, fill).color)
    }

    @Test fun `格线和色条款式不受背景图颜色影响`() {
        // 场景：选了彩色背景图后，格线和色条的浅底仍和没有背景图时一样，不能混成灰色分不清课程（issue #174）
        for (style in listOf(TimetableCellStyle.Lined, TimetableCellStyle.Bar)) {
            val paint = TimetablePaint(TimetableAppearance(style = style, depth = 16), Color(0xFF6B2060), headerSurface = Color.White)
            assertEquals(0xFFDDE4DC.toInt(), paint.fill(Color(0xFF295824)).toArgb())
        }
    }

    @Test fun `实色款式按深浅决定课程色不透明度`() {
        // 场景：实色款式深浅为 50% 时保留课程色但只铺一半不透明度（issue #174）
        val original = Color(0xFF295824)
        val paint = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Solid, depth = 50), Color.White)
        assertEquals(0x80295824.toInt(), paint.fill(original).toArgb())
    }

    @Test
    fun `玻璃款式有背景图时按深浅叠在液态玻璃上`() {
        // 场景：浅色玻璃下深浅 38% 时，两门课的整格填充保留同一套液态玻璃透感（issue #174）
        val paint = TimetablePaint(
            TimetableAppearance(style = TimetableCellStyle.Glass, background = TimetableBackground.Photo, depth = 38),
            Color.White, courseGlass = Color(0x99FFFFFF),
        )
        assertEquals(0xC093AB90.toInt(), paint.fill(Color(0xFF295824)).toArgb())
        assertEquals(0xC090A1C3.toInt(), paint.fill(Color(0xFF244688)).toArgb())
    }

    @Test
    fun `玻璃款式无背景图时默认九个百分点`() {
        // 场景：玻璃款式没有背景图时默认以 9% 课程色显示（issue #174）
        val paint = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Glass), Color.White)
        val fill = paint.fill(Color(0xFF295824))
        assertEquals(.09f, fill.alpha, .001f)
        assertEquals(9, paint.depth)
    }

    @Test
    fun `深色主题下玻璃款式自动加深一档`() {
        // 场景：深色主题下用默认深浅，有没有背景图都要和改版前差不多亮，不能淡得看不见（issue #174）
        val plain = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Glass, depth = 9), Color.Black, dark = true)
        assertEquals(.3175f, plain.fill(Color(0xFF295824)).alpha, .003f)
        val paint = TimetablePaint(
            TimetableAppearance(style = TimetableCellStyle.Glass, depth = 38),
            Color.Black, courseGlass = Color(0x94121621), dark = true,
        )
        assertEquals(0xCD214223.toInt(), paint.fill(Color(0xFF295824)).toArgb())
    }

    @Test
    fun `全屏课表同样使用玻璃款式深浅`() {
        // 场景：全屏课表没有背景图，玻璃款式按 9% 透明课程色叠在画布上（issue #174）
        val paint = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Glass, depth = 9), Color.White)
        val fill = paint.fill(Color(0xFF295824))
        assertEquals(.09f, fill.alpha, .001f)
        assertEquals(0xFFECF0EB.toInt(), fill.compositeOver(Color.White).toArgb())
    }
}
