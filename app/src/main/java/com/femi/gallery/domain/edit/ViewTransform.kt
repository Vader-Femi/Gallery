package com.femi.gallery.domain.edit

import kotlin.math.min

/**
 * Where the photo sits on screen in the editor. [scale] 1 is "fit" (the whole photo shown, centred); more is zoomed in.
 * [offsetX] and [offsetY] move the photo away from the centre of the viewport, in pixels. The photo is scaled around
 * the centre of the viewport and then moved, which is exactly what a `graphicsLayer` with scale and translation does.
 */
data class ViewTransform(val scale: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f) {
    companion object {
        val Fit = ViewTransform()
    }
}

/** A rectangle in pixels: where the photo, or a crop box on it, is drawn. */
data class PhotoFrame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun contains(x: Float, y: Float): Boolean = x >= left && x <= right && y >= top && y <= bottom
}

/** A position on the photo as fractions of its width and height (can be outside 0..1 when the touch is off the photo). */
data class PhotoPoint(val x: Float, val y: Float)

/**
 * The maths of zooming and moving the photo in the editor, with no Android in it. Zooming keeps the point under the
 * fingers where it is; the photo can never be moved out of the viewport (when it is smaller than the viewport in one
 * direction it stays centred in that direction); the scale stays between [MIN_SCALE] and [MAX_SCALE].
 */
object ZoomMath {
    const val MIN_SCALE = 1f

    /** The preview is at most 2048 px on its longest side, so it gets soft beyond about twice "fit" on a phone. */
    const val MAX_SCALE = 4f

    /** Where a double tap zooms to. */
    const val DOUBLE_TAP_SCALE = 2.5f

    private const val ZOOMED_ABOVE = 1.02f

    fun isZoomed(t: ViewTransform): Boolean = t.scale > ZOOMED_ABOVE

    /** Where a photo of the given size is drawn when fitted and centred in the viewport. */
    fun fitFrame(containerWidth: Float, containerHeight: Float, imageWidth: Int, imageHeight: Int): PhotoFrame {
        if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return PhotoFrame(0f, 0f, 0f, 0f)
        }
        val scale = min(containerWidth / imageWidth, containerHeight / imageHeight)
        val width = imageWidth * scale
        val height = imageHeight * scale
        return PhotoFrame((containerWidth - width) / 2f, (containerHeight - height) / 2f, width, height)
    }

    /** Where the photo is drawn on screen with [t] applied. */
    fun screenFrame(t: ViewTransform, containerWidth: Float, containerHeight: Float, imageWidth: Int, imageHeight: Int): PhotoFrame {
        val fit = fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)
        val centreX = containerWidth / 2f
        val centreY = containerHeight / 2f
        return PhotoFrame(
            left = centreX + (fit.left - centreX) * t.scale + t.offsetX,
            top = centreY + (fit.top - centreY) * t.scale + t.offsetY,
            width = fit.width * t.scale,
            height = fit.height * t.scale,
        )
    }

    /** [t] with the scale in range and the photo kept inside the viewport. */
    fun clamp(t: ViewTransform, containerWidth: Float, containerHeight: Float, imageWidth: Int, imageHeight: Int): ViewTransform {
        val scale = t.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val fit = fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)
        val maxX = maxOf(0f, (fit.width * scale - containerWidth) / 2f)
        val maxY = maxOf(0f, (fit.height * scale - containerHeight) / 2f)
        return ViewTransform(scale, t.offsetX.coerceIn(-maxX, maxX), t.offsetY.coerceIn(-maxY, maxY))
    }

    /**
     * One step of a pinch and drag: the photo is zoomed by [zoom] around ([focalX], [focalY]) (the middle of the
     * fingers, in viewport pixels) and then moved by ([panX], [panY]).
     */
    fun transformBy(
        t: ViewTransform,
        focalX: Float,
        focalY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): ViewTransform {
        val newScale = (t.scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val factor = newScale / t.scale
        val centreX = containerWidth / 2f
        val centreY = containerHeight / 2f
        val moved = ViewTransform(
            scale = newScale,
            offsetX = (focalX - centreX) * (1f - factor) + t.offsetX * factor + panX,
            offsetY = (focalY - centreY) * (1f - factor) + t.offsetY * factor + panY,
        )
        return clamp(moved, containerWidth, containerHeight, imageWidth, imageHeight)
    }

    /** Where a double tap at ([focalX], [focalY]) goes: back to fit when zoomed in, otherwise in around that point. */
    fun doubleTapTarget(
        t: ViewTransform,
        focalX: Float,
        focalY: Float,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): ViewTransform {
        if (isZoomed(t)) return ViewTransform.Fit
        return transformBy(t, focalX, focalY, 0f, 0f, DOUBLE_TAP_SCALE / t.scale, containerWidth, containerHeight, imageWidth, imageHeight)
    }

    /** A step [fraction] (0..1) of the way from [from] to [to], for the animation. */
    fun lerp(from: ViewTransform, to: ViewTransform, fraction: Float): ViewTransform = ViewTransform(
        scale = from.scale + (to.scale - from.scale) * fraction,
        offsetX = from.offsetX + (to.offsetX - from.offsetX) * fraction,
        offsetY = from.offsetY + (to.offsetY - from.offsetY) * fraction,
    )

    /** A screen position as a position on the photo, or null when the photo has no size yet. */
    fun toPhotoPoint(
        t: ViewTransform,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
        x: Float,
        y: Float,
    ): PhotoPoint? {
        val frame = screenFrame(t, containerWidth, containerHeight, imageWidth, imageHeight)
        if (frame.width <= 0f || frame.height <= 0f) return null
        return PhotoPoint((x - frame.left) / frame.width, (y - frame.top) / frame.height)
    }

    /** The crop box (fractions of the photo) as a rectangle on screen, given where the photo is drawn. */
    fun cropBox(photo: PhotoFrame, crop: CropRect): PhotoFrame = PhotoFrame(
        left = photo.left + crop.left * photo.width,
        top = photo.top + crop.top * photo.height,
        width = (crop.right - crop.left) * photo.width,
        height = (crop.bottom - crop.top) * photo.height,
    )
}
