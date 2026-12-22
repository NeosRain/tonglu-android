package cn.tonglu.app.ui.community

import cn.tonglu.app.data.community.BoardDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CircleSectionsTest {
    private fun board(id: String, name: String) = BoardDto(
        id, name, "校园里的$name", "OFFICIAL", "OTHER", null, "ACTIVE",
    )

    private val wall = board("wall", "校园墙")
    private val books = board("books", "二手")
    private val notes = board("notes", "学习笔记")
    private val help = board("help", "求助")

    @Test fun 已加入的校园墙只出现在我加入的不出现在发现() {
        // 场景：目录与加入列表的统计不同，按圈子 ID 分区，校园墙只出现一次（issue #092）
        val sections = circleSections(listOf(wall, books), listOf(wall.copy(memberCount = 1)))
        assertEquals(listOf("wall"), sections.joined?.map { it.id })
        assertEquals(listOf(books), sections.discover)
    }

    @Test fun 成员关系未加载时发现区不过滤() {
        // 场景：加入列表未返回，即使目录带有加入标志，也保留完整目录和未知状态（issue #092）
        val catalog = listOf(wall.copy(joined = true), books)
        val sections = circleSections(catalog, null)
        assertNull(sections.joined)
        assertEquals(catalog, sections.discover)
    }

    @Test fun 加入超过三个只显示三个并给出全部数量() {
        // 场景：已加入四个圈子，按服务端顺序展示前三个，第四个也从发现排除（issue #092）
        val sections = circleSections(listOf(books, wall, help), listOf(notes, wall, books, help))
        assertEquals(listOf(notes, wall, books), sections.joined)
        assertEquals(4, sections.total)
        assertTrue(sections.discover.isEmpty())
    }

    @Test fun 点全部后能看到目录下一页的已加入圈子() {
        // 场景：目录只加载了第一页，展开后仍能打开所有已加入圈子（issue #092）
        val sections = circleSections(listOf(wall), listOf(wall, books, notes, help), expanded = true)
        assertEquals(listOf(wall, books, notes, help), sections.joined)
    }

    @Test fun 搜索命中折叠的圈子时仍能在我加入的打开() {
        // 场景：已加入的第四个圈子命中搜索，先匹配再折叠，发现不重复展示（issue #092）
        val sections = circleSections(listOf(wall, help), listOf(notes, books, wall, help), search = "求助")
        assertEquals(listOf(help), sections.joined)
        assertTrue(sections.discover.isEmpty())
    }

    @Test fun 同一圈子颜色在多次调用中一致且落在八色板内() {
        // 场景：同一圈子在两区间移动，颜色稳定且来自指定色板（issue #092）
        val palette = setOf(0xFF3B82F6, 0xFFF97316, 0xFF8B5CF6, 0xFF10B981,
            0xFFE0A33A, 0xFFEF4444, 0xFF0EA5E9, 0xFFEC4899)
        val color = circleColor("official:WALL")
        assertTrue(color in palette)
        assertTrue(circleColor("user-created-circle") in palette)
        assertEquals(color, circleColor("official:WALL"))
    }

    @Test fun 样图中的官方圈子各用一种颜色() {
        // 场景：官方圈子一起出现时，首字底色与选定样图一致，不能全用同一种绿（issue #092）
        assertEquals(0xFF3B82F6, circleColor("official:WALL"))
        assertEquals(0xFFF97316, circleColor("official:SECOND_HAND"))
        assertEquals(0xFF8B5CF6, circleColor("official:QUESTION"))
        assertEquals(0xFF10B981, circleColor("official:NOTES"))
        assertEquals(0xFFE0A33A, circleColor("official:LOST_FOUND"))
        assertEquals(0xFFEF4444, circleColor("official:HELP"))
        assertEquals(0xFF0EA5E9, circleColor("official:ACTIVITY"))
    }

    @Test fun 无最新帖时副标题用简介() {
        // 场景：圈子没有帖子或帖子无标题，大卡展示圈子简介（issue #092）
        assertEquals("闲置交易", circleSubtitle("闲置交易", null))
        assertEquals("闲置交易", circleSubtitle("闲置交易", "  "))
    }

    @Test fun 有最新帖时副标题显示标题() {
        // 场景：已加入圈子有带标题的最新帖，大卡优先展示标题（issue #092）
        assertEquals("最新：出教材", circleSubtitle("闲置交易", "出教材"))
    }
}
