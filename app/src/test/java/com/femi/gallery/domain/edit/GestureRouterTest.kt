package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureRouterTest {

    @Test
    fun withNoToolTheFingerAlwaysMovesThePhoto() {
        assertEquals(GestureOwner.Photo, GestureRouter.oneFinger(TouchMode.PhotoOnly, onToolTarget = false))
        assertEquals(GestureOwner.Photo, GestureRouter.oneFinger(TouchMode.PhotoOnly, onToolTarget = true))
    }

    @Test
    fun cropTakesTheFingerOnItsBoxAndCornersAndLeavesTheRestToThePhoto() {
        assertEquals(GestureOwner.Tool, GestureRouter.oneFinger(TouchMode.Crop, onToolTarget = true))
        assertEquals(GestureOwner.Photo, GestureRouter.oneFinger(TouchMode.Crop, onToolTarget = false))
    }

    @Test
    fun drawingAlwaysTakesOneFinger() {
        assertEquals(GestureOwner.Tool, GestureRouter.oneFinger(TouchMode.MarkupDraw, onToolTarget = false))
        assertEquals(GestureOwner.Tool, GestureRouter.oneFinger(TouchMode.MarkupDraw, onToolTarget = true))
    }

    @Test
    fun markupItemsTakeTheFingerOnThemAndTheEmptySpaceMovesThePhoto() {
        assertEquals(GestureOwner.Tool, GestureRouter.oneFinger(TouchMode.MarkupMove, onToolTarget = true))
        assertEquals(GestureOwner.Photo, GestureRouter.oneFinger(TouchMode.MarkupMove, onToolTarget = false))
    }

    @Test
    fun twoFingersZoomThePhotoInEveryModeExceptOnTheChosenMarkupItem() {
        for (mode in TouchMode.entries) {
            assertEquals("$mode, off the item", GestureOwner.Photo, GestureRouter.twoFingers(mode, pinchOnToolTarget = false))
        }
        assertEquals(GestureOwner.Tool, GestureRouter.twoFingers(TouchMode.MarkupMove, pinchOnToolTarget = true))
        // Drawing, crop and no tool never give two fingers to the tool, whatever is under them.
        for (mode in listOf(TouchMode.PhotoOnly, TouchMode.Crop, TouchMode.MarkupDraw)) {
            assertEquals("$mode, on a target", GestureOwner.Photo, GestureRouter.twoFingers(mode, pinchOnToolTarget = true))
        }
    }

    @Test
    fun doubleTapZoomsEverywhereButWhileDrawingAndCropping() {
        for (mode in TouchMode.entries) {
            assertEquals(mode != TouchMode.MarkupDraw && mode != TouchMode.Crop, GestureRouter.allowsDoubleTapZoom(mode))
        }
    }

    @Test
    fun holdForTheOriginalOnlyWhereTheFingerWouldMoveThePhoto() {
        assertTrue(GestureRouter.allowsHoldForOriginal(TouchMode.PhotoOnly, onToolTarget = false))
        assertTrue(GestureRouter.allowsHoldForOriginal(TouchMode.Crop, onToolTarget = false))
        assertTrue(GestureRouter.allowsHoldForOriginal(TouchMode.MarkupMove, onToolTarget = false))
        assertFalse(GestureRouter.allowsHoldForOriginal(TouchMode.Crop, onToolTarget = true))
        assertFalse(GestureRouter.allowsHoldForOriginal(TouchMode.MarkupMove, onToolTarget = true))
        assertFalse(GestureRouter.allowsHoldForOriginal(TouchMode.MarkupDraw, onToolTarget = false))
    }
}
