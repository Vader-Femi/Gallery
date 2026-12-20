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

    /**
     * The crash from the first build: zoomed out until the photo just covers the box, the allowed range of the offset
     * came out empty by a rounding error (0.0002 px) and coerceIn threw. Every size, crop and gesture here must work.
     */
    @Test
    fun zoomingOutToTheBoxNeverFailsOnRoundingAndKeepsTheBoxCovered() {
        val sizes = listOf(1080f to 2400f, 1080f to 1900f, 1000f to 2000f, 977f to 1733f, 1440f to 3120f)
        val images = listOf(4000 to 3000, 3000 to 4000, 2048 to 1536, 1536 to 2048, 4032 to 3024, 1000 to 1000)
        var seed = 12345
        fun next(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }
        var checked = 0
        for ((cw, ch) in sizes) for ((iw, ih) in images) repeat(40) {
            val left = next() * 0.6f
            val top = next() * 0.6f
            val crop = CropRect(left, top, left + 0.1f + next() * (1f - left - 0.1f), top + 0.1f + next() * (1f - top - 0.1f))
            val box = CropViewMath.fitBox(cw, ch, crop, iw, ih)
            var t = CropViewMath.transformFor(crop, box, cw, ch, iw, ih)
            for (step in 0 until 6) {
                val zoom = if (step % 2 == 0) 0.001f else 1f + next()
                t = CropViewMath.transformBy(t, next() * cw, next() * ch, (next() - 0.5f) * 3000f, (next() - 0.5f) * 3000f, zoom, box, cw, ch, iw, ih)
                val frame = ZoomMath.screenFrame(t, cw, ch, iw, ih)
                assertTrue("covers left", frame.left <= box.left + 0.5f)
                assertTrue("covers top", frame.top <= box.top + 0.5f)
                assertTrue("covers right", frame.right >= box.right - 0.5f)
                assertTrue("covers bottom", frame.bottom >= box.bottom - 0.5f)
                val shown = CropViewMath.cropShownBy(box, frame)
                assertTrue(shown.width > 0f && shown.height > 0f)
                checked++
            }
        }
        assertTrue(checked > 1000)
    }

    @Test
    fun aBoxExactlyAsTallAsThePhotoFitsWithoutFailing() {
        // The photo fitted in the viewport and a box that is the whole photo, then zoomed out as far as it goes.
        val box = CropViewMath.fitBox(w, h, CropRect.Full, iw, ih)
        val t = CropViewMath.transformBy(ViewTransform.Fit, 500f, 1000f, 0f, 0f, 0.0001f, box, w, h, iw, ih)
        assertEquals(1f, t.scale, 0.0001f)
    }
}
