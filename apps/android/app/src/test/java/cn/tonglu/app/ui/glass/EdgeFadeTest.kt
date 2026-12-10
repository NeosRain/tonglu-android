package cn.tonglu.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class EdgeFadeTest {
    @Test
    fun nonPositiveTopKeepsTheOriginalModifier() {
        val modifier = object : Modifier.Element {}

        assertSame(modifier, modifier.topEdgeFade(0.dp))
        assertSame(modifier, modifier.topEdgeFade((-1).dp))
    }

    @Test
    fun positiveTopAddsTheFade() {
        assertNotSame(Modifier, Modifier.topEdgeFade(1.dp))
    }

    @Test
    fun gradientStartsAtTheScreenTopAndEndsTwentyFourDpBelowTheHeader() {
        val expected = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = 208f)

        assertEquals(expected, Density(2f).topEdgeFadeBrush(80.dp))
    }
}
