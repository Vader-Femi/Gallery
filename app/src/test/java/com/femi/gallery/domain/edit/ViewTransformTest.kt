package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewTransformTest {

    // A tall viewport with a wide photo in it: fitted, the photo is 1000 x 500 and centred vertically.
    private val w = 1000f
    private val h = 2000f
    private val iw = 2000
    private val ih = 1000

    private fun clamp(t: ViewTransform) = ZoomMath.clamp(t, w, h, iw, ih)

    private fun by(t: ViewTransform, fx: Float, fy: Float, px: Float, py: Float, zoom: Float) =
        ZoomMath.transformBy(t, fx, fy, px, py, zoom, w, h, iw, ih)

    @Test
    fun fitCentresThePhoto() {
        val frame = ZoomMath.fitFrame(w, h, iw, ih)
        assertEquals(0f, frame.left, 0.001f)
        assertEquals(750f, frame.top, 0.001f)
        assertEquals(1000f, frame.width, 0.001f)
        assertEquals(500f, frame.height, 0.001f)
    }

    @Test
    fun noSizeGivesAnEmptyFrame() {
        assertEquals(0f, ZoomMath.fitFrame(0f, h, iw, ih).width, 0f)
        assertEquals(0f, ZoomMath.fitFrame(w, h, 0, ih).width, 0f)
    }

    @Test
    fun atFitThePhotoCannotBeMoved() {
        val t = clamp(ViewTransform(1f, 500f, -500f))
        assertEquals(0f, t.offsetX, 0.001f)
        assertEquals(0f, t.offsetY, 0.001f)
    }

    @Test
    fun zoomedInThePhotoCanBeMovedOnlyWhereItIsLargerThanTheViewport() {
        // At 3x the photo is 3000 wide (viewport 1000) but only 1500 high (viewport 2000): free sideways, stuck up and down.
        val t = clamp(ViewTransform(3f, 5000f, 5000f))
        assertEquals(1000f, t.offsetX, 0.001f)
        assertEquals(0f, t.offsetY, 0.001f)
        assertEquals(-1000f, clamp(ViewTransform(3f, -9000f, 0f)).offsetX, 0.001f)
    }

    @Test
    fun scaleStaysInRange() {
        assertEquals(ZoomMath.MAX_SCALE, clamp(ViewTransform(50f)).scale, 0f)
        assertEquals(ZoomMath.MIN_SCALE, clamp(ViewTransform(0.2f)).scale, 0f)
        assertEquals(ZoomMath.MAX_SCALE, by(ViewTransform.Fit, 500f, 1000f, 0f, 0f, 100f).scale, 0f)
        assertEquals(ZoomMath.MIN_SCALE, by(ViewTransform.Fit, 500f, 1000f, 0f, 0f, 0.01f).scale, 0f)
    }

    @Test
    fun zoomingKeepsThePointUnderTheFingersWhereItIs() {
        // A square viewport and photo so that nothing is clamped; the point at (0.25, 0.75) of the photo stays at (250, 750).
        val t = ZoomMath.transformBy(ViewTransform.Fit, 250f, 750f, 0f, 0f, 2f, 1000f, 1000f, 1000, 1000)
        assertEquals(2f, t.scale, 0.001f)
        val point = ZoomMath.toPhotoPoint(t, 1000f, 1000f, 1000, 1000, 250f, 750f)
        assertNotNull(point)
        assertEquals(0.25f, point!!.x, 0.001f)
        assertEquals(0.75f, point.y, 0.001f)
    }

    @Test
    fun zoomingTwiceInSmallStepsEqualsOnceInOneBigStep() {
        val once = ZoomMath.transformBy(ViewTransform.Fit, 400f, 600f, 0f, 0f, 2f, 1000f, 1000f, 1000, 1000)
        val step = ZoomMath.transformBy(ViewTransform.Fit, 400f, 600f, 0f, 0f, 1.25f, 1000f, 1000f, 1000, 1000)
        val twice = ZoomMath.transformBy(step, 400f, 600f, 0f, 0f, 1.6f, 1000f, 1000f, 1000, 1000)
        assertEquals(once.scale, twice.scale, 0.001f)
        assertEquals(once.offsetX, twice.offsetX, 0.01f)
        assertEquals(once.offsetY, twice.offsetY, 0.01f)
    }

    @Test
    fun aZoomedPhotoAlwaysCoversTheViewportWhereItIsLargerThanIt() {
        var t = ViewTransform.Fit
        t = ZoomMath.transformBy(t, 100f, 100f, 0f, 0f, 3f, 1000f, 1000f, 1000, 1000)
        t = ZoomMath.transformBy(t, 100f, 100f, 900f, 900f, 1f, 1000f, 1000f, 1000, 1000)
        val frame = ZoomMath.screenFrame(t, 1000f, 1000f, 1000, 1000)
        assertTrue("left edge " + frame.left, frame.left <= 0.001f)
        assertTrue("top edge " + frame.top, frame.top <= 0.001f)
        assertTrue("right edge " + frame.right, frame.right >= 999.999f)
        assertTrue("bottom edge " + frame.bottom, frame.bottom >= 999.999f)
    }

    @Test
    fun dragMovesThePhotoByTheFingers() {
        val zoomed = ZoomMath.transformBy(ViewTransform.Fit, 500f, 500f, 0f, 0f, 3f, 1000f, 1000f, 1000, 1000)
        val moved = ZoomMath.transformBy(zoomed, 500f, 500f, -120f, 40f, 1f, 1000f, 1000f, 1000, 1000)
        assertEquals(zoomed.offsetX - 120f, moved.offsetX, 0.001f)
        assertEquals(zoomed.offsetY + 40f, moved.offsetY, 0.001f)
    }

    @Test
    fun doubleTapZoomsInAroundThePointAndThenBackToFit() {
        val inT = ZoomMath.doubleTapTarget(ViewTransform.Fit, 250f, 750f, 1000f, 1000f, 1000, 1000)
        assertEquals(ZoomMath.DOUBLE_TAP_SCALE, inT.scale, 0.001f)
        val point = ZoomMath.toPhotoPoint(inT, 1000f, 1000f, 1000, 1000, 250f, 750f)!!
        assertEquals(0.25f, point.x, 0.001f)
        assertEquals(0.75f, point.y, 0.001f)
        assertEquals(ViewTransform.Fit, ZoomMath.doubleTapTarget(inT, 250f, 750f, 1000f, 1000f, 1000, 1000))
    }

    @Test
    fun aBarelyZoomedPhotoCountsAsFit() {
        assertTrue(!ZoomMath.isZoomed(ViewTransform(1.01f)))
        assertTrue(ZoomMath.isZoomed(ViewTransform(1.5f)))
    }

    @Test
    fun lerpGoesFromOneToTheOther() {
        val a = ViewTransform(1f, 0f, 0f)
        val b = ViewTransform(3f, 100f, -50f)
        assertEquals(a, ZoomMath.lerp(a, b, 0f))
        assertEquals(b, ZoomMath.lerp(a, b, 1f))
        val mid = ZoomMath.lerp(a, b, 0.5f)
        assertEquals(2f, mid.scale, 0.001f)
        assertEquals(50f, mid.offsetX, 0.001f)
        assertEquals(-25f, mid.offsetY, 0.001f)
    }

    @Test
    fun screenAndPhotoPositionsConvertBothWays() {
        val t = ViewTransform(2f, 120f, -80f)
        val frame = ZoomMath.screenFrame(t, w, h, iw, ih)
        // The middle of the photo is the middle of its frame.
        val centre = ZoomMath.toPhotoPoint(t, w, h, iw, ih, frame.left + frame.width / 2f, frame.top + frame.height / 2f)!!
        assertEquals(0.5f, centre.x, 0.001f)
        assertEquals(0.5f, centre.y, 0.001f)
        // A touch off the photo is outside 0..1.
        assertTrue(ZoomMath.toPhotoPoint(t, w, h, iw, ih, frame.left - 10f, frame.top)!!.x < 0f)
        assertNull(ZoomMath.toPhotoPoint(t, 0f, 0f, iw, ih, 5f, 5f))
    }

    @Test
    fun cropBoxIsTheCropAsAPartOfThePhotoFrame() {
        val box = ZoomMath.cropBox(PhotoFrame(100f, 200f, 400f, 300f), CropRect(0.25f, 0.5f, 0.75f, 1f))
        assertEquals(200f, box.left, 0.001f)
        assertEquals(350f, box.top, 0.001f)
        assertEquals(200f, box.width, 0.001f)
        assertEquals(150f, box.height, 0.001f)
        assertEquals(400f, box.right, 0.001f)
        assertEquals(500f, box.bottom, 0.001f)
    }
}
