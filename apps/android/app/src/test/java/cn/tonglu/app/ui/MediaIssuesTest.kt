package cn.tonglu.app.ui

import cn.tonglu.app.ui.books.listingEmptyState
import cn.tonglu.app.ui.learning.LibraryDestination
import cn.tonglu.app.ui.media.ImageText
import cn.tonglu.app.ui.media.gallerySelection
import cn.tonglu.app.ui.media.previewPage
import org.junit.Assert.*
import org.junit.Test

class MediaIssuesTest {
    @Test fun 图片编辑器文案是中文() {
        // 场景：打开编辑或选图，工具和权限提示都应有可读中文（issue #015）
        ImageText.entries.forEach {
            assertFalse(it.name, "??" in it.label)
            assertTrue(it.name, it.label.any { c -> c in '一'..'鿿' })
        }
        assertEquals("马赛克", ImageText.Mosaic.label)
        assertEquals("使用系统选择器", ImageText.SystemPicker.label)
    }

    @Test fun 选图后直接回到编辑页() {
        // 场景：相册直接点照片，应立即交付该图给编辑页（issue #028）
        assertEquals(listOf("b"), gallerySelection(emptyList(), "b", 9))
    }

    @Test fun 点照片保留已有勾选顺序() {
        // 场景：先勾选再点照片，应按顺序回填且不重复（issue #028）
        assertEquals(listOf("b", "a"), gallerySelection(listOf("b"), "a", 2))
        assertEquals(listOf("b"), gallerySelection(listOf("b"), "b", 1))
    }

    @Test fun 已满时不丢弃已选照片() {
        // 场景：已选满再点新图，应留在相册供调整（issue #028）
        assertNull(gallerySelection(listOf("b"), "a", 1))
    }

    @Test fun 点缩略图打开大图() {
        // 场景：点击第二张缩略图，大图应从第二张开始（issue #028）
        assertEquals(1, previewPage(listOf("a", "b"), "b"))
    }

    @Test fun 进入书库分类时只显示分类页() {
        // 场景：根目录进入编程分类，应替换列表，不能复用旧页动画状态（issue #029）
        val root = LibraryDestination()
        val programming = root.enter("dev")
        assertNotEquals(root, programming)
        assertEquals(listOf("dev"), programming.path)
        val java = programming.enter("java")
        assertNotEquals(programming, java)
        assertEquals(listOf("dev", "java"), java.path)
        assertEquals(programming, java.jump(1))
        assertEquals(root, programming.jump(0))
        assertNotEquals(root, LibraryDestination(tab = 2))
    }

    @Test fun 我的二手书为空时显示去发布() {
        // 场景：我发布的加载成功且为空，应显示提示和发布入口（issue #016）
        val empty = requireNotNull(listingEmptyState(0))
        assertEquals("还没有在卖的书", empty.message)
        assertEquals("＋去发布二手书", empty.action)
    }

    @Test fun 已有发布时不显示空状态() {
        // 场景：已有上架记录，列表不应插入空提示（issue #016）
        assertNull(listingEmptyState(1))
    }
}
