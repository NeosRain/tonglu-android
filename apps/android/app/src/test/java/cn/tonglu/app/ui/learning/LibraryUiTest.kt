package cn.tonglu.app.ui.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryUiTest {
    @Test fun 续读进度文案() {
        // 场景：续读分章资料时显示已读数和四舍五入的百分比，没有总数时显示未开始（书库改版）
        assertEquals("已读 14/22 节 · 64%", libraryProgress(14, 22))
        assertEquals("未开始", libraryProgress(0, 0))
    }

    @Test fun 没有在读不显示续读() {
        // 场景：没有有效阅读记录或已经读完时隐藏续读，仍在读时显示实际比例（书库改版）
        assertNull(resumeText(null, false))
        assertNull(resumeText(1f, true))
        assertEquals("已读 42%", resumeText(.42f, false))
    }

    @Test fun 学科封面色稳定() {
        // 场景：六个学科改变排列顺序后仍各自保持原色且互不撞色（书库改版）
        val names = listOf("数学", "英语", "经济", "编程", "化学", "物理")
        val colors = subjectColors(names)
        assertEquals(6, colors.values.toSet().size)
        assertEquals(colors, subjectColors(names.reversed()))
    }

    @Test fun 资料格式标签() {
        // 场景：文件按扩展名识别，网页和未知格式有独立标签（书库改版）
        assertEquals("PDF", libraryFormat("资料.PDF"))
        assertEquals("MD", libraryFormat("说明.md"))
        assertEquals("PY", libraryFormat("demo.py"))
        assertEquals("WEB", libraryFormat("http://example.org"))
        assertEquals("WEB", libraryFormat("https://example.org/read"))
        assertEquals("DOC", libraryFormat("讲义.txt"))
    }

    @Test fun 单层胶囊筛选() {
        // 场景：切到我的收藏后仅显示收藏项，包括已收藏的导航链接（书库改版）
        val shown = listOf("普通", "收藏", "链接").filter {
            LibraryFilter.Favorites.includes(it != "普通", it != "链接", false)
        }
        assertEquals(listOf("收藏", "链接"), shown)
    }

    @Test fun 离线排除仅导航和无正文资料() {
        // 场景：筛选已离线时，只保留可在本机阅读的资料（书库改版）
        assertEquals(true, LibraryFilter.Offline.includes(false, true, true))
        assertEquals(false, LibraryFilter.Offline.includes(true, true, false))
        assertEquals(false, LibraryFilter.Offline.includes(true, false, true))
    }

    @Test fun 整本续读跳过已读完的书() {
        // 场景：最近读完一本书，仍能续读更早的在读资料，无在读时隐藏横舱（书库改版）
        val done = LibraryReading("已读 2/2 节 · 100%", true, "end.md")
        val active = LibraryReading("已读 1/3 节 · 33%", false, "chapter2.md")
        assertNull(continueReading(emptyList(), emptyMap()))
        assertNull(continueReading(listOf("a"), mapOf("a" to done)))
        assertEquals("b", continueReading(listOf("a", "b"), mapOf("a" to done, "b" to active)))
    }

    @Test fun 分页资料使用真实页数() {
        // 场景：本机资料按页导入时按页标注进度，不混用节数（书库改版）
        assertEquals("已读 18/48 页 · 38%", libraryProgress(18, 48, "页"))
    }
}
