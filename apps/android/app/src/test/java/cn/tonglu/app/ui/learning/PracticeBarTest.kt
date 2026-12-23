package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import cn.tonglu.app.ui.LocalLiquidTabsEnabled
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class PracticeBarTest {
    @get:Rule val compose = createComposeRule()

    private var action = ""
    private fun open(start: Int = 0, saving: Boolean = false, glass: Boolean = false) {
        compose.setContent {
            val page = remember { mutableIntStateOf(start) }
            CompositionLocalProvider(LocalLiquidTabsEnabled provides glass) {
                PracticeBar(page.intValue, 3, saving, rememberLayerBackdrop(),
                    previous = { page.intValue-- }, list = { action = "列表" },
                    next = { page.intValue++ }, finish = { action = "总结" })
            }
        }
    }

    @Test fun 第一题不能再往前且三格动作正确() {
        // 场景：第一题禁止上一题，点中间打开列表，点下一题翻页（issue #111）
        open()
        compose.onNodeWithText("上一题").assertIsNotEnabled()
        compose.onNodeWithText("1/3").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals("列表", action) }
        compose.onNodeWithText("下一题").performClick()
        compose.onNodeWithText("2/3").assertIsDisplayed()
    }

    @Test fun 最后一题右格是总结() {
        // 场景：到最后一题，右格显示总结并能结束本轮（issue #111）
        open(2)
        compose.onNodeWithText("总结").performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals("总结", action) }
    }

    @Test fun 点左右后选中胶囊仍在中间() {
        // 场景：先向后再向前翻题，选中项始终是题号（issue #111）
        open(glass = true)
        compose.onNodeWithText("下一题").performClick()
        compose.onNodeWithText("2/3").assertIsSelected()
        compose.onNodeWithText("上一题").performClick()
        compose.onNodeWithText("1/3").assertIsSelected()
    }

    @Test fun 保存时三格都禁用() {
        // 场景：最后一题保存中，上一题、题目列表和总结均不可点（issue #111）
        open(2, saving = true)
        listOf("上一题", "3/3", "总结").forEach { compose.onNodeWithText(it).assertIsNotEnabled() }
    }

    @Test fun 玻璃底栏点中间题号能打开题目列表() {
        // 场景：浅色玻璃底栏，手指点中间的题号，应该打开题目列表（issue #123）
        open(1, glass = true)
        compose.onNodeWithText("2/3").performTouchInput { click() }
        compose.runOnIdle { org.junit.Assert.assertEquals("列表", action) }
    }
}
