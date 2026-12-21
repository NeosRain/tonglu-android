package cn.tonglu.app.ui.learning

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class CourseImportScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `没配AI只能去配置`() {
        // 场景：没配我的 AI，打开导入题库，只看到「请先配置我的 AI」，没有选择文件
        compose.setContent { ImportPicker(ready = false, running = false, pick = {}, configure = {}) }
        compose.onNodeWithText("请先配置我的 AI").assertIsDisplayed()
        compose.onAllNodesWithText("选择文件").assertCountEquals(0)
    }

    @Test fun `只有一个选择文件按钮`() {
        // 场景：配好 AI，页面只有一个选择文件按钮，没有 PDF、图片、粘贴、CSV 入口
        compose.setContent { ImportPicker(ready = true, running = false, pick = {}, configure = {}) }
        compose.onAllNodesWithText("选择文件").assertCountEquals(1)
        listOf("选择 PDF", "多选图片", "粘贴资料文本", "导入 CSV", "下载模板").forEach {
            compose.onAllNodesWithText(it).assertCountEquals(0)
        }
    }
}
