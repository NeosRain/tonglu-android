package cn.tonglu.app.ui.home

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.coursebank.ScheduleBank
import cn.tonglu.app.data.coursebank.bank115
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class StartCardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val clicks = mutableListOf<String>()
    private val actions = StartActions({ clicks += "学校" }, { clicks += "课表" }, { clicks += "登录" }, { clicks += "关闭" }, {})
    private fun found(vararg banks: Pair<String, Boolean>) =
        BankStep.Found(banks.map { (name, downloaded) -> ScheduleBank(name, bank115(name), downloaded, false) })

    private fun show(guide: StartGuide, canImport: Boolean = true) = compose.setContent {
        StartCardContent(guide, canImport, null, actions, { clicks += "重试" }, { clicks += "下载" })
    }

    @Test fun 选好学校后提示导入课表() {
        // 场景：新用户选完学校进首页，看到 1/3，学校打勾，点去导入（issue #115）
        show(StartGuide(school = true, timetable = false, banks = BankStep.Waiting))
        compose.onNodeWithText("1 / 3").assertIsDisplayed()
        compose.onNodeWithText("去选择").assertDoesNotExist()
        compose.onNodeWithText("有课表后自动帮你找").assertIsDisplayed()
        compose.onNodeWithText("去导入").performClick()
        assertEquals(listOf("课表"), clicks)
    }

    @Test fun 有课表后只剩题库一步() {
        // 场景：课表里 2 门课有题库，卡片只留这一条，点全部下载（issue #115）
        show(StartGuide(true, true, found("马原" to false, "毛概" to false)))
        compose.onNodeWithText("导入课表").assertDoesNotExist()
        compose.onNodeWithText("2 门课有题库").assertIsDisplayed()
        compose.onNodeWithText("马原、毛概").assertIsDisplayed()
        compose.onNodeWithText("全部下载").performClick()
        assertEquals(listOf("下载"), clicks)
    }

    @Test fun 没登录时最后一步先登录() {
        // 场景：没登录查不了题库，给出登录入口而不是报错（issue #115）
        show(StartGuide(true, true, BankStep.NeedLogin))
        compose.onNodeWithText("去登录").performClick()
        compose.onNodeWithContentDescription("关闭开始使用").performClick()
        assertEquals(listOf("登录", "关闭"), clicks)
    }

    @Test fun 三步都做完才算结束() {
        // 场景：题库下完，或这些课都没有题库，清单结束；查询失败、没登录都不算（issue #115）
        assertTrue(StartGuide(true, true, found("马原" to true)).finished)
        assertTrue(StartGuide(true, true, found()).finished)
        assertFalse(StartGuide(true, true, found("马原" to true, "毛概" to false)).finished)
        assertFalse(StartGuide(true, true, BankStep.Failed("没有网络")).finished)
        assertFalse(StartGuide(true, true, BankStep.NeedLogin).finished)
        assertFalse(StartGuide(false, true, found()).finished)
    }
}
