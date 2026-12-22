package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.coursebank.CourseBankApi
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.coursebank.CourseCount
import cn.tonglu.app.data.coursebank.CourseImportJob
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolNavigation
import cn.tonglu.app.ui.school.SchoolVisitorBanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class CourseImportEntryTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 导入页同时有文件和全校分享两个入口() {
        // 场景：没配我的 AI，打开导入页，文件与全校分享同时可见（issue #110）
        val store = CourseBankStore(ApplicationProvider.getApplicationContext(), SessionStore.LOCAL_OWNER)
        // 导入结果和 AI 配置都有进程级缓存，别的测试会留下内容。
        CourseImportJob.clear(SessionStore.LOCAL_OWNER)
        AiAccountStore.forgetMemory()
        compose.setContent { CourseImport(store, {}, {}) {} }
        compose.onNodeWithText("选择文件导入").assertIsDisplayed()
        compose.onNodeWithText("请先配置我的 AI").assertIsDisplayed()
        compose.onNodeWithText("从全校分享导入").assertIsDisplayed()
    }

    @Test fun 从全校分享点课程进入该课题库() {
        // 场景：全校分享列出两门课程，点第二门，打开对应课程题库（issue #110）
        compose.setContent {
            val opened = remember { mutableStateOf<String?>(null) }
            Column {
                SharedCourses("student", listOf("高等数学", "遥感概论"), emptyMap(), opened) {}
            }
        }
        compose.onNodeWithText("遥感概论").performClick()
        compose.onNodeWithText("刷新").assertIsDisplayed()
        compose.onNode(hasText("遥感概论") and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }

    @Test fun 课表还没存完时也列出本校有题库的课() {
        // 场景：刚扫完码、本机还没有课表，打开全校分享，直接看到本校有题库的课（issue #120）
        val api = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CourseBankApi::class.java)) { _, method, _ ->
            check(method.name == "bankCourses")
            listOf(CourseCount("遥感概论", 1))
        } as CourseBankApi
        compose.setContent { CourseBankEntry("student-120", api, "Bearer x") {} }
        // 课表在 IO 线程读库，等列表出来再断言。
        compose.waitUntil(5000) { compose.onAllNodesWithText("遥感概论").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("遥感概论").assertIsDisplayed()
    }

    @Test fun 有题库的课排在课表其他课前面() {
        // 场景：课表有三门课，只有一门有题库，另有一门课表外的题库，有题库的都在前（issue #120）
        assertEquals(listOf("遥感概论", "城市地理学", "英语", "体育"),
            sharedCourseNames(listOf("英语", "遥感概论", "体育"), listOf("城市地理学", "遥感概论")))
    }

    @Test fun 没有本校的访客不提示在逛别校() {
        // 场景：未登录选了学校，不显示逛别校横幅（issue #120）
        val prefs = ApplicationProvider.getApplicationContext<android.app.Application>().getSharedPreferences("banner", 0)
        val nav = SchoolNavigation(prefs, "@local")
        nav.visit(SchoolInfo("a", "辽东学院", "丹东"))
        compose.setContent { CompositionLocalProvider(LocalSchoolNavigation provides nav) { SchoolVisitorBanner() } }
        compose.onNodeWithText("正在逛别的学校", substring = true).assertDoesNotExist()
    }

    @Test fun 没扫码的访客点进课程看到扫码和登录两个入口() {
        // 场景：未登录、选了支持扫码的学校但没扫过码，点进课程，看到扫码和登录，点扫码发起教务导入（issue #116）
        val prefs = ApplicationProvider.getApplicationContext<android.app.Application>().getSharedPreferences("entry-scan", 0)
        val nav = SchoolNavigation(prefs, "@local")
        nav.visit(SchoolInfo("a", "辽东学院", "丹东"))
        compose.setContent {
            CompositionLocalProvider(LocalSchoolNavigation provides nav) {
                CourseBankScreen(SessionStore.LOCAL_OWNER, "遥感概论", {}) {}
            }
        }
        compose.onNodeWithText("刷新").assertDoesNotExist()
        compose.onNodeWithText("去登录").assertIsDisplayed()
        compose.onNodeWithText("企业微信扫码，免注册使用").performClick()
        compose.runOnIdle { assertTrue(nav.requestScan) }
    }
}
