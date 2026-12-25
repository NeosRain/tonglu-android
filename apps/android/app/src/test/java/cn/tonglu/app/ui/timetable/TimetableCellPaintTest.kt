package cn.tonglu.app.ui.timetable

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.data.theme.TimetableCellStyle
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalLiquidTabsEnabled
import cn.tonglu.app.ui.courseFallbackColor
import cn.tonglu.app.ui.coursePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class TimetableCellPaintTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `格线款式的课程名在浅色和深色主题下都看得清`() {
        // 场景：格线款式自动取同色文字，浅色与深色主题下全部课程配色和兜底色对比度都不低于 4.5（issue #174）
        val colors = coursePalette + (0..720).map { courseFallbackColor(it) }
        for (dark in listOf(false, true)) {
            val background = if (dark) Color.Black else Color.White
            val paint = TimetablePaint(
                TimetableAppearance(style = TimetableCellStyle.Lined),
                background = background, dark = dark,
            )
            for (original in colors) {
                val fill = paint.fill(original)
                val ink = paint.ink(original, fill)
                val ratio = contrast(ink.color, ink.backing.compositeOver(fill.compositeOver(background)))
                assertTrue("dark=$dark original=$original ink=${ink.color} fill=$fill ratio=$ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun `四种款式深浅拉到最低和最高文字都看得清`() {
        // 场景：四种格子款式分别把深浅拉到可调范围两端，在浅色与深色主题下自动文字对比度都达到 4.5（issue #174）
        val colors = coursePalette + (0..720).map { courseFallbackColor(it) }
        for (style in TimetableCellStyle.entries) {
            for (depth in listOf(style.depthRange.first, style.depthRange.last)) {
                for (dark in listOf(false, true)) {
                    val background = if (dark) Color.Black else Color.White
                    val courseGlass = when {
                        style != TimetableCellStyle.Glass -> null
                        dark -> Color(0x94121621)
                        else -> Color(0x9EFFFFFF)
                    }
                    val paint = TimetablePaint(
                        TimetableAppearance(style = style, depth = depth, background = TimetableBackground.Theme),
                        background = background, courseGlass = courseGlass, dark = dark,
                    )
                    for (original in colors) {
                        val fill = paint.fill(original)
                        val ink = paint.ink(original, fill)
                        val backdrop = ink.backing.compositeOver(fill.compositeOver(background))
                        val ratio = contrast(ink.color, backdrop)
                        assertTrue(
                            "style=$style depth=$depth dark=$dark original=$original ink=${ink.color} fill=$fill ratio=$ratio",
                            ratio >= 4.5f,
                        )
                    }
                }
            }
        }
    }

    @Test fun `玻璃款式有背景图时仍是液态玻璃`() {
        // 场景：课表设置背景图并选择玻璃款式时仍提供液态玻璃上下文，其他款式不创建玻璃层（issue #174）
        val photo = TimetablePhoto(
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).asImageBitmap(), .25f,
        )
        compose.setContent {
            CompositionLocalProvider(LocalLiquidTabsEnabled provides true) {
                TimetableBackdrop(
                    TimetableAppearance(background = TimetableBackground.Photo, style = TimetableCellStyle.Glass),
                    photo, AppColors.Surface,
                ) {
                    assertNotNull(LocalTimetableGlass.current)
                    assertTrue(LocalTimetablePaint.current!!.glassTiles)
                    TimetableBackdrop(
                        TimetableAppearance(background = TimetableBackground.Photo, style = TimetableCellStyle.Lined),
                        photo, AppColors.Surface,
                    ) {
                        assertNull(LocalTimetableGlass.current)
                        assertFalse(LocalTimetablePaint.current!!.glassTiles)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun `深浅调大后底色更接近课程色`() {
        // 场景：同一课程色把深浅从 8% 调到 60%，底色的合成值更接近课程色且更暗（issue #174）
        val course = Color(0xFF1971C2)
        val background = Color.White
        val light = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Lined, depth = 8), background).fill(course)
        val deep = TimetablePaint(TimetableAppearance(style = TimetableCellStyle.Lined, depth = 60), background).fill(course)
        assertEquals(0xFFEDF4FA.toInt(), light.toArgb())
        assertEquals(0xFF75AADA.toInt(), deep.toArgb())
        assertTrue(deep.luminance() < light.luminance())
        assertTrue(distance(deep, course) < distance(light, course))
    }

    @Test fun `格子高度变大时后面的节次跟着下移`() {
        // 场景：格子高度从默认 56dp 调到 88dp，紧凑与全屏网格里后面的节次行整体下移（issue #174）
        assertEquals(56, timetableRowHeight(56, expanded = false))
        assertEquals(76, timetableRowHeight(56, expanded = true))
        assertEquals(88, timetableRowHeight(88, expanded = false))
        assertEquals(108, timetableRowHeight(88, expanded = true))
        val breaks = emptyList<TimetableBreak>()
        assertEquals(224f, periodTop(5, timetableRowHeight(56, expanded = false).toFloat(), breaks, 22f), 0f)
        assertEquals(352f, periodTop(5, timetableRowHeight(88, expanded = false).toFloat(), breaks, 22f), 0f)
        assertEquals(304f, periodTop(5, timetableRowHeight(56, expanded = true).toFloat(), breaks, 22f), 0f)
        assertEquals(432f, periodTop(5, timetableRowHeight(88, expanded = true).toFloat(), breaks, 22f), 0f)
    }

    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
    }

    private fun distance(a: Color, b: Color): Float =
        abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)
}
