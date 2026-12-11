package com.femi.gallery.domain.edit

import android.graphics.Bitmap

/**
 * A photo opened for reading parts of it at full resolution (see [RegionMath]). Close it when the editor goes.
 */
interface PhotoRegions : AutoCloseable {
    /** The size of the file's pixels as stored, before the EXIF orientation. */
    val width: Int
    val height: Int

    /** The EXIF orientation of the file, 1 to 8 (1 is upright). */
    val exifOrientation: Int

    /** Reads what [plan] says and turns it to fit the picture on screen; null when it cannot be read. */
    suspend fun read(plan: RegionPlan): Bitmap?
}
