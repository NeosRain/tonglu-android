package cn.tonglu.app.ui.books

import org.junit.Assert.assertEquals
import org.junit.Test

class BooksUiTest {
    @Test fun 成色只有四档() {
        // 场景：展示书籍成色时，四档文案固定，未知值归较旧（#017）
        assertEquals("全新", bookConditionLabel("NEW"))
        assertEquals("九成新", bookConditionLabel("LIKE_NEW"))
        assertEquals("有笔记", bookConditionLabel("GOOD"))
        assertEquals("较旧", bookConditionLabel("WORN"))
        assertEquals("较旧", bookConditionLabel("OTHER"))
    }

    @Test fun 价格字阶格式() {
        // 场景：按分展示书价时，去掉无效零并将零元标为免费（#017）
        assertEquals("¥12", bookPriceLabel(1200))
        assertEquals("¥12.5", bookPriceLabel(1250))
        assertEquals("免费", bookPriceLabel(0))
    }

    @Test fun 书卡标题最多两行() {
        // 场景：书名过长时，书卡最多展示两行（#017）
        assertEquals(2, bookTitleMaxLines())
    }

    @Test fun 空状态带发布入口() {
        // 场景：我的发布加载成功但没有书时，提供发布二手书入口（#017）
        assertEquals("＋去发布二手书", listingEmptyState(0)?.action)
    }

    @Test fun 首页书封列数() {
        // 场景：可用宽度达到 600dp 时，首页书封从两列切换为三列（#017）
        assertEquals(2, bookCoverColumns(599))
        assertEquals(3, bookCoverColumns(600))
        assertEquals(3, bookCoverColumns(840))
    }
}
