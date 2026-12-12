package com.femi.gallery.domain.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RawFormatsTest {

    @Test
    fun cameraRawFilesAreRecognisedByTheirMimeType() {
        for (mime in listOf("image/x-adobe-dng", "image/x-canon-cr2", "image/x-nikon-nef", "image/x-sony-arw", "image/x-fuji-raf", "IMAGE/X-ADOBE-DNG")) {
            assertTrue(mime, RawFormats.isRaw(mime))
        }
    }

    @Test
    fun otherPicturesAndNothingAreNotRaw() {
        for (mime in listOf("image/jpeg", "image/png", "image/webp", "image/heic", "video/mp4", "", "image/x-unknown")) {
            assertFalse(mime, RawFormats.isRaw(mime))
        }
        assertFalse(RawFormats.isRaw(null))
    }

    @Test
    fun aBigPictureIsScaledToTheLongestSideKeepingItsShape() {
        assertEquals(DecodeSizing.Size(1000, 750), DecodeSizing.fitLongest(4000, 3000, 1000))
        assertEquals(DecodeSizing.Size(750, 1000), DecodeSizing.fitLongest(3000, 4000, 1000))
        assertEquals(DecodeSizing.Size(1, 1000), DecodeSizing.fitLongest(2, 4000, 1000))
    }

    @Test
    fun aPictureThatIsNotBiggerThanTheTargetIsLeftAlone() {
        assertNull(DecodeSizing.fitLongest(800, 600, 1000))
        assertNull(DecodeSizing.fitLongest(1000, 500, 1000))
        assertNull(DecodeSizing.fitLongest(0, 600, 1000))
        assertNull(DecodeSizing.fitLongest(800, 600, 0))
    }
}
