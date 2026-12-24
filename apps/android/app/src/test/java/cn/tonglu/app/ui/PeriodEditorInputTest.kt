package cn.tonglu.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-mdpi", application = android.app.Application::class)
class PeriodEditorInputTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 逐个按数字键输入的时间不会错位() {
        // 场景：在作息里清空一个时间，依次按 0、8、0、5，得到 08:05（issue #165）
        var value by mutableStateOf("08:00")
        compose.setContent { TimeField(value) { value = it } }
        val field = compose.onNode(hasSetTextAction())
        field.performTextClearance()
        listOf("0", "8", "0", "5").forEach { field.performTextInput(it) }
        compose.runOnIdle { assertEquals("08:05", value) }
    }

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h420dp-mdpi")
    fun 键盘弹出后保存按钮仍完整() {
        // 场景：编辑作息时键盘弹出，可用高度只剩一半，保存按钮不被压扁（issue #166）
        compose.setContent { PeriodEditorDialog(onDismiss = {}, onSave = {}) }
        compose.onNode(hasText("保存") and hasClickAction()).assertHeightIsAtLeast(40.dp)
    }
}
