package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.school.SchoolInfo
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class ScheduleBankCardTest {
    @get:Rule val compose = createComposeRule()
    private val names = listOf("数学", "英语", "物理", "地理")

    private fun show(courses: List<String>, saved: Set<String> = emptySet(), school: String? = null,
                     download: suspend (CourseBankInfo, String?) -> Unit = { _, _ -> }) {
        val banks = scheduleBanks(courses, courses.map(::bank115)) {
            if (it in saved) setOf("other-version") else emptySet()
        }
        compose.setContent { ScheduleBankCard(banks.rows, school, {}, {}, download) }
    }

    @Test fun 一门失败不影响其他并且只重试失败的() {
        // 场景：第二门失败，另两门下好，重试只补第二门（issue #115）
        var offline = true
        show(names.take(3)) { bank, _ ->
            if ((bank.id == "英语") == offline) error("下载失败")
        }
        compose.onNodeWithText("一键下载 3 门").performClick()
        compose.onAllNodesWithText("✓ 已下载").assertCountEquals(2)
        compose.onNodeWithText("1 门没下成 · 英语", substring = true).assertExists()
        offline = false
        compose.onNodeWithText("重试").performClick()
        compose.onNodeWithText("课表上的题库都下好了").assertExists()
    }

    @Test fun 下载时逐门更新且不能重复点击() {
        // 场景：第二门仍在下载，第一门标为已下载且按钮禁用（issue #115）
        val resume = CompletableDeferred<Unit>()
        show(names.take(3)) { bank, _ -> if (bank.id == "英语") resume.await() }
        compose.onNodeWithText("一键下载 3 门").performClick()
        compose.onNodeWithText("正在下载 2/3").assertIsNotEnabled()
        compose.onNodeWithText("✓ 已下载").assertExists()
        resume.complete(Unit)
        compose.onNodeWithText("课表上的题库都下好了").assertExists()
    }

    @Test fun 下过一门后按钮写其余几门() {
        // 场景：四门已有一门的其他版本，只提示下载其余三门（issue #115）
        show(names, setOf("数学"))
        compose.onNodeWithText("同学分享 · 共 48 题").assertExists()
        compose.onNodeWithText("一键下载其余 3 门").assertIsEnabled()
    }

    @Test fun 全部下完不再显示按钮() {
        // 场景：课表题库均已下载，只显示完成提示（issue #115）
        show(names, names.toSet())
        compose.onNodeWithText("课表上的题库都下好了").assertExists()
        compose.onNodeWithText("一键下载", substring = true).assertDoesNotExist()
    }

    @Test fun 没有课表时直接列本校题库() {
        // 场景：没有课表时进入导入页，只列本校课程（issue #115）
        val api = courseListApi("遥感概论")
        compose.setContent { CourseBankEntry("student-115", api, "Bearer x") {} }
        compose.waitUntil(5000) { compose.onAllNodesWithText("遥感概论").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("你的课表", substring = true).assertDoesNotExist()
    }

    @Test fun 文件导入排在全校分享前面() {
        // 场景：打开导入题库，文件导入紧跟课表推荐，不会被长长的课程列表挤到底部（issue #115）
        val api = courseListApi("遥感概论")
        compose.setContent { CourseBankEntry("student-115", api, "Bearer x", { androidx.compose.material3.Text("选择文件导入") }) {} }
        val file = compose.onNodeWithText("选择文件导入").fetchSemanticsNode().boundsInRoot.bottom
        val share = compose.onNodeWithText("从全校分享导入").fetchSemanticsNode().boundsInRoot.top
        org.junit.Assert.assertTrue(file <= share)
    }

    @Test fun 访客也能一键下载() {
        // 场景：扫码后以访客学校下载，成功后标为已下载（issue #115）
        val access = guestAccess(SchoolInfo("school-115", "辽东学院", "丹东"), CampusScan("school-115", 1L))
        show(listOf("数学"), school = access.schoolId) { _, school -> check(school == "school-115") }
        compose.onNodeWithText("一键下载 1 门").performClick()
        compose.onNodeWithText("✓ 已下载").assertExists()
    }
}
