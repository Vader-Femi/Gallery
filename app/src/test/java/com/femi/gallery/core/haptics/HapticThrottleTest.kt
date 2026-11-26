package com.femi.gallery.core.haptics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticThrottleTest {

    @Test
    fun theFirstHapticAlwaysPlays() {
        assertTrue(HapticThrottle(40).shouldPlay(HapticWeight.Light, 1_000))
        assertTrue(HapticThrottle(40).shouldPlay(HapticWeight.Strong, 1_000))
    }

    @Test
    fun aLightTickTooSoonAfterAnotherIsDropped() {
        val throttle = HapticThrottle(40)
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 1_000))
        assertFalse(throttle.shouldPlay(HapticWeight.Light, 1_010))
        assertFalse(throttle.shouldPlay(HapticWeight.Light, 1_039))
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 1_040))
    }

    @Test
    fun aDroppedTickDoesNotRestartTheSpacing() {
        val throttle = HapticThrottle(40)
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 1_000))
        assertFalse(throttle.shouldPlay(HapticWeight.Light, 1_030))
        // 40 ms after the tick that played, not after the one that was dropped.
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 1_041))
    }

    @Test
    fun aStrongHapticAlwaysPlaysEvenRightAfterAnother() {
        val throttle = HapticThrottle(40)
        assertTrue(throttle.shouldPlay(HapticWeight.Strong, 1_000))
        assertTrue(throttle.shouldPlay(HapticWeight.Strong, 1_001))
        assertTrue(throttle.shouldPlay(HapticWeight.Strong, 1_001))
    }

    @Test
    fun aTickRightAfterAStrongHapticIsDropped() {
        val throttle = HapticThrottle(40)
        assertTrue(throttle.shouldPlay(HapticWeight.Strong, 1_000))
        assertFalse(throttle.shouldPlay(HapticWeight.Light, 1_020))
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 1_045))
    }

    @Test
    fun aClockThatWentBackDoesNotSilenceTicks() {
        val throttle = HapticThrottle(40)
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 5_000))
        assertTrue(throttle.shouldPlay(HapticWeight.Light, 100))
    }
}
