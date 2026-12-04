package cn.tonglu.app.ui.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupMotionTest {
    @Test
    fun wordmarkFadesInWhileTheTossStartsAtItsCue() {
        assertEquals(0f, startupWordmarkFraction(0), 0f)
        assertTrue(startupWordmarkFraction(StartupTossMs) in .5f..<1f)
        assertEquals(1f, startupWordmarkFraction(300), 0f)
        assertNull(startupCapFrame(119))
        assertEquals(.7f, startupCapFrame(120)!!.scaleX, .001f)
    }

    @Test
    fun tossPassesThroughItsStartApexAndLanding() {
        val start = startupTossPosition(0f)
        val apex = startupTossPosition(startupTossApex)
        val end = startupTossPosition(1f)

        assertEquals(22.4f, start.x, .001f)
        assertEquals(37.357f, start.y, .001f)
        assertEquals(42.063f, apex.x, .001f)
        assertEquals(-10.885f, apex.y, .001f)
        assertTrue(startupTossPosition(startupTossApex - .05f).y > apex.y)
        assertTrue(startupTossPosition(startupTossApex + .05f).y > apex.y)
        assertEquals(52.8f, end.x, .001f)
        assertEquals(3.5f, end.y, .001f)
    }

    @Test
    fun tossFlipsTwiceAndDarkensEachBackFace() {
        val firstBack = startupCapFrame(265)!!
        val front = startupCapFrame(410)!!
        val secondBack = startupCapFrame(555)!!
        assertEquals(-firstBack.scaleX, firstBack.scaleY, .001f)
        assertEquals(.1f, firstBack.backShade, .001f)
        assertEquals(1.15f, front.scaleY, .001f)
        assertEquals(0f, front.backShade, 0f)
        assertEquals(-secondBack.scaleX, secondBack.scaleY, .001f)
        assertEquals(.1f, secondBack.backShade, .001f)
        assertEquals(225f, secondBack.rotation, .001f)
    }

    @Test
    fun landingSquashesThenHopsOnceBeforeItMorphs() {
        val impact = startupCapFrame(700)!!
        val hop = startupCapFrame(790)!!
        val settled = startupCapFrame(850)!!
        assertEquals(1.12f, impact.scaleX, .001f)
        assertEquals(.8f, impact.scaleY, .001f)
        assertEquals(StartupDotCenter.y - .15f * 2f * StartupCapRadius, hop.center.y, .001f)
        assertEquals(StartupDotCenter, settled.center)
        assertEquals(1f, settled.scaleX, 0f)
        assertEquals(1f, settled.scaleY, 0f)
        assertEquals(0f, settled.dotFraction, 0f)
        assertTrue(startupCapFrame(925)!!.dotFraction in 0f..<1f)
        assertEquals(1f, startupCapFrame(1000)!!.dotFraction, 0f)
    }

    @Test
    fun flightAndMorphMeetTheStaticVectorDotWithinOneDp() {
        // ic_startup_dot 的圆心 (79.3, 39)，平移 (-26.5, -35.5) 后绘制于 170 × 100dp。
        val staticX = (79.3f - 26.5f) * 170f / 57f
        val staticY = (39f - 35.5f) * 100f / 34f
        for (point in listOf(startupTossPosition(1f), startupCapFrame(700)!!.center, startupCapFrame(1000)!!.center)) {
            assertEquals(staticX, point.x * 170f / StartupViewportWidth, 1f)
            assertEquals(staticY, point.y * 100f / StartupViewportHeight, 1f)
        }
    }

    @Test
    fun eitherMotionSettingCanReduceTheDurationToZero() {
        assertEquals(0, startupMotionDurationMs(systemEnabled = false, appEnabled = true))
        assertEquals(0, startupMotionDurationMs(systemEnabled = true, appEnabled = false))
        assertEquals(1000, startupMotionDurationMs(systemEnabled = true, appEnabled = true))
    }
}
