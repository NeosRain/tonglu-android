package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import cn.tonglu.app.data.coursebank.CourseBank
import cn.tonglu.app.data.coursebank.CourseBankInfo
import cn.tonglu.app.data.coursebank.CourseQuestion
import cn.tonglu.app.data.coursebank.SavedBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class QuizBankPickTest {
    @get:Rule val compose = createComposeRule()

    private fun info(id: String, course: String, title: String) = CourseBankInfo(
        id, course, title, null, 1, 1, mapOf("judge" to 1), "", 0, 0, null, mine = true, starred = false,
    )

    private fun saved(id: String, course: String, title: String) = SavedBank(
        info(id, course, title),
        CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true))),
    )

    @Test fun `课程名和题库名相同时只显示一次`() {
        // 场景：题库的课程名和题库名相同，条目只显示一次课程名（issue #143）
        compose.setContent {
            BankRow(info("b1", "区域分析与规划", "区域分析与规划"), null, true, false) {}
        }
        compose.onNodeWithText("区域分析与规划").assertIsDisplayed()
        compose.onNodeWithText("区域分析与规划 · 区域分析与规划").assertDoesNotExist()
    }

    @Test fun `名称不同时都显示`() {
        // 场景：题库的课程名和题库名不同，条目显示课程名和题库名（issue #143）
        compose.setContent {
            BankRow(info("b1", "遥感概论", "期末练习"), null, true, false) {}
        }
        compose.onNodeWithText("遥感概论 · 期末练习").assertIsDisplayed()
    }

    @Test fun `点已下载题库的名称进入练习`() {
        // 场景：已下载题库的整行可点，点名称也能进入练习（issue #143）
        var clicks = 0
        compose.setContent {
            BankRow(info("b1", "遥感概论", "期末练习"), null, true, false) { clicks++ }
        }
        compose.onNodeWithText("遥感概论 · 期末练习").performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun `点未下载题库的名称不下载`() {
        // 场景：未下载题库只有右侧下载按钮生效，点名称不触发下载（issue #143）
        var clicks = 0
        compose.setContent {
            BankRow(info("b1", "遥感概论", "期末练习"), null, false, false) { clicks++ }
        }
        compose.onNodeWithText("遥感概论 · 期末练习").performTouchInput { click() }
        compose.runOnIdle { assertEquals(0, clicks) }
        compose.onNodeWithText("下载").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test fun `多份题库点一下就开始`() {
        // 场景：有多份题库时点题库那一行立即开始，不再需要单选后再点「开始」（issue #144）
        val banks = listOf(
            saved("a", "遥感概论", "期末练习"),
            saved("b", "区域分析与规划", "模拟卷"),
        )
        var started: String? = null
        compose.setContent {
            PickBank(StudyMode.Practice, banks, {}, {}) { started = it.info.id }
        }
        compose.onNodeWithText("遥感概论 · 期末练习").performClick()
        compose.runOnIdle { assertEquals("a", started) }
        compose.onNodeWithText("开始").assertDoesNotExist()
        compose.onNodeWithText("取消").assertIsDisplayed()
    }

    @Test fun `只有一份题库时不弹选择`() {
        // 场景：只有一份题库时点刷题方式直接进入，不弹题库选择（issue #144）
        val one = saved("a", "遥感概论", "期末练习")
        var picked = 0
        var started: String? = null
        startQuizMode(listOf(one), { picked++ }) { started = it.info.id }
        assertEquals(0, picked)
        assertEquals("a", started)

        started = null
        startQuizMode(listOf(one, saved("b", "区域分析与规划", "模拟卷")), { picked++ }) { started = it.info.id }
        assertEquals(1, picked)
        assertNull(started)
    }
}
