package cn.tonglu.app.ui.media

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageEditModeTest {
    @Test fun switchingToolsReplacesTheActiveToolAndTappingAgainReturnsToPreview() {
        val draw = ImageEditMode().select(ImageEditTool.Draw)
        assertEquals(ImageEditMode(ImageEditTool.Draw), draw)
        val mosaic = draw.select(ImageEditTool.Mosaic)
        assertEquals(ImageEditMode(ImageEditTool.Mosaic), mosaic)
        assertEquals(ImageEditMode(), mosaic.select(ImageEditTool.Mosaic))
    }

    @Test fun closingTextInputKeepsLabelManipulationActive() {
        val text = ImageEditMode(ImageEditTool.Draw).select(ImageEditTool.Text)
        assertEquals(ImageEditMode(ImageEditTool.Text, enteringText = true), text)
        assertEquals(ImageEditMode(ImageEditTool.Text), text.closeText())
    }
}
