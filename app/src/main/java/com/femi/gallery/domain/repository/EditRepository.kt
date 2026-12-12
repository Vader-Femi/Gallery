package com.femi.gallery.domain.repository

import android.graphics.Bitmap
import com.femi.gallery.domain.edit.EditState
import com.femi.gallery.domain.edit.PhotoRegions

/**
 * Photo editing. Bitmaps cross this boundary because decoding, transforming and saving pixels is
 * the whole job; everything else about an edit lives in the pure [EditState].
 */
interface EditRepository {
    /** The photo decoded with its orientation applied, scaled down so its longest side is at most [maxSize]. */
    suspend fun loadPreview(uri: String, maxSize: Int): Bitmap?

    /** Whether the photo is a camera raw file (DNG and the like), which can only be saved as a copy. */
    suspend fun isRaw(uri: String): Boolean

    /** Opens the photo for reading sharp parts of it at full size, or null when its format cannot be read that way. */
    suspend fun openRegions(uri: String): PhotoRegions?

    /** Applies the rotation and flips of [state], and the crop too when [includeCrop] is set. */
    suspend fun applyGeometry(bitmap: Bitmap, state: EditState, includeCrop: Boolean): Bitmap

    /** Applies the sharpen and vignette of [state] to [bitmap] (already rotated and cropped); the same bitmap when there is nothing to do. */
    suspend fun applyEffects(bitmap: Bitmap, state: EditState): Bitmap

    /** Renders [state] onto the original photo and saves the result as a new picture next to it. */
    suspend fun saveCopy(uri: String, state: EditState): Boolean

    /** Renders [state] onto the original photo and overwrites the original file. */
    suspend fun replaceOriginal(uri: String, state: EditState): Boolean

    /** Whether an untouched original backup exists for [uri] after a previous "Replace original". */
    suspend fun canRevert(uri: String): Boolean

    /** Restores the untouched original photo from the backup and removes the backup. */
    suspend fun revertOriginal(uri: String): Boolean
}
