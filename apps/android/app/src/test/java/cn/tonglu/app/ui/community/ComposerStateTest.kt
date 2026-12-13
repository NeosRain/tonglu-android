package cn.tonglu.app.ui.community

import cn.tonglu.app.data.school.CommunityScope
import org.junit.Assert.*
import org.junit.Test

class ComposerStateTest {
    @Test fun 默认发到校园墙() {
        // 场景：有正文但未选圈子，允许发到校园墙（12-12 条目 #19）
        val state = ComposerState("今天有活动", 0)
        assertEquals("WALL", state.category)
        assertNull(state.boardId)
        assertTrue(state.canPublish)
    }

    @Test fun 取消圈子后不沿用圈子分类() {
        // 场景：草稿带有先前的圈子分类，清空圈子后仍发到校园墙（12-12 条目 #19）
        assertEquals("WALL", ComposerState("正文", 0, category = "HELP").category)
    }

    @Test fun 旧版分类仍按原选择发布() {
        // 场景：旧版入口选择求助，即使草稿带有圈子也只按分类发布（12-12 条目 #19）
        val state = ComposerState("正文", 0, boardId = "board", category = "HELP", legacy = true)
        assertNull(state.boardId)
        assertEquals("HELP", state.category)
    }

    @Test fun 空内容不能发布() {
        // 场景：正文为空或只有空白且无图，不能发布（12-12 条目 #19）
        assertFalse(ComposerState("", 0).canPublish)
        assertFalse(ComposerState("  \n", 0).canPublish)
    }

    @Test fun 纯图片可以发布() {
        // 场景：未填写正文，选入一张图片后可以发布（12-12 条目 #19）
        assertTrue(ComposerState("", 1).canPublish)
    }

    @Test fun 图片张数决定排版() {
        // 场景：单图用大图，增加至二到九张时自动改用网格（12-12 条目 #19）
        assertEquals("cover", ComposerState("", 1).layout.wireName)
        for (count in 2..9) assertEquals("grid", ComposerState("", count).layout.wireName)
    }

    @Test fun 发布范围只有本校和辽宁() {
        // 场景：打开发布范围选择器，只提供本校与辽宁（12-12 条目 #19）
        assertEquals(listOf("本校", "辽宁"), CommunityScope.entries.map { it.label })
    }

    @Test fun 拖序只能落在已有图片上() {
        // 场景：向第二行拖动，只有已有缩略图可落下，添加位和网格外无效（12-12 条目 #19）
        assertEquals(3, composerPhotoIndex(5f, 105f, 100f, 4))
        assertEquals(-1, composerPhotoIndex(105f, 105f, 100f, 4))
        assertEquals(-1, composerPhotoIndex(-1f, 10f, 100f, 4))
        assertEquals(-1, composerPhotoIndex(300f, 10f, 100f, 4))
    }
}
