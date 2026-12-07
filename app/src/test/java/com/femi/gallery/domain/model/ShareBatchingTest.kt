package com.femi.gallery.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareBatchingTest {

    @Test
    fun batchSizeIsSafeForIntentResolver() {
        assertTrue(ShareLimits.BATCH_SIZE in 1..100)
    }

    @Test
    fun uniqueEntryNameKeepsDistinctNamesAndDeduplicatesCollisions() {
        val used = HashSet<String>()
        assertEquals("IMG_001.jpg", ShareZipNames.uniqueEntryName("IMG_001.jpg", 0, ".jpg", used))
        assertEquals("IMG_001 (2).jpg", ShareZipNames.uniqueEntryName("IMG_001.jpg", 1, ".jpg", used))
        assertEquals("IMG_001 (3).JPG", ShareZipNames.uniqueEntryName("IMG_001.JPG", 2, ".jpg", used))
    }

    @Test
    fun uniqueEntryNameSanitizesPathsAndFallsBackWhenMissing() {
        val used = HashSet<String>()
        assertEquals("photo.png", ShareZipNames.uniqueEntryName("DCIM/Camera/photo.png", 0, ".png", used))
        assertEquals("item_2.mp4", ShareZipNames.uniqueEntryName(null, 1, "mp4", used))
        assertEquals("item_3.jpg", ShareZipNames.uniqueEntryName("   ", 2, ".jpg", used))
    }
}
