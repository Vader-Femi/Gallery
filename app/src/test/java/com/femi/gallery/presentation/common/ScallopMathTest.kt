package com.femi.gallery.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScallopMathTest {

    private val lobes = 9
    private val depth = 0.12

    @Test
    fun aBumpReachesTheFullRadiusAndTheDipsAreDeeperByTheDepth() {
        assertEquals(1.0, scallopRadius(0.0, lobes, depth), 1e-9)
        assertEquals(1.0 - depth, scallopRadius(scallopPeriod(lobes) / 2, lobes, depth), 1e-9)
    }

    @Test
    fun theShapeRepeatsOncePerBump() {
        for (angle in listOf(0.1, 0.7, 2.3, 5.9)) {
            assertEquals(
                scallopRadius(angle, lobes, depth),
                scallopRadius(angle + scallopPeriod(lobes), lobes, depth),
                1e-9,
            )
        }
    }

    @Test
    fun theEdgeNeverLeavesTheCircleOfTheShape() {
        for (step in 0 until 720) {
            val radius = scallopRadius(step * Math.PI / 360, lobes, depth)
            assertTrue("radius $radius at step $step", radius <= 1.0 + 1e-9 && radius >= 1.0 - depth - 1e-9)
        }
    }

    @Test
    fun noDepthIsACircle() {
        for (angle in listOf(0.0, 1.0, 2.0, 4.0)) assertEquals(1.0, scallopRadius(angle, lobes, 0.0), 1e-9)
    }

    @Test
    fun aPeriodIsAFullTurnDividedByTheLobes() {
        assertEquals(2 * Math.PI, scallopPeriod(lobes) * lobes, 1e-9)
    }
}
