package com.femi.gallery.presentation.common

import org.junit.Assert.assertEquals
import org.junit.Test

class ToggleGroupShapeTest {

    private val outer = 24f
    private val inner = 4f

    private fun corners(index: Int, count: Int, selected: Boolean) = toggleCorners(index, count, selected, outer, inner)

    @Test
    fun theSelectedButtonIsAFullPillWhereverItIs() {
        val pill = ToggleCorners(outer, outer, outer, outer)
        for (index in 0 until 3) assertEquals(pill, corners(index, 3, selected = true))
    }

    @Test
    fun theFirstButtonIsRoundAtTheStartAndSquareWhereItMeetsItsNeighbour() {
        assertEquals(ToggleCorners(topStart = outer, topEnd = inner, bottomEnd = inner, bottomStart = outer), corners(0, 3, false))
    }

    @Test
    fun theLastButtonIsRoundAtTheEndAndSquareWhereItMeetsItsNeighbour() {
        assertEquals(ToggleCorners(topStart = inner, topEnd = outer, bottomEnd = outer, bottomStart = inner), corners(2, 3, false))
    }

    @Test
    fun aMiddleButtonIsSquareOnAllCorners() {
        assertEquals(ToggleCorners(inner, inner, inner, inner), corners(1, 3, false))
        assertEquals(ToggleCorners(inner, inner, inner, inner), corners(2, 4, false))
    }

    @Test
    fun aLoneButtonIsAlwaysAPill() {
        assertEquals(ToggleCorners(outer, outer, outer, outer), corners(0, 1, false))
    }
}
