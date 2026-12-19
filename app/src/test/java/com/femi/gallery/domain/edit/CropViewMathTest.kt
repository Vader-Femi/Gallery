package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropViewMathTest {
    // A 1000 x 2000 viewport and a 4000 x 3000 photo (landscape): fit is 1000 x 750, centred at top 625.
    private val w = 1000f
    private val h = 2000f
    private val iw = 4000
    private val ih = 3000

    private fun assertFrame(left: Float, top: Float, width: Float, height: Float, f: PhotoFrame) {
        assertEquals("left", left, f.left, 0.01f)
        assertEquals("top", top, f.top, 0.01f)
        assertEquals("width", width, f.width, 0.01f)
        assertEquals("height", height, f.height, 0.01f)
    }

    private fun photo(t: ViewTransform) = ZoomMath.screenFrame(t, w, h, iw, ih)

    @Test
    fun theWholePhotoFitsAsTheFitTransform() {
        val box = CropViewMath.fitBox(w, h, CropRect.Full, iw, ih)
        assertFrame(0f, 625f, 1000f, 750f, box)
        val t = CropViewMath.fittedTransform(CropRect.Full, w, h, iw, ih)
        assertEquals(1f, t.scale, 0.0001f)
        assertEquals(0f, t.offsetX, 0.01f)
        assertEquals(0f, t.offsetY, 0.01f)
    }

    @Test
    fun aTallCropFillsTheHeightAndAWideOneTheWidth() {
        // A strip 1/4 of the width, the full height: pixel shape 1000 x 3000 = 1:3, so the height of the viewport rules.
        val tall = CropViewMath.fitBox(w, h, CropRect(0.25f, 0f, 0.5f, 1f), iw, ih)
        assertEquals(2000f, tall.height, 0.01f)
        assertEquals(666.67f, tall.width, 0.05f)
        assertEquals((w - tall.width) / 2f, tall.left, 0.01f)
        // The whole photo is wide: the width of the viewport rules.
        val wide = CropViewMath.fitBox(w, h, CropRect.Full, iw, ih)
        assertEquals(w, wide.width, 0.01f)
    }

    @Test
    fun theFittedTransformPutsTheCropOnTheBox() {
        val crop = CropRect(0.2f, 0.1f, 0.6f, 0.7f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val t = CropViewMath.fittedTransform(crop, w, h, iw, ih)
        val shown = ZoomMath.cropBox(photo(t), crop)
        assertFrame(box.left, box.top, box.width, box.height, shown)
        assertTrue("zoomed in on a part", t.scale > 1f)
    }

    @Test
    fun whatTheBoxShowsIsTheCropItWasFittedTo() {
        val crop = CropRect(0.3f, 0.2f, 0.8f, 0.9f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val t = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        val back = CropViewMath.cropShownBy(box, photo(t))
        assertEquals(crop.left, back.left, 0.0005f)
        assertEquals(crop.top, back.top, 0.0005f)
        assertEquals(crop.right, back.right, 0.0005f)
        assertEquals(crop.bottom, back.bottom, 0.0005f)
    }

    @Test
    fun cropShownByStaysInsideThePhoto() {
        val frame = PhotoFrame(100f, 100f, 400f, 300f)
        val c = CropViewMath.cropShownBy(PhotoFrame(0f, 0f, 1000f, 1000f), frame)
        assertEquals(0f, c.left, 0f)
        assertEquals(0f, c.top, 0f)
        assertEquals(1f, c.right, 0f)
        assertEquals(1f, c.bottom, 0f)
    }

    @Test
    fun pinchingKeepsTheBoxWhereItIsAndMovesTheCrop() {
        val crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val start = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        // Zoom in 1.5x around the middle of the box: the crop gets smaller and stays centred, the box stays put.
        val focalX = box.left + box.width / 2f
        val focalY = box.top + box.height / 2f
        val zoomed = CropViewMath.transformBy(start, focalX, focalY, 0f, 0f, 1.5f, box, w, h, iw, ih)
        assertEquals(start.scale * 1.5f, zoomed.scale, 0.001f)
        val shown = CropViewMath.cropShownBy(box, photo(zoomed))
        assertEquals(crop.width / 1.5f, shown.width, 0.001f)
        assertEquals(crop.height / 1.5f, shown.height, 0.001f)
        assertEquals(0.5f, (shown.left + shown.right) / 2f, 0.001f)
        assertEquals(0.5f, (shown.top + shown.bottom) / 2f, 0.001f)
    }

    @Test
    fun theFocalPointStaysUnderTheFingers() {
        val crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val start = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        val fx = box.left + box.width * 0.3f
        val fy = box.top + box.height * 0.6f
        val before = ZoomMath.toPhotoPoint(start, w, h, iw, ih, fx, fy)!!
        val after = ZoomMath.toPhotoPoint(CropViewMath.transformBy(start, fx, fy, 0f, 0f, 1.4f, box, w, h, iw, ih), w, h, iw, ih, fx, fy)!!
        assertEquals(before.x, after.x, 0.001f)
        assertEquals(before.y, after.y, 0.001f)
    }

    @Test
    fun thePhotoCanNeverUncoverTheBox() {
        val crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        var t = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        // Zoom far out and drag far away in every direction.
        for ((dx, dy) in listOf(5000f to 0f, -5000f to 0f, 0f to 5000f, 0f to -5000f)) {
            t = CropViewMath.transformBy(t, 500f, 1000f, dx, dy, 0.1f, box, w, h, iw, ih)
            val frame = photo(t)
            assertTrue("left", frame.left <= box.left + 0.01f)
            assertTrue("top", frame.top <= box.top + 0.01f)
            assertTrue("right", frame.right >= box.right - 0.01f)
            assertTrue("bottom", frame.bottom >= box.bottom - 0.01f)
        }
    }

    @Test
    fun zoomingOutStopsWhereThePhotoJustCoversTheBox() {
        val crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val start = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        val out = CropViewMath.transformBy(start, 500f, 1000f, 0f, 0f, 0.01f, box, w, h, iw, ih)
        val shown = CropViewMath.cropShownBy(box, photo(out))
        // The box has the shape of half the photo in each direction, so the whole photo is what it ends up showing.
        assertEquals(0f, shown.left, 0.001f)
        assertEquals(1f, shown.right, 0.001f)
        assertEquals(0f, shown.top, 0.001f)
        assertEquals(1f, shown.bottom, 0.001f)
    }

    @Test
    fun zoomingInStopsAtTheSmallestCrop() {
        val crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
        val box = CropViewMath.fitBox(w, h, crop, iw, ih)
        val start = CropViewMath.transformFor(crop, box, w, h, iw, ih)
        val inn = CropViewMath.transformBy(start, 500f, 1000f, 0f, 0f, 1000f, box, w, h, iw, ih)
        val shown = CropViewMath.cropShownBy(box, photo(inn))
        assertTrue("not below the minimum width", shown.width >= CropMath.MIN_SIZE - 0.001f)
        assertTrue("not below the minimum height", shown.height >= CropMath.MIN_SIZE - 0.001f)
    }

    @Test
    fun theVisiblePartOfAZoomedPhotoIsWhatTheViewportShows() {
        val crop = CropRect(0.25f, 0.25f, 0.75f, 0.75f)
        val t = CropViewMath.fittedTransform(crop, w, h, iw, ih)
        val visible = CropViewMath.visibleCrop(photo(t), w, h)
        // The box fills the width, so exactly the crop's width is visible sideways; there is more room up and down.
        assertEquals(crop.left, visible.left, 0.001f)
        assertEquals(crop.right, visible.right, 0.001f)
        assertTrue(visible.top <= crop.top)
        assertTrue(visible.bottom >= crop.bottom)
    }

    @Test
    fun aPhotoSmallerThanTheViewportIsVisibleWhole() {
        val visible = CropViewMath.visibleCrop(PhotoFrame(0f, 625f, 1000f, 750f), w, h)
        assertTrue(visible.isFull)
    }

    @Test
    fun noSizeChangesNothing() {
        assertEquals(0f, CropViewMath.fitBox(0f, h, CropRect.Full, iw, ih).width, 0f)
        val t = ViewTransform(2f, 3f, 4f)
        assertEquals(t, CropViewMath.transformBy(t, 0f, 0f, 1f, 1f, 2f, PhotoFrame(0f, 0f, 0f, 0f), w, h, iw, ih))
        assertTrue(CropViewMath.cropShownBy(PhotoFrame(0f, 0f, 1f, 1f), PhotoFrame(0f, 0f, 0f, 0f)).isFull)
    }
}
