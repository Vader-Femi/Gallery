package com.femi.gallery.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentPositionTest {

    @Test
    fun aSingleRowIsRoundOnAllSides() {
        assertEquals(SegmentPosition.Only, segmentPosition(0, 1))
        assertEquals(SegmentPosition.Only, segmentPosition(0, 0))
    }

    @Test
    fun theEndsAndTheMiddleOfARun() {
        assertEquals(SegmentPosition.First, segmentPosition(0, 4))
        assertEquals(SegmentPosition.Middle, segmentPosition(1, 4))
        assertEquals(SegmentPosition.Middle, segmentPosition(2, 4))
        assertEquals(SegmentPosition.Last, segmentPosition(3, 4))
    }

    @Test
    fun twoRowsAreAFirstAndALast() {
        assertEquals(SegmentPosition.First, segmentPosition(0, 2))
        assertEquals(SegmentPosition.Last, segmentPosition(1, 2))
    }

    @Test
    fun indexesOutsideTheRunAreHeldToItsEnds() {
        assertEquals(SegmentPosition.First, segmentPosition(-3, 5))
        assertEquals(SegmentPosition.Last, segmentPosition(9, 5))
    }
}
