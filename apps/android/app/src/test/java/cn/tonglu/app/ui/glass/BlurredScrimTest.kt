package cn.tonglu.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurredScrimTest {
    @Test fun `blur requires both the glass setting and API 31`() {
        assertFalse(canBlurScrim(enabled = false, sdk = 35))
        assertFalse(canBlurScrim(enabled = true, sdk = 30))
        assertTrue(canBlurScrim(enabled = true, sdk = 31))
    }

    @Test fun `dimming uses theme endpoints only when blur is available`() {
        assertEquals(.24f, scrimDimAmount(blurred = false, dark = true, fallback = .24f), 0f)
        assertEquals(.35f, scrimDimAmount(blurred = true, dark = false, fallback = .24f), 0f)
        assertEquals(.50f, scrimDimAmount(blurred = true, dark = true, fallback = .24f), 0f)
    }
}
