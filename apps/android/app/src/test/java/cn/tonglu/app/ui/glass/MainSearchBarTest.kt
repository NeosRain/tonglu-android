package cn.tonglu.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class MainSearchBarTest {
    @get:Rule val compose = createComposeRule()

    private enum class Page(val scope: String, val hint: String) {
        Home("辽东学院", "搜课程、教室"),
        Community("本校", "搜帖子、话题"),
        Books("本校+同城", "搜书名"),
    }

    @Composable
    private fun SearchBar(
        page: Page,
        longSchool: Boolean = false,
        fontScale: Float = 1f,
        notificationCount: Int = 0,
        onScope: () -> Unit = {},
        onSearch: () -> Unit = {},
        onBell: () -> Unit = {},
    ) {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
            Box(Modifier.width(360.dp)) {
                MainSearchBar(
                    backdrop = null,
                    topInset = 0.dp,
                    avatarName = null,
                    avatarPath = null,
                    scope = { enabled ->
                        SearchScopeButton(
                            label = if (longSchool) "辽东学院金山校区继续教育学院附属实验学校" else page.scope,
                            enabled = enabled,
                            onClick = onScope,
                        )
                    },
                    searchMode = if (page == Page.Books) {
                        MainSearchMode.Edit("", {})
                    } else {
                        MainSearchMode.Open(onSearch)
                    },
                    searchHint = page.hint,
                    notificationCount = notificationCount,
                    onOpenNotifications = onBell,
                )
            }
        }
    }

    private fun assertRectEquals(expected: Rect, actual: Rect, label: String) {
        assertEquals("$label left", expected.left, actual.left, 1f)
        assertEquals("$label top", expected.top, actual.top, 1f)
        assertEquals("$label right", expected.right, actual.right, 1f)
        assertEquals("$label bottom", expected.bottom, actual.bottom, 1f)
    }

    private fun assertSingleLine(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        assertTrue("$text 没有布局结果", layouts.size == 1)
        assertEquals("$text 应保持单行", 1, layouts.single().lineCount)
    }

    @Test fun 三个页面的头像搜索框铃铛位置和大小相同() {
        // 场景：360dp 宽下分别打开首页、社区、二手书，第一行头像、搜索框和铃铛位置大小相同（issue #098）
        var page by mutableStateOf(Page.Home)
        compose.setContent { SearchBar(page) }
        val expectedAvatar = compose.onNodeWithTag("MainSearchAvatar").fetchSemanticsNode().boundsInRoot
        val expectedSearch = compose.onNodeWithTag("MainSearchBox").fetchSemanticsNode().boundsInRoot
        val expectedBell = compose.onNodeWithTag("MainSearchBell").fetchSemanticsNode().boundsInRoot

        listOf(Page.Community, Page.Books).forEach { next ->
            compose.runOnIdle { page = next }
            compose.waitForIdle()
            assertRectEquals(expectedAvatar,
                compose.onNodeWithTag("MainSearchAvatar").fetchSemanticsNode().boundsInRoot, "$next 头像")
            assertRectEquals(expectedSearch,
                compose.onNodeWithTag("MainSearchBox").fetchSemanticsNode().boundsInRoot, "$next 搜索框")
            assertRectEquals(expectedBell,
                compose.onNodeWithTag("MainSearchBell").fetchSemanticsNode().boundsInRoot, "$next 铃铛")
        }
    }

    @Test fun 点范围只打开范围选择点搜索区只打开搜索() {
        // 场景：点击搜索框左端范围或右侧搜索区，分别只触发范围选择和全局搜索（issue #098）
        var scopeClicks = 0
        var searchClicks = 0
        compose.setContent {
            SearchBar(Page.Home, onScope = { scopeClicks++ }, onSearch = { searchClicks++ })
        }
        compose.onNodeWithTag("MainSearchScope").performClick()
        assertEquals(1, scopeClicks)
        assertEquals(0, searchClicks)
        compose.onNodeWithTag("MainSearchOpen").performClick()
        assertEquals(1, searchClicks)
        assertEquals(1, scopeClicks)
    }

    @Test fun 学校名很长时省略搜索提示和铃铛仍完整可点() {
        // 场景：学校名超过范围最大宽度，省略显示且不挤占搜索提示和铃铛的点击区（issue #098）
        var scopeClicks = 0
        var searchClicks = 0
        var bellClicks = 0
        val longName = "辽东学院金山校区继续教育学院附属实验学校"
        compose.setContent {
            SearchBar(Page.Home, longSchool = true, onScope = { scopeClicks++ },
                onSearch = { searchClicks++ }, onBell = { bellClicks++ })
        }
        val density = compose.density.density
        val scope = compose.onNodeWithTag("MainSearchScope").fetchSemanticsNode().boundsInRoot
        val text = compose.onNodeWithText(longName).fetchSemanticsNode().boundsInRoot
        assertTrue("范围宽度应不超过 112dp，实际 ${scope.width / density}dp", scope.width <= 112.dp.value * density + 1f)
        assertTrue("学校名应被范围裁住", text.right <= scope.right + 1f)
        compose.onNodeWithText("搜课程、教室").assertIsDisplayed()
        compose.onNodeWithTag("MainSearchOpen").assertIsDisplayed().performClick()
        compose.onNodeWithTag("MainSearchBell").assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, searchClicks)
        assertEquals(1, bellClicks)
        assertEquals(0, scopeClicks)
    }

    @Test fun 大字体下第一行不重叠不换行() {
        // 场景：字体放大到两倍并显示长学校名，第一行控件仍单行排列且互不重叠（issue #098）
        val longName = "辽东学院金山校区继续教育学院附属实验学校"
        compose.setContent { SearchBar(Page.Home, longSchool = true, fontScale = 2f) }
        val avatar = compose.onNodeWithTag("MainSearchAvatar").fetchSemanticsNode().boundsInRoot
        val search = compose.onNodeWithTag("MainSearchBox").fetchSemanticsNode().boundsInRoot
        val bell = compose.onNodeWithTag("MainSearchBell").fetchSemanticsNode().boundsInRoot
        val scope = compose.onNodeWithTag("MainSearchScope").fetchSemanticsNode().boundsInRoot
        val open = compose.onNodeWithTag("MainSearchOpen").fetchSemanticsNode().boundsInRoot
        assertEquals(avatar.center.y, search.center.y, 1f)
        assertEquals(search.center.y, bell.center.y, 1f)
        assertTrue(avatar.right <= search.left + 1f)
        assertTrue(search.right <= bell.left + 1f)
        assertTrue(scope.right <= open.left + 1f)
        assertTrue(scope.height >= 48.dp.value * compose.density.density - 1f)
        assertSingleLine(longName)
    }

    @Test fun 有未读消息时三个页面都显示角标() {
        // 场景：用户有未读消息，首页、社区、二手书的铃铛都带同一个未读角标（issue #098）
        var page by mutableStateOf(Page.Home)
        compose.setContent { SearchBar(page, notificationCount = 3) }
        listOf(Page.Home, Page.Community, Page.Books).forEach { current ->
            compose.runOnIdle { page = current }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("消息中心，3 条未读").assertIsDisplayed()
        }
    }
}
