package cn.tonglu.app.ui.books

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.TongluApi
import cn.tonglu.app.data.books.*
import cn.tonglu.app.data.school.SchoolAssignment
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.school.LocalSchoolNavigation
import cn.tonglu.app.ui.school.SchoolNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp", application = android.app.Application::class)
class BooksTopBarTest {
    @get:Rule val compose = createComposeRule()

    private fun market(
        repository: BooksMarketSource? = null,
        school: SchoolInfo? = null,
        onScan: () -> Unit = {},
    ) {
        compose.setContent {
            val nav = school?.let { selected ->
                SchoolNavigation(
                    RuntimeEnvironment.getApplication().getSharedPreferences("books-topbar-test", Context.MODE_PRIVATE),
                    selected.id,
                ).apply { applyAssignment(SchoolAssignment(school = selected)) }
            }
            val content: @androidx.compose.runtime.Composable () -> Unit = {
                BooksHome(repository = repository, course = null, revision = 0, onBack = null, onLogin = {},
                    onPublish = {}, onMine = {}, onDetail = {}, onWanted = { _, _ -> }, onScan = onScan)
            }
            if (nav == null) content()
            else CompositionLocalProvider(LocalSchoolNavigation provides nav) { content() }
        }
    }

    @Test fun 从快递员返回保留顶栏搜索词() {
        // 场景：在二手书输入书名，进入快递员再返回，原搜索词仍在唯一输入框中（issue #089）
        market()
        compose.onNodeWithText("搜书名").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("高等数学")
        compose.onNodeWithText("快递员").performClick()
        compose.onNodeWithText("登录查看本校订单").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals("高等数学")
    }

    @Test fun 顶栏扫码图标进入卖书流程() {
        // 场景：打开二手书，点击扫码图标，进入既有扫码卖书入口（issue #089）
        var scanning = false
        market { scanning = true }
        compose.onNodeWithContentDescription("扫码卖书").performClick()
        assertTrue(scanning)
    }

    @Test fun 二手书在顶栏直接输入书名并能清除() {
        // 场景：在二手书顶栏输入书名，点击清空后回到搜索提示（issue #098）
        market()
        compose.onNodeWithText("搜书名").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("高等数学")
        compose.onNode(hasSetTextAction()).assertTextEquals("高等数学")
        compose.onNodeWithContentDescription("清空").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals("")
        compose.onNodeWithContentDescription("清空").assertDoesNotExist()
    }

    @Test fun 范围菜单切到只看本校后列表按本校筛选() {
        // 场景：已登录并选了学校，切到只看本校后列表请求使用本校范围（issue #098）
        val source = FakeBooksSource { range ->
            BookPage(listOf(BookListing(
                id = "book-${range.query}",
                status = BookListingStatus.ON_SALE,
                book = BookMetadata(isbn = "9787040396621", title = "书-${range.query}"),
            )), null)
        }
        market(repository = source, school = SchoolInfo("school:liaodong", "辽东学院", "丹东"))
        compose.waitUntil(5_000) { source.ranges.any { it == BookRange.NEARBY } }
        compose.onNodeWithText("书-nearby").assertIsDisplayed()
        compose.onNodeWithText("本校+同城").performClick()
        compose.onNode(hasText("只看本校") and hasAnyAncestor(isPopup())).performClick()
        compose.waitUntil(5_000) { source.ranges.lastOrNull() == BookRange.SCHOOL }
        compose.waitForIdle()
        compose.onNodeWithText("书-school").assertIsDisplayed()
        assertEquals(BookRange.SCHOOL, source.ranges.last())
    }

    @Test fun 快递员在筛选行未登录也能进入() {
        // 场景：未登录看不到筛选行时，二手书仍保留快递员入口并能进入（issue #098）
        market()
        compose.onNodeWithText("快递员").assertIsDisplayed().performClick()
        compose.onNodeWithText("登录查看本校订单").assertIsDisplayed()
    }

    private class FakeBooksSource(private val page: (BookRange) -> BookPage) : BooksMarketSource {
        val ranges = mutableListOf<BookRange>()

        override suspend fun <T> call(block: suspend TongluApi.(String) -> T): T = error("测试不发起网络请求")

        override suspend fun list(
            myCourses: Boolean,
            course: String?,
            query: String,
            condition: BookCondition?,
            sort: String,
            cursor: String?,
            includeReserved: Boolean,
            limit: Int,
            range: BookRange,
            schoolId: String?,
        ): BookPage {
            ranges += range
            return if (myCourses) BookPage(emptyList(), null) else page(range)
        }

        override suspend fun listBuybackSessions(): List<BuybackSession> = emptyList()
    }
}
