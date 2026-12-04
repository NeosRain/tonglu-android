package cn.tonglu.app.ui.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ImageEditHistoryTest {
    @Test fun pageChangesKeepEditsByIdAndExportInSelectionOrder() {
        val preview = ImagePreviewEdits<String>()
        preview.record("first", "a", "a-edited")
        preview.record("second", "b", "b-edited")
        preview.record("unselected", "c", "c-edited")

        assertEquals("a-edited", preview["first"]?.current)
        assertEquals(listOf("second" to "b-edited", "first" to "a-edited"),
            preview.changes(listOf("second", "first")).toList())
    }

    @Test fun discardedEditSessionLeavesTheSourceUnchanged() {
        val source = listOf("original")
        val editing = ImageEditHistory(source)
        editing.record(editing.current + "涂鸦")

        assertEquals(listOf("original"), ImageEditHistory(source).current)
    }

    @Test fun undoAndRedoNavigateEditsInOrder() {
        val edits = ImageEditHistory("original")
        edits.record("涂鸦")
        edits.record("裁剪")

        edits.undo()
        assertEquals("涂鸦", edits.current)
        edits.undo()
        assertFalse(edits.changed)
        edits.redo()
        edits.redo()
        assertEquals("裁剪", edits.current)
    }

    @Test fun newEditAfterUndoDiscardsRedo() {
        val edits = ImageEditHistory("original")
        edits.record("涂鸦")
        edits.undo()

        edits.record("马赛克")

        assertEquals("马赛克", edits.current)
        assertFalse(edits.canRedo)
    }
}
