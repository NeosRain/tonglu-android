package cn.tonglu.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.glass.GlassTopBar
import cn.tonglu.app.ui.profile.ProfileTint
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class UiPolishBatchTest {
    @Test fun 时间线经过课程块时跳过被覆盖的区段() {
        // 场景：时间线遇到乱序、重叠和越界课程块，只画空隙（issue #039）
        assertEquals(listOf(2f..4f, 8f..9f),
            nowLineSpans(1f, 10f, listOf(6f..8f, 0f..2f, 4f..7f, 9f..12f)))
        assertTrue(nowLineSpans(1f, 10f, listOf(1f..10f)).isEmpty())
    }

    @Test fun 时间线不经过课程块时整段绘制() {
        // 场景：当天没有遮挡，绘制整条时间线（issue #039）
        assertEquals(listOf(1f..10f), nowLineSpans(1f, 10f, emptyList()))
    }

    @Test fun 无壁纸时底栏有渐隐遮罩且终点为画布色() {
        // 场景：关闭壁纸，底栏从透明渐变到画布色（issue #040）
        assertEquals(listOf(Color.Transparent, Color.Gray), bottomBarScrim(false, Color.Gray))
    }

    @Test fun 有壁纸时底栏不画遮罩() {
        // 场景：启用壁纸，保留玻璃采样（issue #040）
        assertTrue(bottomBarScrim(true, Color.Gray).isEmpty())
    }

    @Test fun 向下滚动收起发布按钮向上滚动展开() {
        // 场景：列表向下、停止和回滚，发布按钮依次收起、保持和展开（issue #044）
        assertFalse(fabVisible(0, 10, true))
        assertFalse(fabVisible(10, 10, false))
        assertTrue(fabVisible(10, 9, false))
    }

    @Test fun 展开进度三成时目标内容已完全显示() {
        // 场景：容器展开至三成，目标可见且来源顶栏消失（issue #043）
        assertEquals(.5f, targetAlpha(.15f), .001f)
        assertEquals(1f, targetAlpha(.3f), 0f)
        assertEquals(0f, sourceBarAlpha(.3f), 0f)
    }

    @Test fun 返回进度七成前目标内容保持不透明() {
        // 场景：返回经过七成后才淡出，回到原点完全透明（issue #043）
        assertEquals(1f, targetAlpha(1f - .7f), 0f)
        assertEquals(.5f, targetAlpha(1f - .85f), .001f)
        assertEquals(0f, targetAlpha(0f), 0f)
    }

    @Test fun 课程弹窗标题栏颜色全程等于课程色() {
        // 场景：课程弹窗从起点到终点，标题底色不变（issue #043）
        val style = coursePopupStyle(Color.Blue, Color.White)
        assertFalse(style.showSnapshot)
        for (progress in listOf(0f, .15f, .5f, 1f)) {
            assertEquals(Color.Blue, Color.Blue.copy(alpha = targetAlpha(progress)).compositeOver(style.fill))
        }
    }

    @Test fun 我的页图标恢复多彩底块() {
        // 场景：查看我的入口和资料编辑项，每项恢复原配色（issue #047）
        assertEquals(Color(0xFF3578C8), ProfileTint.Posts.color)
        assertEquals(Color(0xFF3578C8), ProfileTint.Favorites.color)
        assertEquals(Color(0xFF3578C8), ProfileTint.Scores.color)
        assertEquals(Color(0xFF3578C8), ProfileTint.Account.color)
        assertEquals(Color(0xFF3578C8), ProfileTint.School.color)
        assertEquals(Color(0xFF3578C8), ProfileTint.Name.color)
        assertEquals(Color(0xFF2F9E8F), ProfileTint.Campus.color)
        assertEquals(Color(0xFF2F9E8F), ProfileTint.Trust.color)
        assertEquals(Color(0xFF2F9E8F), ProfileTint.Timetable.color)
        assertEquals(Color(0xFF2F9E8F), ProfileTint.Notifications.color)
        assertEquals(Color(0xFF2F9E8F), ProfileTint.Bio.color)
        assertEquals(Color(0xFFD46F1F), ProfileTint.Likes.color)
        assertEquals(Color(0xFFD46F1F), ProfileTint.Books.color)
        assertEquals(Color(0xFFD46F1F), ProfileTint.Feedback.color)
        assertEquals(Color(0xFFD46F1F), ProfileTint.Tags.color)
        assertEquals(Color(0xFF7956B5), ProfileTint.Review.color)
        assertEquals(Color(0xFF7956B5), ProfileTint.Appearance.color)
        assertEquals(Color(0xFF7956B5), ProfileTint.Lab.color)
        assertEquals(Color(0xFF7956B5), ProfileTint.Privacy.color)
        assertEquals(Color(0xFF667085), ProfileTint.History.color)
        assertEquals(Color(0xFF667085), ProfileTint.Storage.color)
        assertEquals(Color(0xFF667085), ProfileTint.Update.color)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class UiPolishBatchLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 顶栏底色铺满屏宽() {
        // 场景：调用方传入左右留白，底色仍覆盖整个根节点（issue #046、#042、#041）
        compose.setContent { GlassTopBar(Modifier.padding(horizontal = 16.dp), containerColor = Color.White) {} }
        assertEquals(compose.onRoot().fetchSemanticsNode().size.width,
            compose.onNodeWithTag("GlassTopBarBackground").fetchSemanticsNode().size.width)
    }
}
