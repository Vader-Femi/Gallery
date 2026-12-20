package com.femi.gallery.domain.edit

import kotlin.math.max
import kotlin.math.min

/**
 * The maths of the crop tool's view, with no Android in it. In the crop tool the box does not grow with the photo
 * when you pinch: the box stays the same size on screen and the photo moves and zooms under it (the way Google Photos
 * does it). Whatever the box covers of the photo is the crop. When a gesture is over, the box and the photo are brought
 * together so that the box is as large as the screen allows ([fitBox], [transformFor]), which also keeps every handle
 * on screen.
 *
 * Rectangles on screen are [PhotoFrame]s in viewport pixels; the crop is a [CropRect] (fractions of the photo).
 */
object CropViewMath {

    /** The largest box with the crop's pixel shape that fits the viewport, centred in it. */
    fun fitBox(containerWidth: Float, containerHeight: Float, crop: CropRect, imageWidth: Int, imageHeight: Int): PhotoFrame {
        if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) return PhotoFrame(0f, 0f, 0f, 0f)
        val cropWidth = crop.width * imageWidth
        val cropHeight = crop.height * imageHeight
        if (cropWidth <= 0f || cropHeight <= 0f) return ZoomMath.fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)
        val shape = cropWidth / cropHeight
        val width: Float
        val height: Float
        if (shape > containerWidth / containerHeight) {
            width = containerWidth
            height = containerWidth / shape
        } else {
            height = containerHeight
            width = containerHeight * shape
        }
        return PhotoFrame((containerWidth - width) / 2f, (containerHeight - height) / 2f, width, height)
    }

    /** The transform that draws the photo so that [crop] lands exactly on [box]. */
    fun transformFor(
        crop: CropRect,
        box: PhotoFrame,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): ViewTransform {
        val fit = ZoomMath.fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)
        if (fit.width <= 0f || fit.height <= 0f || crop.width <= 0f || crop.height <= 0f) return ViewTransform.Fit
        val photoWidth = box.width / crop.width
        val scale = photoWidth / fit.width
        val photoHeight = fit.height * scale
        val centreX = containerWidth / 2f
        val centreY = containerHeight / 2f
        val photoLeft = box.left - crop.left * photoWidth
        val photoTop = box.top - crop.top * photoHeight
        return ViewTransform(
            scale = scale,
            offsetX = photoLeft - (centreX + (fit.left - centreX) * scale),
            offsetY = photoTop - (centreY + (fit.top - centreY) * scale),
        )
    }

    /** The transform for an idle crop tool: the crop on the largest box that fits. */
    fun fittedTransform(crop: CropRect, containerWidth: Float, containerHeight: Float, imageWidth: Int, imageHeight: Int): ViewTransform =
        transformFor(crop, fitBox(containerWidth, containerHeight, crop, imageWidth, imageHeight), containerWidth, containerHeight, imageWidth, imageHeight)

    /** What a screen [box] shows of the photo drawn at [photo], as a crop (kept inside the photo). */
    fun cropShownBy(box: PhotoFrame, photo: PhotoFrame): CropRect {
        if (photo.width <= 0f || photo.height <= 0f) return CropRect.Full
        val left = ((box.left - photo.left) / photo.width).coerceIn(0f, 1f)
        val top = ((box.top - photo.top) / photo.height).coerceIn(0f, 1f)
        val right = ((box.right - photo.left) / photo.width).coerceIn(left, 1f)
        val bottom = ((box.bottom - photo.top) / photo.height).coerceIn(top, 1f)
        return CropRect(left, top, right, bottom)
    }

    /**
     * One step of a pinch and drag on the photo while the [box] stays where it is on screen: the photo is zoomed by
     * [zoom] around ([focalX], [focalY]) and moved by ([panX], [panY]). The photo never uncovers the box, and it does
     * not get so large that the crop would be smaller than [CropMath.MIN_SIZE] of the photo.
     */
    fun transformBy(
        t: ViewTransform,
        focalX: Float,
        focalY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        box: PhotoFrame,
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): ViewTransform {
        val fit = ZoomMath.fitFrame(containerWidth, containerHeight, imageWidth, imageHeight)
        if (fit.width <= 0f || fit.height <= 0f || box.width <= 0f || box.height <= 0f || t.scale <= 0f) return t
        val smallest = max(box.width / fit.width, box.height / fit.height)
        val largest = max(smallest, min(box.width / (CropMath.MIN_SIZE * fit.width), box.height / (CropMath.MIN_SIZE * fit.height)))
        val scale = (t.scale * zoom).coerceIn(smallest, largest)
        val factor = scale / t.scale
        val centreX = containerWidth / 2f
        val centreY = containerHeight / 2f
        var offsetX = (focalX - centreX) * (1f - factor) + t.offsetX * factor + panX
        var offsetY = (focalY - centreY) * (1f - factor) + t.offsetY * factor + panY
        // The photo's left edge must be at or before the box's, its right edge at or past the box's (and the same up and down).
        val baseX = centreX + (fit.left - centreX) * scale
        val baseY = centreY + (fit.top - centreY) * scale
        offsetX = within(offsetX, box.right - fit.width * scale - baseX, box.left - baseX)
        offsetY = within(offsetY, box.bottom - fit.height * scale - baseY, box.top - baseY)
        return ViewTransform(scale, offsetX, offsetY)
    }

    /**
     * [value] kept between [low] and [high]. Zoomed out until the photo just covers the box, the two come out the same
     * up to rounding and [low] can end up a hair above [high]: coerceIn throws on that (it crashed the first build), so
     * then the middle between them is the answer.
     */
    private fun within(value: Float, low: Float, high: Float): Float =
        if (low >= high) (low + high) / 2f else value.coerceIn(low, high)

    /**
     * The part of the photo that is on screen, as fractions of the photo: the most a handle can be dragged out to, so
     * that a handle never leaves the screen.
     */
    fun visibleCrop(photo: PhotoFrame, containerWidth: Float, containerHeight: Float): CropRect {
        if (photo.width <= 0f || photo.height <= 0f) return CropRect.Full
        val left = ((0f - photo.left) / photo.width).coerceIn(0f, 1f)
        val top = ((0f - photo.top) / photo.height).coerceIn(0f, 1f)
        val right = ((containerWidth - photo.left) / photo.width).coerceIn(left, 1f)
        val bottom = ((containerHeight - photo.top) / photo.height).coerceIn(top, 1f)
        return CropRect(left, top, right, bottom)
    }
}
