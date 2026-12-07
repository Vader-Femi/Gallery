package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CropHitTestTest {

    private val box = PhotoFrame(100f, 100f, 200f, 200f) // corners at 100 and 300
    private val grab = 30f

    @Test
    fun aTouchNearACornerTakesThatCorner() {
        assertEquals(CropTouch.Corner(CropCorner.TopLeft), CropHitTest.at(105f, 110f, box, grab))
        assertEquals(CropTouch.Corner(CropCorner.BottomRight), CropHitTest.at(290f, 295f, box, grab))
        assertEquals(CropTouch.Corner(CropCorner.TopRight), CropHitTest.at(310f, 95f, box, grab))
        assertEquals(CropTouch.Corner(CropCorner.BottomLeft), CropHitTest.at(95f, 310f, box, grab))
    }

    @Test
    fun aCornerCanBeGrabbedFromJustOutsideTheBox() {
        assertEquals(CropTouch.Corner(CropCorner.BottomRight), CropHitTest.at(315f, 315f, box, grab))
    }

    @Test
    fun theInsideMovesTheBox() {
        assertEquals(CropTouch.Move, CropHitTest.at(200f, 200f, box, grab))
        assertEquals(CropTouch.Move, CropHitTest.at(200f, 140f, box, grab))
    }

    @Test
    fun farOutsideIsNothing() {
        assertNull(CropHitTest.at(50f, 50f, box, grab))
        assertNull(CropHitTest.at(400f, 200f, box, grab))
    }

    @Test
    fun theNearestCornerWinsInATinyBox() {
        val tiny = PhotoFrame(100f, 100f, 20f, 20f)
        assertEquals(CropTouch.Corner(CropCorner.TopLeft), CropHitTest.at(103f, 103f, tiny, grab))
        assertEquals(CropTouch.Corner(CropCorner.BottomRight), CropHitTest.at(117f, 117f, tiny, grab))
    }

    @Test
    fun aTouchNearASideTakesThatSideAlongItsWholeLength() {
        assertEquals(CropTouch.Edge(CropEdge.Left), CropHitTest.at(110f, 200f, box, grab))
        assertEquals(CropTouch.Edge(CropEdge.Right), CropHitTest.at(290f, 160f, box, grab))
        assertEquals(CropTouch.Edge(CropEdge.Top), CropHitTest.at(250f, 95f, box, grab))
        assertEquals(CropTouch.Edge(CropEdge.Bottom), CropHitTest.at(180f, 320f, box, grab))
    }

    @Test
    fun aCornerWinsOverASideNearIt() {
        assertEquals(CropTouch.Corner(CropCorner.TopLeft), CropHitTest.at(110f, 120f, box, grab))
        assertEquals(CropTouch.Edge(CropEdge.Left), CropHitTest.at(110f, 140f, box, grab))
    }

    @Test
    fun aSideIsNotTakenFromBeyondItsEnds() {
        // Level with the right side but well above the box: nothing.
        assertNull(CropHitTest.at(300f, 50f, box, grab))
    }

    @Test
    fun aSmallBoxCanStillBeMovedByItsMiddle() {
        val small = PhotoFrame(100f, 100f, 60f, 60f) // sides reach at most a third: 20 px
        assertEquals(CropTouch.Move, CropHitTest.at(130f, 130f, small, 40f)) // 30 px from the left: out of its reach
        assertEquals(CropTouch.Edge(CropEdge.Left), CropHitTest.at(110f, 130f, small, 12f)) // 10 px: within its reach of 12
    }
}
