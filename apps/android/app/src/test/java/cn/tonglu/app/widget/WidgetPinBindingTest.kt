package cn.tonglu.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPinBindingTest {
    @Test
    fun firstBoundIdConfirmsAddition() {
        assertTrue(hasNewWidgetBinding(intArrayOf(), intArrayOf(19)))
    }

    @Test
    fun additionalIdConfirmsAdditionWithExistingWidgets() {
        assertTrue(hasNewWidgetBinding(intArrayOf(5, 11), intArrayOf(19, 11, 5)))
    }

    @Test
    fun existingIdsDoNotConfirmAddition() {
        assertFalse(hasNewWidgetBinding(intArrayOf(5, 11), intArrayOf(11, 5)))
    }

    @Test
    fun replacementWithoutCountIncreaseDoesNotConfirmAddition() {
        assertFalse(hasNewWidgetBinding(intArrayOf(5, 11), intArrayOf(11, 19)))
    }
}
