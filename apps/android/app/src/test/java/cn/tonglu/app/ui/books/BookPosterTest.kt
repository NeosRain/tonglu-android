package cn.tonglu.app.ui.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPosterTest {
    @Test
    fun normalizedIsbnKeepsDesignAcrossMetadataEdits() {
        val first = bookPoster("9787040396621", "高等数学（下）")
        val edited = bookPoster("978-7-04-039662-1", "高等数学（下）", "第七版", "良好")

        assertEquals(first.copy(caption = "第七版 · 良好"), edited)
        assertEquals(first, bookPoster("9787040396621", "高等数学（下）"))
    }

    @Test
    fun shortTitleUsesCourseAbbreviationsAndKeepsUnicodeCharactersWhole() {
        assertEquals("线代", bookPoster(null, "线性代数 第六版").shortTitle)
        assertEquals("C语言", bookPoster(null, "C 语言程序设计").shortTitle)
        assertEquals("C++", bookPoster(null, "C++ 程序设计").shortTitle)
        assertEquals("《诗》", bookPoster(null, "诗").shortTitle)
        assertEquals("𠮷野计算", bookPoster(null, "𠮷野・计算机").shortTitle)
        assertEquals("书目", bookPoster(null, "——").shortTitle)
    }

    @Test
    fun volumeAndEditionUseSeparateLabels() {
        val math = bookPoster(null, "高等数学（下） 第七版", condition = "近全新")
        assertEquals("高数", math.shortTitle)
        assertEquals("MATH·02", math.codeTag)
        assertEquals("下册", math.subTag)
        assertEquals("第七版 · 近全新", math.caption)
        assertEquals("读写2", bookPoster(null, "大学英语 读写 2").subTag)
        assertEquals("Ⅲ", bookPoster(null, "材料力学（Ⅲ）").subTag)
    }

    @Test
    fun collisionResolutionSeparatesAdjacentCoversInBrowseOrder() {
        val sameIsbn = bookPoster("9787040396621", "高等数学（下）")
        val posters = listOf(sameIsbn, sameIsbn, sameIsbn, bookPoster(null, "文学"))
        val shelf = distinctBookPosters(posters)

        assertEquals(sameIsbn, shelf.first())
        assertEquals(posters.map(BookPoster::shortTitle), shelf.map(BookPoster::shortTitle))
        shelf.zipWithNext().forEach { (left, right) ->
            assertNotEquals(left.palette, right.palette)
            assertNotEquals(left.motif, right.motif)
            assertNotEquals(left.layout, right.layout)
            assertTrue(!left.palette.lightPaper || !right.palette.lightPaper)
        }
        assertEquals(shelf, distinctBookPosters(posters))
    }

    @Test
    fun fourColumnGridSeparatesCoversFromTheirUpperNeighbors() {
        val poster = bookPoster(null, "材料力学").copy(palette = BookPosterPalette.PENGUIN_CREAM)
        val grid = distinctBookPosters(List(11) { poster }, columns = 4)

        for (index in 4 until grid.size) {
            assertNotEquals(grid[index - 4].palette, grid[index].palette)
            assertNotEquals(grid[index - 4].motif, grid[index].motif)
        }
    }
}
