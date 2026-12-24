package cn.tonglu.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.tonglu.app.data.ParsedCourse
import cn.tonglu.app.data.schedule.courseCount
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolNavigation
import org.junit.After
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
class ScheduleImportHomeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun clearGuard() = OverlayDismissGuard.reset()

    private fun button(text: String) = compose.onNodeWithText(text).assertHasClickAction()
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    private fun choices(school: SchoolInfo?, select: () -> Unit = {}, scan: () -> Unit = {},
                        open: (String, String, String?) -> Unit = { _, _, _ -> }) {
        compose.setContent {
            ScheduleImportChoices(school, scheduleImportOptions(school, select), scan, open, {}, {}, false)
        }
    }

    @Test fun 辽东学院点主按钮进入扫码导入() {
        // 场景：辽东学院同学点主按钮，进入扫码导入（issue #118）
        var scanned = false
        choices(SchoolInfo("a", "辽东学院", "丹东"), scan = { scanned = true })
        compose.onNodeWithText("辽东学院").assertIsDisplayed()
        button("企业微信扫码导入").performClick()
        compose.runOnIdle { assertTrue(scanned) }
    }

    @Test fun 自动导入成功后留在页面显示门数并能去看课表() {
        // 场景：登录过教务，导入几秒就完成，导入页显示共几门课，点去看课表离开（issue #119）
        var viewed = false
        val school = SchoolInfo("a", "辽东学院", "丹东")
        compose.setContent {
            ScheduleImportChoices(school, scheduleImportOptions(school) {}, {}, { _, _, _ -> }, {}, {}, false,
                imported = 9, afterImport = { viewed = true })
        }
        compose.onNodeWithText("课表已更新").assertIsDisplayed()
        compose.onNodeWithText("共 9 门课").assertIsDisplayed()
        button("去看课表").performClick()
        compose.runOnIdle { assertTrue(viewed) }
        button("企业微信扫码导入").assertIsDisplayed()
    }

    @Test fun 同一门课多个时段只算一门() {
        // 场景：高数一周两次、英语一次，导入后显示 2 门课而不是 3（issue #119）
        fun slot(name: String, day: Int) = ParsedCourse(name = name, teacher = null, location = null, weekday = day, startPeriod = 1, endPeriod = 2)
        assertEquals(2, listOf(slot("高等数学", 1), slot("高等数学 ", 3), slot("英语", 2)).courseCount())
    }

    @Test fun 没选学校时主按钮打开选校() {
        // 场景：尚未选校，点选择学校，打开选校入口（issue #118）
        var selected = false
        choices(null, select = { selected = true })
        button("选择学校").performClick()
        compose.runOnIdle { assertTrue(selected) }
    }

    @Test fun 别校主按钮打开本校教务且没有辽东入口() {
        // 场景：其他已适配学校点主按钮，使用该校地址和系统，不显示辽东入口（issue #118）
        var opened = emptyList<String?>()
        choices(SchoolInfo("b", "其他大学", "沈阳", features = listOf("jw"),
            jwUrl = "https://jw.example.edu/", jwSystem = "URP"),
            open = { url, title, system -> opened = listOf(url, title, system) })
        compose.onNodeWithText("辽东学院").assertDoesNotExist()
        compose.onNodeWithText("企业微信扫码导入").assertDoesNotExist()
        button("其他学校教务")
        button("打开教务").performClick()
        compose.runOnIdle { assertEquals(listOf("https://jw.example.edu/", "其他大学", "URP"), opened) }
    }

    @Test fun 目录里的学校不用等后台开通就能打开教务() {
        // 场景：沈阳科技学院后台没填教务，点打开教务，用内置入口，并提醒网站没有加密
        var opened = emptyList<String?>()
        choices(SchoolInfo("d", "沈阳科技学院", "沈阳", features = emptyList()),
            open = { url, title, system -> opened = listOf(url, title, system) })
        compose.onNodeWithText("别在公共 Wi‑Fi 下登录", substring = true).assertIsDisplayed()
        button("打开教务").performClick()
        compose.runOnIdle {
            assertEquals(listOf("http://jwxt.syist.edu.cn:30334/jwapp/sys/emaphome/portal/index.do", "沈阳科技学院", "UNKNOWN"), opened)
        }
    }

    @Test fun 未适配学校只保留文件与备份入口() {
        // 场景：选了未适配学校，无主卡片，其他课表导入仍可点（issue #118）
        choices(SchoolInfo("c", "其他大学", "沈阳"))
        compose.onNodeWithText("其他大学").assertDoesNotExist()
        compose.onNodeWithText("选择学校").assertDoesNotExist()
        compose.onNodeWithText("其他学校教务").assertDoesNotExist()
        button("从其他课表导入").assertIsEnabled()
    }

    private fun screen(school: SchoolInfo? = null, startWithFile: Boolean = false, close: () -> Unit = {}) {
        val nav = SchoolNavigation(compose.activity.getSharedPreferences("import-home", 0), "@local")
        if (school != null) nav.visit(school)
        compose.setContent {
            CompositionLocalProvider(LocalSchoolNavigation provides nav) {
                ScheduleImportScreen(close, { _, _, _ -> }, { _, _, _ -> }, startWithFile = startWithFile)
            }
        }
    }

    @Test fun 文件页顶栏和系统返回都回到导入首页() {
        // 场景：从首页进入文件页，分别使用顶栏与系统返回，都不关闭导入层（issue #118）
        var closed = false
        screen { closed = true }
        button("从其他课表导入").performClick()
        button("选择课表文件").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        button("从其他课表导入").performClick()
        button("选择课表文件").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("选择课表文件").assertDoesNotExist()
        button("从其他课表导入").assertIsDisplayed()
        compose.runOnIdle { assertFalse(closed) }
    }

    private fun pasteExample() {
        button("从其他课表导入").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(
            """{"tongluExample":true,"courses":[{"name":"数学","day":1,"weeks":[1],"startSection":1,"endSection":2}]}"""
        )
        button("解析并预览").performClick()
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("导入预览 · 1 条课程").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun 粘贴示例课表后预览和确认留在文件页() {
        // 场景：文件页粘贴示例并解析，显示示例确认按钮，返回首页不带出预览（issue #118）
        screen()
        pasteExample()
        button("导入示例课表（1条）").assertIsDisplayed()
        compose.onNodeWithText("从其他课表导入").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        button("从其他课表导入").assertIsDisplayed()
        compose.onNodeWithText("导入预览 · 1 条课程").assertDoesNotExist()
    }

    @Test fun 其他学校地址报错不带出文件预览() {
        // 场景：有文件预览时到其他学校页提交空地址，错误留在教务页，预览仍在文件页（issue #118）
        screen(SchoolInfo("b", "其他大学", "沈阳", features = listOf("jw")))
        pasteExample()
        compose.onNodeWithContentDescription("返回").performClick()
        button("其他学校教务").performClick()
        button("打开学校教务").performClick()
        val error = "请填写学校官方教务的 HTTPS 地址，不要在地址里填写账号密码"
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithText("导入预览 · 1 条课程").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        button("从其他课表导入").performClick()
        compose.onNodeWithText(error).assertDoesNotExist()
        button("导入示例课表（1条）").assertIsDisplayed()
    }

    @Test fun 从首页点其他课表直接进选文件页() {
        // 场景：首页空课表点从其他课表导入，直接看到支持哪些软件和选择文件按钮（issue #128）
        screen(startWithFile = true)
        button("选择课表文件").assertIsDisplayed()
        compose.onNodeWithText("WakeUp 课程表", substring = true).assertIsDisplayed()
        compose.onNodeWithText("拾光课程表", substring = true).assertIsDisplayed()
    }
}
