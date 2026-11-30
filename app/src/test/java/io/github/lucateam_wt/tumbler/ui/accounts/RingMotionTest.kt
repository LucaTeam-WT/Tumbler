package io.github.lucateam_wt.tumbler.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Test

class RingMotionTest {

    @Test
    fun `start and end progress are one second apart`() {
        assertEquals(0.4f, ringProgressAtStart(12, 30), 1e-6f)
        assertEquals(11f / 30f, ringProgressAtEnd(12, 30), 1e-6f)
    }

    @Test
    fun `a full period starts at one`() {
        assertEquals(1f, ringProgressAtStart(30, 30), 1e-6f)
    }

    @Test
    fun `the last second sweeps down to empty and never below`() {
        assertEquals(0f, ringProgressAtEnd(1, 30), 1e-6f)
        assertEquals(0f, ringProgressAtEnd(0, 30), 1e-6f)
    }

    @Test
    fun `progress stays within zero and one`() {
        assertEquals(1f, ringProgressAtStart(45, 30), 0f)
        assertEquals(0f, ringProgressAtStart(-3, 30), 0f)
    }

    @Test
    fun `progress through a second goes linearly from start to end`() {
        assertEquals(ringProgressAtStart(12, 30), ringProgress(12, 30, 0f), 1e-6f)
        assertEquals(ringProgressAtEnd(12, 30), ringProgress(12, 30, 1f), 1e-6f)
        assertEquals((12f - 0.5f) / 30f, ringProgress(12, 30, 0.5f), 1e-6f)
    }

    @Test
    fun `progress clamps the fraction`() {
        assertEquals(ringProgress(12, 30, 0f), ringProgress(12, 30, -1f), 0f)
        assertEquals(ringProgress(12, 30, 1f), ringProgress(12, 30, 2f), 0f)
    }

    @Test
    fun `a period restart starts full at fraction zero instead of sweeping backwards`() {
        assertEquals(1f, ringProgress(30, 30, 0f), 1e-6f)
        assertEquals(0f, ringProgress(1, 30, 1f), 1e-6f)
    }

    @Test
    fun `countdown is calm until the last five seconds`() {
        assertEquals(CountdownPhase.CALM, countdownPhase(30))
        assertEquals(CountdownPhase.CALM, countdownPhase(7))
        assertEquals(CountdownPhase.CALM, countdownPhase(ENDING_SECONDS + 1))
    }

    @Test
    fun `countdown ends in the last five seconds, including the last one`() {
        assertEquals(5, ENDING_SECONDS)
        assertEquals(CountdownPhase.ENDING, countdownPhase(ENDING_SECONDS))
        assertEquals(CountdownPhase.ENDING, countdownPhase(3))
        assertEquals(CountdownPhase.ENDING, countdownPhase(1))
    }
}
