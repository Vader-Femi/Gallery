package com.femi.gallery.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectionSummaryTest {

    private fun item(
        id: Long,
        type: MediaType = MediaType.Image,
        dateTakenMillis: Long = 1_000L,
        sizeBytes: Long = 100L,
        durationMillis: Long = 0L,
        relativePath: String = "DCIM/Camera/",
    ) = MediaItem(
        id = id,
        uri = "content://media/external/images/media/$id",
        displayName = "item_$id",
        mimeType = if (type == MediaType.Video) "video/mp4" else "image/jpeg",
        type = type,
        dateTakenMillis = dateTakenMillis,
        dateAddedMillis = dateTakenMillis,
        width = 100,
        height = 100,
        sizeBytes = sizeBytes,
        durationMillis = durationMillis,
        bucketId = 1L,
        bucketName = "Camera",
        relativePath = relativePath,
        isFavorite = false,
    )

    @Test
    fun emptyListReturnsNull() {
        assertNull(SelectionSummary.from(emptyList()))
    }

    @Test
    fun aggregatesCountsSizesDatesDurationsAndFolders() {
        val items = listOf(
            item(1L, MediaType.Image, dateTakenMillis = 3_000L, sizeBytes = 500L, relativePath = "DCIM/Camera/"),
            item(2L, MediaType.Video, dateTakenMillis = 1_000L, sizeBytes = 2_000L, durationMillis = 15_000L, relativePath = "Pictures/Trips/"),
            item(3L, MediaType.Image, dateTakenMillis = 5_000L, sizeBytes = 750L, relativePath = "Pictures/Trips/"),
            item(4L, MediaType.Video, dateTakenMillis = 2_000L, sizeBytes = 1_500L, durationMillis = 5_000L, relativePath = ""),
        )

        val summary = SelectionSummary.from(items)!!

        assertEquals(4, summary.totalCount)
        assertEquals(2, summary.photoCount)
        assertEquals(2, summary.videoCount)
        assertEquals(4_750L, summary.totalSizeBytes)
        assertEquals(1_000L, summary.earliestDateMillis)
        assertEquals(5_000L, summary.latestDateMillis)
        assertEquals(20_000L, summary.totalVideoDurationMillis)
        assertEquals(listOf("Pictures/Trips", "DCIM/Camera"), summary.folders)
    }
}
