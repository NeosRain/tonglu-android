package cn.tonglu.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
}
