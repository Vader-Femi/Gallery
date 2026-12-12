package com.femi.gallery.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.femi.gallery.domain.edit.Symmetry

/**
 * The orientation of a camera raw file, which Android's decoders ignore (see [com.femi.gallery.domain.edit.RawFormats]):
 * read from the file's EXIF and applied to the decoded picture, so that a portrait shot is upright everywhere.
 */
internal object RawOrientation {

    /** The EXIF orientation of the file, 1 to 8 (1 when there is none or it cannot be read). */
    fun read(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            ExifInterface(descriptor.fileDescriptor).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

    /** [bitmap] turned and mirrored as [orientation] says (the same bitmap when it is upright already). */
    fun apply(bitmap: Bitmap, orientation: Int): Bitmap {
        val turn = Symmetry.fromExif(orientation)
        if (turn == Symmetry.Identity) return bitmap
        val matrix = Matrix().apply {
            setValues(floatArrayOf(turn.a.toFloat(), turn.b.toFloat(), 0f, turn.c.toFloat(), turn.d.toFloat(), 0f, 0f, 0f, 1f))
        }
        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }
}
