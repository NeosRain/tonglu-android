package cn.tonglu.app.ui.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BookPosterTest {
    @Test
    fun normalizedIsbnKeepsFamilyAndMotifAcrossTitleEdits() {
        val first = bookPoster("9787040396621", "高等数学（下）")
        val edited = bookPoster("978-7-04-039662-1", "高等数学 第七版")

        assertEquals(first, edited)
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
    fun collisionResolutionSeparatesAdjacentCoversInBrowseOrder() {
        val sameIsbn = bookPoster("9787040396621", "高等数学（下）")
        val posters = listOf(sameIsbn, sameIsbn, sameIsbn, bookPoster(null, "文学"))
        val shelf = distinctBookPosters(posters)

        assertEquals(sameIsbn, shelf.first())
        assertEquals(posters.map(BookPoster::shortTitle), shelf.map(BookPoster::shortTitle))
        shelf.zipWithNext().forEach { (left, right) ->
            assertNotEquals(left.family, right.family)
            assertNotEquals(left.motif, right.motif)
        }
        assertEquals(shelf, distinctBookPosters(posters))
    }
}
