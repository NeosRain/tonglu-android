package cn.tonglu.app.data.speech

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseAsrTimingTest {
    @Test fun convertsOnlyTheSamplesReadFromPcm16() {
        val pcm = shortArrayOf(Short.MIN_VALUE, 0, Short.MAX_VALUE, 123)
        assertArrayEquals(floatArrayOf(-1f, 0f, 32767f / 32768f), courseAsrSamples(pcm, 3), 0f)
    }

    @Test fun measuresRmsAcrossPositiveAndNegativeSamples() {
        assertEquals(0.5f, courseAsrRms(floatArrayOf(-0.5f, 0.5f)), 0f)
    }

    @Test fun stopsAfterFiveSecondsWithoutSpeech() {
        assertFalse(courseAsrShouldStop(4_999, null, false))
        assertTrue(courseAsrShouldStop(5_000, null, false))
    }

    @Test fun stopsAfterTwelveHundredMillisecondsOfTrailingSilence() {
        assertFalse(courseAsrShouldStop(6_199, 5_000, false))
        assertTrue(courseAsrShouldStop(6_200, 5_000, false))
    }

    @Test fun limitsContinuousSpeechToTwentySeconds() {
        assertFalse(courseAsrShouldStop(19_999, 19_999, false))
        assertTrue(courseAsrShouldStop(20_000, 20_000, false))
    }

    @Test fun endsImmediatelyWhenTheUserFinishes() {
        assertTrue(courseAsrShouldStop(200, null, true))
    }

    @Test fun throttlesPartialDecodingToOneStartPerEightHundredMilliseconds() {
        assertFalse(courseAsrShouldDecodePartial(1_599, 800, hasSpeech = true, decoding = false))
        assertTrue(courseAsrShouldDecodePartial(1_600, 800, hasSpeech = true, decoding = false))
    }

    @Test fun skipsPartialWhileAnotherDecodeIsRunning() {
        assertFalse(courseAsrShouldDecodePartial(1_600, 800, hasSpeech = true, decoding = true))
    }

    @Test fun skipsPartialUntilVadDetectsSpeech() {
        assertFalse(courseAsrShouldDecodePartial(800, 0, hasSpeech = false, decoding = false))
    }
}
