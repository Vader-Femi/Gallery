package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The crop drags with bounds: the crop tool passes the part of the photo that is on screen. */
class CropBoundsTest {
    private val iw = 4000
    private val ih = 3000
    private val bounds = CropRect(0.2f, 0.1f, 0.8f, 0.9f)
    private val crop = CropRect(0.3f, 0.3f, 0.6f, 0.6f)

    @Test
    fun aCornerCannotBeDraggedOutOfTheBounds() {
        val c = CropMath.dragCorner(crop, CropCorner.TopLeft, -1f, -1f, iw, ih, null, bounds)
        assertEquals(bounds.left, c.left, 0.0001f)
        assertEquals(bounds.top, c.top, 0.0001f)
        assertEquals(crop.right, c.right, 0.0001f)
        assertEquals(crop.bottom, c.bottom, 0.0001f)
        val d = CropMath.dragCorner(crop, CropCorner.BottomRight, 1f, 1f, iw, ih, null, bounds)
        assertEquals(bounds.right, d.right, 0.0001f)
        assertEquals(bounds.bottom, d.bottom, 0.0001f)
    }

    @Test
    fun aSideCannotBeDraggedOutOfTheBounds() {
        assertEquals(bounds.left, CropMath.dragEdge(crop, CropEdge.Left, -1f, 0f, iw, ih, null, bounds).left, 0.0001f)
        assertEquals(bounds.right, CropMath.dragEdge(crop, CropEdge.Right, 1f, 0f, iw, ih, null, bounds).right, 0.0001f)
        assertEquals(bounds.top, CropMath.dragEdge(crop, CropEdge.Top, 0f, -1f, iw, ih, null, bounds).top, 0.0001f)
        assertEquals(bounds.bottom, CropMath.dragEdge(crop, CropEdge.Bottom, 0f, 1f, iw, ih, null, bounds).bottom, 0.0001f)
    }

    @Test
    fun aLockedShapeStaysInsideTheBoundsToo() {
        val square = CropMath.fitAspect(iw, ih, 1f)
        val inside = CropRect(0.3f, 0.2f, 0.6f, 0.8f)
        val ratio = 1f
        val corner = CropMath.dragCorner(inside, CropCorner.BottomRight, 1f, 1f, iw, ih, ratio, bounds)
        assertTrue(corner.right <= bounds.right + 0.0001f)
        assertTrue(corner.bottom <= bounds.bottom + 0.0001f)
        assertEquals(ratio, corner.width * iw / (corner.height * ih), 0.01f)
        val edge = CropMath.dragEdge(inside, CropEdge.Right, 1f, 0f, iw, ih, ratio, bounds)
        assertTrue(edge.right <= bounds.right + 0.0001f)
        assertTrue(edge.top >= bounds.top - 0.0001f)
        assertTrue(edge.bottom <= bounds.bottom + 0.0001f)
        assertEquals(ratio, edge.width * iw / (edge.height * ih), 0.01f)
        assertTrue(square.width > 0f)
    }

    @Test
    fun theDefaultBoundsAreTheWholePhotoAsBefore() {
        val a = CropMath.dragCorner(crop, CropCorner.TopLeft, -1f, -1f, iw, ih)
        assertEquals(0f, a.left, 0.0001f)
        assertEquals(0f, a.top, 0.0001f)
        val b = CropMath.dragEdge(crop, CropEdge.Bottom, 0f, 1f, iw, ih)
        assertEquals(1f, b.bottom, 0.0001f)
    }

    @Test
    fun aBoxThatSitsOnTheBoundsStillResizesInward() {
        val full = CropRect(0.2f, 0.1f, 0.8f, 0.9f)
        val smaller = CropMath.dragCorner(full, CropCorner.TopLeft, 0.1f, 0.1f, iw, ih, null, bounds)
        assertEquals(0.3f, smaller.left, 0.0001f)
        assertEquals(0.2f, smaller.top, 0.0001f)
        assertEquals(full.right, smaller.right, 0.0001f)
    }
}
