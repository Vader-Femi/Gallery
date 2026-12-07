package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropEdgeTest {

    private val rect = CropRect(0.2f, 0.3f, 0.8f, 0.9f)

    @Test
    fun freeDragMovesOnlyThatSide() {
        val left = CropMath.dragEdge(rect, CropEdge.Left, 0.1f, 0.5f, 1000, 1000)
        assertEquals(CropRect(0.3f, 0.3f, 0.8f, 0.9f), left.roundedForTest())
        val bottom = CropMath.dragEdge(rect, CropEdge.Bottom, 0.5f, -0.2f, 1000, 1000)
        assertEquals(CropRect(0.2f, 0.3f, 0.8f, 0.7f), bottom.roundedForTest())
        val right = CropMath.dragEdge(rect, CropEdge.Right, -0.1f, 0f, 1000, 1000)
        assertEquals(CropRect(0.2f, 0.3f, 0.7f, 0.9f), right.roundedForTest())
        val top = CropMath.dragEdge(rect, CropEdge.Top, 0f, 0.1f, 1000, 1000)
        assertEquals(CropRect(0.2f, 0.4f, 0.8f, 0.9f), top.roundedForTest())
    }

    @Test
    fun aSideStaysInsideTheImage() {
        assertEquals(0f, CropMath.dragEdge(rect, CropEdge.Left, -5f, 0f, 1000, 1000).left, 0.0001f)
        assertEquals(1f, CropMath.dragEdge(rect, CropEdge.Right, 5f, 0f, 1000, 1000).right, 0.0001f)
        assertEquals(0f, CropMath.dragEdge(rect, CropEdge.Top, 0f, -5f, 1000, 1000).top, 0.0001f)
        assertEquals(1f, CropMath.dragEdge(rect, CropEdge.Bottom, 0f, 5f, 1000, 1000).bottom, 0.0001f)
    }

    @Test
    fun aSideCannotPassTheOppositeOneOrGetSmallerThanTheMinimum() {
        val left = CropMath.dragEdge(rect, CropEdge.Left, 5f, 0f, 1000, 1000)
        assertEquals(CropMath.MIN_SIZE, left.width, 0.0001f)
        assertEquals(0.8f, left.right, 0.0001f)
        val top = CropMath.dragEdge(rect, CropEdge.Top, 0f, 5f, 1000, 1000)
        assertEquals(CropMath.MIN_SIZE, top.height, 0.0001f)
        assertEquals(0.9f, top.bottom, 0.0001f)
    }

    @Test
    fun withAShapeTheOtherDirectionFollowsAroundItsMiddle() {
        val start = CropMath.fitAspect(4000, 3000, 1f) // a square in the middle of a landscape photo
        for (edge in CropEdge.entries) {
            val drag = if (edge.isStart) -0.05f else 0.05f
            val dragged = CropMath.dragEdge(start, edge, if (edge.horizontal) drag else 0f, if (edge.horizontal) 0f else drag, 4000, 3000, aspect = 1f)
            assertSquare(dragged, 4000, 3000, "$edge")
            // The opposite side stays where it was.
            when (edge) {
                CropEdge.Left -> assertEquals(start.right, dragged.right, 0.0001f)
                CropEdge.Right -> assertEquals(start.left, dragged.left, 0.0001f)
                CropEdge.Top -> assertEquals(start.bottom, dragged.bottom, 0.0001f)
                CropEdge.Bottom -> assertEquals(start.top, dragged.top, 0.0001f)
            }
            // The other direction grew or shrank evenly around its middle.
            val middleBefore = if (edge.horizontal) (start.top + start.bottom) / 2f else (start.left + start.right) / 2f
            val middleAfter = if (edge.horizontal) (dragged.top + dragged.bottom) / 2f else (dragged.left + dragged.right) / 2f
            assertEquals("$edge middle", middleBefore, middleAfter, 0.0001f)
        }
    }

    @Test
    fun withAShapeADragToTheLimitsStaysInsideTheImageAndKeepsTheShape() {
        val start = CropMath.fitAspect(4000, 3000, 4f / 3f)
        for (edge in CropEdge.entries) {
            for (drag in listOf(-9f, 9f)) {
                val dragged = CropMath.dragEdge(
                    CropRect(0.3f, 0.3f, 0.6f, 0.6f).let { if (drag > 0f) it else start },
                    edge,
                    if (edge.horizontal) drag else 0f,
                    if (edge.horizontal) 0f else drag,
                    4000,
                    3000,
                    aspect = 4f / 3f,
                )
                assertTrue("$edge $drag inside: $dragged", dragged.left >= -0.0001f && dragged.top >= -0.0001f && dragged.right <= 1.0001f && dragged.bottom <= 1.0001f)
                val shape = dragged.width * 4000f / (dragged.height * 3000f)
                assertEquals("$edge $drag shape", 4f / 3f, shape, 0.01f)
            }
        }
    }

    private fun assertSquare(rect: CropRect, imageWidth: Int, imageHeight: Int, message: String) {
        assertEquals(message, 1f, rect.width * imageWidth / (rect.height * imageHeight), 0.001f)
    }

    private fun CropRect.roundedForTest() = CropRect(
        (left * 1000).toInt() / 1000f,
        (top * 1000).toInt() / 1000f,
        (right * 1000).toInt() / 1000f,
        (bottom * 1000).toInt() / 1000f,
    )
}
