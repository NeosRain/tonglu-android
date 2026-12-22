package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.ai.AiAccountStore
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.coursebank.CourseImportJob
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
                SharedCourses(SessionStore.LOCAL_OWNER, listOf("高等数学", "遥感概论"), emptyMap(), opened) {}
            }
        }
        compose.onNodeWithText("遥感概论").performClick()
        compose.onNodeWithText("刷新").assertIsDisplayed()
        compose.onNode(hasText("遥感概论") and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }
}
