package dev.goodwy.rphone.view.screen

import org.junit.Assert.*
import org.junit.Test

class CallerNameMotionTest {
    @Test fun motionDoesNotOvershootAndSlowsDownAtBothEnds() {
        val samples = (0..100).map { callerNameEasing.transform(it / 100f) }
        assertEquals(0f, samples.first(), 0f)
        assertEquals(1f, samples.last(), 0f)
        assertTrue(samples.zipWithNext().all { (a, b) -> a <= b })
        samples.forEachIndexed { i, t -> assertEquals(1f - t, samples[100 - i], .00001f) }
        assertTrue(samples[1] < (samples[51] - samples[50]) / 5)
    }

    @Test fun durationTracksOverflowAndSmallOverflowsStayGentle() {
        assertEquals(1600, callerNameTravelMillis(1f))
        assertEquals(4000, callerNameTravelMillis(112f))
        assertEquals(8000, callerNameTravelMillis(224f))
    }
}
