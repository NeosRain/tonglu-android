package cn.tonglu.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableLongStateOf
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.school.TimetableStart
import cn.tonglu.app.data.school.timetableEmptyGuide
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.ui.glass.LocalGlassNavigationEnabled
import cn.tonglu.app.ui.glass.canUseNavigationGlass
import cn.tonglu.app.ui.home.TimetableEmptyPanel
import cn.tonglu.app.ui.timetable.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class EmptyTimetableGlassTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 空课表左上角显示日期() {
        // 场景：首页空课表跨过零点，日期跟着首页更新且不重复显示课表（empty-timetable-glass）
        val day = mutableLongStateOf(20811L)
        compose.setContent {
            CompactTimetableFrame(TimetableAppearance(), null, "课表", 1, 1, null,
                showWeeks = false, epochDay = day.longValue, actions = {}) {}
        }
        compose.onNodeWithText("周四 12月24日").assertIsDisplayed()
        compose.onNodeWithText("课表").assertDoesNotExist()
        compose.runOnIdle { day.longValue = 20812L }
        compose.onNodeWithText("周五 12月25日").assertIsDisplayed()
    }

    @Test fun 有课时显示周次() {
        // 场景：已导入课表，标题保留原周次文案（empty-timetable-glass）
        compose.setContent {
            CompactTimetableFrame(TimetableAppearance(), null, "第 8 周", 8, 8, null,
                epochDay = 20811L, actions = {}) {}
        }
        compose.onNodeWithText("第 8 周").assertIsDisplayed()
        compose.onNodeWithText("周四 12月24日").assertDoesNotExist()
    }

    @Test fun 空课表没有标题横带() {
        // 场景：空课表不铺横带，周次与星期行仍有横带（empty-timetable-glass）
        assertFalse(compactHeading(false, "第 8 周", 20811L).showScrim)
        assertTrue(compactHeading(true, "第 8 周", 20811L).showScrim)
    }

    @Test fun 浅色模式按底图亮度取浓度() {
        // 场景：浅色主题从暗图到亮图线性减淡，两端封顶（empty-timetable-glass）
        for ((light, expected) in listOf(0f to .58f, .1f to .58f, .25f to .47f, .4f to .36f, 1f to .36f))
            assertEquals(expected, emptyGlassAlpha(light, false), .0001f)
    }

    @Test fun 深色模式按底图亮度取浓度() {
        // 场景：深色主题从暗图到亮图线性加深，两端封顶（empty-timetable-glass）
        for ((light, expected) in listOf(0f to .40f, .1f to .40f, .3f to .53f, .5f to .66f, 1f to .66f))
            assertEquals(expected, emptyGlassAlpha(light, true), .0001f)
    }

    private fun photo() = TimetablePhoto(
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).asImageBitmap(), .25f,
    )

    @Test fun 不满足条件时用实色() {
        // 场景：照片、开关、系统或着色器任一不满足，卡片使用实色（empty-timetable-glass）
        val photo = photo()
        compose.setContent {
            val settings = TimetableAppearance(background = TimetableBackground.Photo)
            CompositionLocalProvider(LocalLiquidTabsEnabled provides true) {
                TimetableBackdrop(settings, null, AppColors.Surface) { assertNull(LocalTimetableGlass.current) }
            }
            CompositionLocalProvider(LocalLiquidTabsEnabled provides false) {
                TimetableBackdrop(settings, photo, AppColors.Surface) { assertNull(LocalTimetableGlass.current) }
            }
        }
        assertFalse(canUseNavigationGlass(true, 32, true) { true })
        assertFalse(canUseNavigationGlass(true, 33, true) { false })
        assertTrue(canUseNavigationGlass(true, 33, true) { true })
    }

    @Test fun 只设课表背景没设全局壁纸也用玻璃() {
        // 场景：只给课表设了背景图，没设全局壁纸，空课表卡片仍是液态玻璃（empty-timetable-glass，beta.7 模拟器走查发现）
        val photo = photo()
        compose.setContent {
            CompositionLocalProvider(LocalGlassNavigationEnabled provides false, LocalLiquidTabsEnabled provides true) {
                TimetableBackdrop(TimetableAppearance(background = TimetableBackground.Photo), photo, AppColors.Surface) {
                    assertNotNull(LocalTimetableGlass.current)
                }
            }
        }
    }

    @Test fun 没有横带时深色背景上的标题用白字() {
        // 场景：浅色主题、空课表、深色背景图，没有浅色横带垫底，「成绩」用白字（empty-timetable-glass，beta.7 模拟器走查发现）
        fun ink(scrim: Boolean) = TimetablePaint(TimetableAppearance(background = TimetableBackground.Photo),
            background = Color(0xFF402050), headerSurface = Color.White, headerScrim = scrim)
            .headingInk(Color(0xFF18211B)).color
        assertEquals(Color.White, ink(scrim = false))
        assertEquals(Color.Black, ink(scrim = true))
    }

    @Test fun 玻璃面板上的按钮可用() {
        // 场景：照片背景下依次点击三个入口和更多菜单，触发对应操作（empty-timetable-glass）
        val starts = mutableListOf<TimetableStart>()
        var periods = false
        val photo = photo()
        compose.setContent {
            CompositionLocalProvider(LocalLiquidTabsEnabled provides true) {
                CompactTimetableFrame(TimetableAppearance(background = TimetableBackground.Photo), photo,
                    "课表", 1, 1, null, showWeeks = false, actions = {
                        TimetableActions(onSetTermStart = {}, onEditPeriods = { periods = true }, compact = true)
                    }) {
                    assertNotNull(LocalTimetableGlass.current)
                    TimetableEmptyPanel(null.timetableEmptyGuide()) { starts.add(it) }
                }
            }
        }
        compose.onNodeWithText("选择学校").performClick()
        compose.onNodeWithText("手动添加").performClick()
        compose.onNodeWithText("从其他课表导入").performClick()
        assertEquals(listOf(TimetableStart.PICK_SCHOOL, TimetableStart.MANUAL, TimetableStart.FILE), starts)
        compose.onNodeWithContentDescription("课表设置与操作").assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp).performClick()
        compose.onNodeWithText("查看作息").performClick()
        compose.runOnIdle { assertTrue(periods) }
    }
}
