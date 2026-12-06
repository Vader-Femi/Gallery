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
}
