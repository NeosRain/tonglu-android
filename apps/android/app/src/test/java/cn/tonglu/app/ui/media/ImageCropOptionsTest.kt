package cn.tonglu.app.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageCropOptionsTest {
    @Test fun ratioOptionsUseExactIntegerAspects() {
        assertEquals(listOf(null, 1 to 1, 4 to 3, 16 to 9), CropRatio.entries.map(CropRatio::aspect))
    }

    @Test fun quarterTurnsWrapWithoutChangingTheChosenAspect() {
        val initial = CropEditOptions(CropRatio.Wide)
        val turns = generateSequence(initial, CropEditOptions::rotateClockwise).take(5).toList()

        assertEquals(listOf(0, 90, 180, 270, 0), turns.map(CropEditOptions::rotation))
        assertEquals(List(5) { CropRatio.Wide }, turns.map(CropEditOptions::ratio))
    }
}
