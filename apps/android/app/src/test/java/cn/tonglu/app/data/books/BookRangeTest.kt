package cn.tonglu.app.data.books

import cn.tonglu.app.data.school.SchoolBadge
import org.junit.Assert.assertEquals
import org.junit.Test

class BookRangeTest {
    private val listing = BookListing(
        id = "listing",
        status = BookListingStatus.ON_SALE,
        school = SchoolBadge("shenyang", "沈阳建筑大学", "沈建大"),
        campus = BookCampus("浑南校区"),
    )

    @Test
    fun 默认本校加同城() {
        // 场景：打开二手书且尚未切换，列表使用本校加同城范围。
        assertEquals("nearby", DEFAULT_BOOK_RANGE.query)
    }

    @Test
    fun 本校书只显示校区() {
        // 场景：挂书属于当前浏览基准学校，卡片只显示校区。
        assertEquals("浑南校区", listing.locationLabel("shenyang"))
    }

    @Test
    fun 别校书显示学校和校区() {
        // 场景：挂书属于其他学校，卡片显示学校全名和校区。
        assertEquals("沈阳建筑大学 · 浑南校区", listing.locationLabel("liaodong"))
    }

    @Test
    fun 无学校发布时需要先选学校() {
        // 场景：发布被服务端拒绝并要求选学校，页面收到能打开选学校页的错误。
        val error = bookHttpError(403, "BOOK_SCHOOL_REQUIRED", "先选择你的学校再发布")
        assertEquals(BookError("先选择你的学校再发布", schoolRequired = true), error)
    }
}
