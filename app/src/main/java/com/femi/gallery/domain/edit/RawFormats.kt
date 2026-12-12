package com.femi.gallery.domain.edit

/**
 * Camera raw files (DNG and the makers' own). Android decodes them through the preview that is inside the file, and its
 * decoders ignore the file's orientation tag, so the picture comes out as the sensor saw it: sideways for a portrait
 * shot. The app turns these itself ([com.femi.gallery.data.image.RawOrientation]).
 */
object RawFormats {
    private val mimeTypes = setOf(
        "image/x-adobe-dng",
        "image/x-canon-cr2",
        "image/x-nikon-nef",
        "image/x-nikon-nrw",
        "image/x-sony-arw",
        "image/x-panasonic-rw2",
        "image/x-olympus-orf",
        "image/x-pentax-pef",
        "image/x-samsung-srw",
        "image/x-fuji-raf",
    )

    fun isRaw(mimeType: String?): Boolean = mimeType != null && mimeType.lowercase() in mimeTypes
}

/** The size to decode an image at so that its longest side is [targetLongest] pixels. */
object DecodeSizing {
    data class Size(val width: Int, val height: Int)

    /** The scaled size, or null when the image is not bigger than [targetLongest] (or a size is not known). */
    fun fitLongest(width: Int, height: Int, targetLongest: Int): Size? {
        if (width <= 0 || height <= 0 || targetLongest <= 0) return null
        val longest = maxOf(width, height)
        if (longest <= targetLongest) return null
        val scale = targetLongest.toDouble() / longest
        return Size(Math.round(width * scale).toInt().coerceAtLeast(1), Math.round(height * scale).toInt().coerceAtLeast(1))
    }
}
