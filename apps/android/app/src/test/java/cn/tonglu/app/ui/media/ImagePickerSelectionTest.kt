package cn.tonglu.app.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

class ImagePickerSelectionTest {
    @Test fun deselectingAndReselectingMovesOnlyThatImageToTheEnd() {
        var selected = toggleImageSelection(listOf("a", "b"), "a", 2)
        assertEquals(listOf("b"), selected)

        selected = toggleImageSelection(selected, "a", 2)
        assertEquals(listOf("b", "a"), selected)
    }

    @Test fun fullSelectionKeepsItsExistingOrder() {
        assertEquals(listOf("b", "a"), toggleImageSelection(listOf("b", "a"), "c", 2))
    }

    @Test fun limitsMultiSelectionToTheFirstNineInOrder() {
        val result = limitImageSelection((1..11).toList(), 9)

        assertEquals(ImageSelection((1..9).toList(), overflow = true), result)
    }

    @Test fun duplicateResultsDoNotTakeUpSelectionSlots() {
        val result = limitImageSelection(listOf("a", "a", "b"), 2)

        assertEquals(ImageSelection(listOf("a", "b"), overflow = false), result)
    }

    @Test fun alreadyAttachedImagesDoNotTakeUpRemainingSlots() {
        val result = limitImageSelection(listOf("attached", "new"), 1, setOf("attached"))

        assertEquals(ImageSelection(listOf("new"), overflow = false), result)
    }

    @Test fun keepsOnlyTheFirstImageForASingleImageSlot() {
        assertEquals(ImageSelection(listOf("a"), overflow = true), limitImageSelection(listOf("a", "b"), 1))
    }

    @Test fun aFullGridIgnoresAnAdditionalPickerResult() {
        assertEquals(ImageSelection(emptyList<String>(), overflow = true), limitImageSelection(listOf("a"), 0))
    }
}
