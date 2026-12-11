package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionMathTest {

    private val full = CropRect.Full

    /** Where a point of the picture (fractions) lands after [symmetry]: also in fractions. */
    private fun move(symmetry: Symmetry, x: Double, y: Double): Pair<Double, Double> {
        val cx = x - 0.5
        val cy = y - 0.5
        return Pair(symmetry.a * cx + symmetry.b * cy + 0.5, symmetry.c * cx + symmetry.d * cy + 0.5)
    }

    private fun assertCorner(symmetry: Symmetry, from: Pair<Double, Double>, to: Pair<Double, Double>, message: String) {
        val moved = move(symmetry, from.first, from.second)
        assertEquals("$message x", to.first, moved.first, 1e-9)
        assertEquals("$message y", to.second, moved.second, 1e-9)
    }

    private val topLeft = Pair(0.0, 0.0)
    private val topRight = Pair(1.0, 0.0)
    private val bottomLeft = Pair(0.0, 1.0)
    private val bottomRight = Pair(1.0, 1.0)

    @Test
    fun theEightExifOrientationsPutTheCornersWhereTheStandardSaysTheyGo() {
        // Where the first pixel of the file (its top left corner) ends up in the upright picture, per orientation.
        val expected = mapOf(1 to topLeft, 2 to topRight, 3 to bottomRight, 4 to bottomLeft, 5 to topLeft, 6 to topRight, 7 to bottomRight, 8 to bottomLeft)
        for ((orientation, corner) in expected) {
            assertCorner(Symmetry.fromExif(orientation), topLeft, corner, "orientation $orientation, top left")
        }
        // Rotating 90 clockwise (6) carries the top right to the bottom right; the transpose (5) swaps top right and bottom left.
        assertCorner(Symmetry.fromExif(6), topRight, bottomRight, "6, top right")
        assertCorner(Symmetry.fromExif(5), topRight, bottomLeft, "5, top right")
        assertCorner(Symmetry.fromExif(7), topRight, topRight, "7, top right")
        assertCorner(Symmetry.fromExif(8), topRight, topLeft, "8, top right")
        assertEquals("an unknown value is upright", Symmetry.Identity, Symmetry.fromExif(0))
        assertEquals(Symmetry.Identity, Symmetry.fromExif(99))
    }

    @Test
    fun theEditorTurnsFirstAndThenFlips() {
        // A point on the right: turned a quarter clockwise it is at the bottom; flipping left-right leaves it there.
        val right = Pair(1.0, 0.5)
        assertCorner(Symmetry.ofEdit(EditState(rotationTurns = 1)), right, Pair(0.5, 1.0), "one turn")
        assertCorner(Symmetry.ofEdit(EditState(rotationTurns = 1, flipHorizontal = true)), right, Pair(0.5, 1.0), "turn then flip left-right")
        // ...and flipping up-down then takes it to the top (flipping first would have given something else).
        assertCorner(Symmetry.ofEdit(EditState(rotationTurns = 1, flipVertical = true)), right, Pair(0.5, 0.0), "turn then flip up-down")
        assertCorner(Symmetry.ofEdit(EditState(rotationTurns = 2)), right, Pair(0.0, 0.5), "half turn")
        assertCorner(Symmetry.ofEdit(EditState(rotationTurns = 3)), right, Pair(0.5, 0.0), "three turns")
        assertEquals(Symmetry.Identity, Symmetry.ofEdit(EditState()))
        assertEquals(Symmetry.Identity, Symmetry.turns(4))
        assertEquals(Symmetry.turns(3), Symmetry.turns(-1))
    }

    @Test
    fun aSymmetryAndItsInverseCancel() {
        for (orientation in 1..8) for (turns in 0..3) for (flip in listOf(false, true)) {
            val symmetry = Symmetry.ofEdit(EditState(rotationTurns = turns, flipHorizontal = flip)).after(Symmetry.fromExif(orientation))
            assertEquals(Symmetry.Identity, symmetry.inverse().after(symmetry))
        }
    }

    @Test
    fun anUprightPhotoMapsTheWantedPartStraightToTheFile() {
        val plan = RegionMath.plan(CropRect(0.25f, 0.25f, 0.75f, 0.75f), full, EditState(), 1, 4000, 3000, 2400, 2048)
        assertNotNull(plan)
        assertEquals(1000, plan!!.left)
        assertEquals(750, plan.top)
        assertEquals(3000, plan.right)
        assertEquals(2250, plan.bottom)
        assertEquals(1, plan.sampleSize)
        assertEquals(0.25f, plan.shown.left, 0.001f)
        assertEquals(0.75f, plan.shown.right, 0.001f)
    }

    @Test
    fun aPhotoStoredSidewaysIsReadFromTheRightPlace() {
        // Stored 4000 x 3000 with orientation 6 (shown as 3000 x 4000, turned a quarter clockwise). The upright top left
        // quarter comes from the file's left half, bottom half.
        val plan = RegionMath.plan(CropRect(0f, 0f, 0.5f, 0.5f), full, EditState(), 6, 4000, 3000, 3000, 500)
        assertNotNull(plan)
        assertEquals(0, plan!!.left)
        assertEquals(1500, plan.top)
        assertEquals(2000, plan.right)
        assertEquals(3000, plan.bottom)
    }

    @Test
    fun theCropIsPutBackBeforeLookingInTheFile() {
        // The screen shows the right half of the photo; its left half is the middle of the photo.
        val plan = RegionMath.plan(CropRect(0f, 0f, 0.5f, 1f), CropRect(0.5f, 0f, 1f, 1f), EditState(), 1, 4000, 3000, 3000, 500)
        assertNotNull(plan)
        assertEquals(2000, plan!!.left)
        assertEquals(3000, plan.right)
        assertEquals(0, plan.top)
        assertEquals(3000, plan.bottom)
    }

    @Test
    fun whatIsReadAlwaysCoversWhatWasWantedWhateverTheOrientationTurnsFlipsAndCrop() {
        val crops = listOf(full, CropRect(0.1f, 0.2f, 0.9f, 0.8f))
        val wanted = CropRect(0.3f, 0.25f, 0.6f, 0.7f)
        for (orientation in 1..8) for (turns in 0..3) for (flipH in listOf(false, true)) for (flipV in listOf(false, true)) for (crop in crops) {
            val edit = EditState(rotationTurns = turns, flipHorizontal = flipH, flipVertical = flipV)
            val label = "exif $orientation turns $turns flipH $flipH flipV $flipV crop $crop"
            val plan = RegionMath.plan(wanted, crop, edit, orientation, 4000, 3000, 3000, 500)
            assertTrue(label, plan != null)
            val shown = plan!!.shown
            // It covers everything that was wanted (rounding the file's pixels outwards costs a hair) and not much more.
            assertTrue("$label: left ${shown.left}", shown.left <= wanted.left + 0.001f)
            assertTrue("$label: top ${shown.top}", shown.top <= wanted.top + 0.001f)
            assertTrue("$label: right ${shown.right}", shown.right >= wanted.right - 0.001f)
            assertTrue("$label: bottom ${shown.bottom}", shown.bottom >= wanted.bottom - 0.001f)
            assertTrue("$label: too much read (${shown.width} x ${shown.height})", shown.width <= wanted.width + 0.01f && shown.height <= wanted.height + 0.01f)
        }
    }

    @Test
    fun aPatchThatIsNoSharperThanThePreviewIsNotRead() {
        // The preview is 3900 px of a 4000 px photo: nearly the whole thing already.
        assertNull(RegionMath.plan(CropRect(0.25f, 0.25f, 0.75f, 0.75f), full, EditState(), 1, 4000, 3000, 2400, 3900))
        // Zoomed out far enough that every second pixel is plenty: no gain over a 2048 px preview of a 4000 px photo.
        assertNull(RegionMath.plan(CropRect(0f, 0f, 1f, 1f), full, EditState(), 1, 4000, 3000, 1000, 2048))
    }

    @Test
    fun aBigAreaIsReadAtAFractionOfTheFileSoTheMemoryStaysSmall() {
        val plan = RegionMath.plan(CropRect(0f, 0f, 1f, 1f), full, EditState(), 1, 12000, 9000, 2400, 2048)
        assertNotNull(plan)
        assertEquals(4, plan!!.sampleSize)
        val decodedPixels = ((plan.right - plan.left) / plan.sampleSize).toLong() * ((plan.bottom - plan.top) / plan.sampleSize)
        assertTrue("$decodedPixels pixels", decodedPixels <= 12_000_000L)
    }

    @Test
    fun aTinyAreaOrNoSizeIsNotWorthReading() {
        assertNull(RegionMath.plan(CropRect(0.5f, 0.5f, 0.501f, 0.501f), full, EditState(), 1, 4000, 3000, 2400, 500))
        assertNull(RegionMath.plan(CropRect(0f, 0f, 1f, 1f), full, EditState(), 1, 0, 0, 2400, 500))
        assertNull(RegionMath.plan(CropRect(0f, 0f, 1f, 1f), full, EditState(), 1, 4000, 3000, 0, 500))
    }

    @Test
    fun theAreaOnScreenIsWidenedByAMarginAndKeptInsideThePicture() {
        val middle = RegionMath.wanted(0.4f, 0.4f, 0.6f, 0.6f)!!
        assertEquals(0.36f, middle.left, 0.0001f)
        assertEquals(0.64f, middle.right, 0.0001f)
        assertEquals(0.36f, middle.top, 0.0001f)
        assertEquals(0.64f, middle.bottom, 0.0001f)
        val corner = RegionMath.wanted(0f, 0f, 0.5f, 0.5f)!!
        assertEquals(0f, corner.left, 0f)
        assertEquals(0.6f, corner.right, 0.0001f)
        val sticksOut = RegionMath.wanted(-0.3f, -0.3f, 0.3f, 0.3f)!!
        assertEquals(0f, sticksOut.left, 0f)
        assertNull(RegionMath.wanted(0.5f, 0.5f, 0.5f, 0.6f))
        assertNull(RegionMath.wanted(1.5f, 0.2f, 2.0f, 0.4f)) // nothing of the picture on screen
    }

    @Test
    fun onlyEditsThatTheFileCanMatchGetPatches() {
        assertTrue(RegionMath.isEligible(EditState(brightness = 0.4f, rotationTurns = 1, flipHorizontal = true, filter = EditFilter.entries.last())))
        assertFalse(RegionMath.isEligible(EditState(straightenAngle = 3f)))
        assertFalse(RegionMath.isEligible(EditState(sharpen = 0.2f)))
        assertFalse(RegionMath.isEligible(EditState(vignette = 0.2f)))
    }
}
