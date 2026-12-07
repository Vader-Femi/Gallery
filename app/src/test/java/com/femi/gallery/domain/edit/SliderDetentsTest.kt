package com.femi.gallery.domain.edit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SliderDetentsTest {

    private val both = -1f..1f
    private val oneSided = 0f..1f

    @Test
    fun passingTheMiddleOfARangeThatRunsBothWaysIsATick() {
        assertTrue(SliderDetents.crossed(-0.2f, 0.3f, both))
        assertTrue(SliderDetents.crossed(0.4f, -0.1f, both))
        assertTrue("landing on it", SliderDetents.crossed(-0.2f, 0f, both))
        assertTrue("landing on it from above", SliderDetents.crossed(0.2f, 0f, both))
    }

    @Test
    fun leavingTheMiddleOrMovingOnOneSideIsNot() {
        assertFalse("leaving it", SliderDetents.crossed(0f, 0.2f, both))
        assertFalse(SliderDetents.crossed(0.2f, 0.6f, both))
        assertFalse(SliderDetents.crossed(-0.6f, -0.2f, both))
        assertFalse("no movement", SliderDetents.crossed(0.5f, 0.5f, both))
    }

    @Test
    fun reachingAnEndIsATickButStayingThereIsNot() {
        assertTrue(SliderDetents.crossed(0.7f, 1f, both))
        assertTrue(SliderDetents.crossed(-0.7f, -1f, both))
        assertFalse(SliderDetents.crossed(1f, 1f, both))
        assertFalse("leaving the end", SliderDetents.crossed(1f, 0.9f, both))
    }

    @Test
    fun aRangeFromZeroHasNoMiddleOnlyEnds() {
        assertFalse(SliderDetents.crossed(0.5f, 0.1f, oneSided))
        assertTrue("back at its start", SliderDetents.crossed(0.1f, 0f, oneSided))
        assertTrue(SliderDetents.crossed(0.8f, 1f, oneSided))
        assertFalse(SliderDetents.crossed(0f, 0.3f, oneSided))
    }
}
