package cn.tonglu.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MainHeaderWidthTest {
    @get:Rule val compose = createComposeRule()

    @Composable
    private fun Page() {
        MainPageWidthScope(Modifier.fillMaxSize()) {
            Box(Modifier.widthIn(max = MainPageMaxWidth).fillMaxSize()) {
                MainTopBar(null, 0.dp, Modifier.testTag("bar")) {
                    Box(Modifier.weight(1f).height(20.dp).testTag("content"))
                }
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(20.dp).testTag("feed"))
            }
        }
    }

    @Test
    @Config(qualifiers = "w1200dp-h760dp-mdpi")
    fun 平板横屏顶栏底色铺满整页而内容仍居中() {
        // 场景：平板横屏打开社区，顶栏底色铺满整行，搜索框与帖子仍对齐在中间 960dp（issue #163）
        compose.setContent { Page() }
        compose.onNodeWithTag("bar").assertLeftPositionInRootIsEqualTo(0.dp).assertWidthIsEqualTo(1200.dp)
        compose.onNodeWithTag("content").assertLeftPositionInRootIsEqualTo(132.dp).assertWidthIsEqualTo(936.dp)
        compose.onNodeWithTag("feed").assertLeftPositionInRootIsEqualTo(120.dp).assertWidthIsEqualTo(960.dp)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-mdpi")
    fun 手机上顶栏宽度不变() {
        // 场景：手机打开社区，顶栏与页面同宽，内容两侧仍留 12dp（issue #163）
        compose.setContent { Page() }
        compose.onNodeWithTag("bar").assertLeftPositionInRootIsEqualTo(0.dp).assertWidthIsEqualTo(360.dp)
        compose.onNodeWithTag("content").assertLeftPositionInRootIsEqualTo(12.dp).assertWidthIsEqualTo(336.dp)
    }
}
